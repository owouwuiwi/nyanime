package tachiyomi.data.discovery

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tachiyomi.domain.discovery.SectionState
import tachiyomi.domain.discovery.SourceHomeAccess
import tachiyomi.domain.discovery.SourceHomeCache
import tachiyomi.domain.discovery.SourceHomeCacheEntry
import tachiyomi.domain.discovery.SourceHomeCacheKey
import tachiyomi.domain.discovery.SourceHomeGateway
import tachiyomi.domain.discovery.SourceHomePage
import tachiyomi.domain.discovery.SourceHomeRepository
import tachiyomi.domain.discovery.SourceHomeRequest
import java.time.Clock

/** Public feed snapshots survive process death; incognito and searches always bypass persistent storage. */
class CachedSourceHomeRepository(
    private val gateway: SourceHomeGateway,
    private val clock: Clock = Clock.systemUTC(),
    private val capacity: Int = 40,
    private val persistent: SourceHomeCache? = null,
) : SourceHomeRepository {
    init {
        require(capacity > 0)
    }

    private data class Key(val home: String, val revision: String, val request: SourceHomeRequest)
    private data class Entry(val page: SourceHomePage, val at: Long)
    private val entries = LinkedHashMap<Key, Entry>()
    private val cacheLock = Mutex()
    private class RequestLock(val mutex: Mutex = Mutex(), var users: Int = 0)
    private val requests = mutableMapOf<Key, RequestLock>()

    override fun observe(access: SourceHomeAccess, request: SourceHomeRequest, refresh: Boolean) = flow {
        val source = access.source
        if (access.isPrivate) cacheLock.withLock { entries.clear() }
        if (source == null || access.offline || access != gateway.currentAccess()) {
            emit(SectionState<SourceHomePage>(loading = false, error = "Fonte non disponibile in questa modalità"))
            return@flow
        }
        val key = Key(source.key, source.revision, request.copy(query = request.query.trim()))
        // A surprise action consumes the first card it receives, including any stale preview.
        val cacheable = !access.isPrivate &&
            request.sectionId != SourceHomeRequest.RANDOM &&
            request.sectionId != SourceHomeRequest.RANDOM_EPISODE
        val diskKey = SourceHomeCacheKey(source.key, source.id, source.revision, request.cacheSection, request.page)
            .takeIf {
                cacheable &&
                    request.query.isBlank() &&
                    request.filters.isEmpty() &&
                    !request.browse &&
                    request.sectionId != SourceHomeRequest.SEARCH
            }
        var cached = if (cacheable) readMemory(key) else null
        if (cached == null && diskKey != null) {
            val restored = cacheOperation { persistent?.read(diskKey) }
            if (restored != null && clock.millis() - restored.fetchedAt in 0 until MAX_STALE) {
                cacheLock.withLock {
                    cached = entries.getOrPut(key) { Entry(restored.page, restored.fetchedAt) }
                    while (entries.size > capacity) entries.remove(entries.keys.first())
                }
            }
        }
        if (access != gateway.currentAccess()) return@flow
        val snapshot = cached
        val fresh = snapshot != null && clock.millis() - snapshot.at in 0 until TTL
        val savedPresentation = snapshot?.page?.let(gateway::preparePresentation)
        if (access != gateway.currentAccess()) return@flow
        emit(SectionState(savedPresentation, loading = refresh || !fresh, stale = snapshot != null && !fresh))
        if (fresh && !refresh) return@flow
        try {
            val page = withRequestLock(key) {
                check(access == gateway.currentAccess()) { "La fonte è stata disabilitata o aggiornata" }
                val updated = if (cacheable) readMemory(key) else null
                // Concurrent collectors share a refresh completed after their initial cache read.
                if (updated != null && updated !== snapshot && clock.millis() - updated.at in 0 until TTL) {
                    updated.page
                } else {
                    gateway.fetch(access, key.request).also { result ->
                        check(access == gateway.currentAccess()) { "La fonte non è più disponibile" }
                        if (cacheable) {
                            val at = clock.millis()
                            cacheLock.withLock {
                                entries.remove(key)
                                entries[key] = Entry(result, at)
                                while (entries.size > capacity) entries.remove(entries.keys.first())
                            }
                            if (diskKey != null && access == gateway.currentAccess()) {
                                cacheOperation { persistent?.write(diskKey, SourceHomeCacheEntry(result, at)) }
                            }
                        }
                    }
                }
            }
            val presentation = gateway.preparePresentation(page)
            if (access != gateway.currentAccess()) return@flow
            emit(SectionState(presentation, loading = false))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val stillAllowed = access == gateway.currentAccess()
            emit(
                SectionState(
                    savedPresentation.takeIf { stillAllowed },
                    loading = false,
                    stale = snapshot != null && stillAllowed,
                    error = e.message ?: "Impossibile caricare la fonte",
                ),
            )
        }
    }.flowOn(Dispatchers.IO)

    companion object {
        const val TTL = 30 * 60_000L
        private const val MAX_STALE = 24 * 60 * 60_000L
    }

    // Only identical requests should wait on one another. Release cancelled waiters as well
    // as collectors, so scrolling through arbitrary queries cannot accumulate mutexes.
    private suspend fun <T> withRequestLock(key: Key, block: suspend () -> T): T {
        val request = synchronized(requests) {
            requests.getOrPut(key) { RequestLock() }.also { it.users++ }
        }
        return try {
            request.mutex.withLock { block() }
        } finally {
            synchronized(requests) {
                if (--request.users == 0) requests.remove(key)
            }
        }
    }

    private suspend fun readMemory(key: Key): Entry? = cacheLock.withLock {
        entries.remove(key)?.takeIf { clock.millis() - it.at in 0 until MAX_STALE }?.also {
            entries[key] = it
        }
    }

    private suspend fun <T> cacheOperation(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
