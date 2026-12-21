package eu.kanade.tachiyomi.data.interests

import app.cash.sqldelight.Query
import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.coroutines.asFlow
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.data.discovery.mangaHomeLanguageVisible
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.ui.privacy.NsfwContentPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.Serializable
import tachiyomi.core.common.preference.Preference
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.handlers.manga.MangaDatabaseHandler
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.source.local.entries.anime.LocalAnimeSource
import tachiyomi.source.local.entries.manga.LocalMangaSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Clock
import java.util.Locale

@Serializable
internal enum class InterestMedia { VIDEO, MANGA }

internal data class InterestSignal(
    val media: InterestMedia,
    val entryId: Long,
    val sourceId: Long,
    val genres: List<String>,
    val favoriteAt: Long?,
    val engagedAt: Long?,
    val completed: Boolean,
    val otherIds: Set<Long> = emptySet(),
)

/** Reads only the two local libraries. No titles, URLs or viewing events are copied to a profile store. */
internal class LocalInterestSignals(
    private val videoDb: AnimeDatabaseHandler = Injekt.get(),
    private val mangaDb: MangaDatabaseHandler = Injekt.get(),
    videoManager: AnimeSourceManager = Injekt.get(),
    mangaManager: MangaSourceManager = Injekt.get(),
    videoExtensions: AnimeExtensionManager = Injekt.get(),
    mangaExtensions: MangaExtensionManager = Injekt.get(),
    preferences: SourcePreferences = Injekt.get(),
    base: BasePreferences = Injekt.get(),
    private val clock: Clock = Clock.systemUTC(),
    ui: UiPreferences = Injekt.get(),
) {
    private val privateMode = base.incognitoMode()
    private val languages = preferences.enabledLanguages()
    private val video = InterestSources(
        videoManager.isInitialized,
        videoManager.sources,
        videoManager::get,
        LocalAnimeSource.ID,
        videoExtensions.installedExtensionsFlow,
        preferences.disabledAnimeSources(),
        preferences.incognitoAnimeExtensions(),
        languages,
    ) { extension ->
        extension.sources.mapNotNull { source ->
            readSource { Owner(source, source.id, source.lang, extension.pkgName, extension.isNsfw) }
        }
    }
    private val manga = InterestSources(
        mangaManager.isInitialized,
        mangaManager.catalogueSources,
        mangaManager::get,
        LocalMangaSource.ID,
        mangaExtensions.installedExtensionsFlow,
        preferences.disabledMangaSources(),
        preferences.incognitoMangaExtensions(),
        languages,
        ui.showMangaInOtherLanguages(),
    ) { extension ->
        extension.sources.mapNotNull { source ->
            readSource { Owner(source, source.id, source.lang, extension.pkgName, extension.isNsfw) }
        }
    }

    fun eligible(media: InterestMedia, sourceId: Long, genres: List<String>): Boolean =
        eligibleSource(media, sourceId) && !NsfwContentPolicy.isNsfw(false, genres)

    private fun eligibleSource(media: InterestMedia, sourceId: Long): Boolean =
        !privateMode.get() &&
            when (media) {
                InterestMedia.VIDEO -> video.eligible(sourceId)
                InterestMedia.MANGA -> manga.eligible(sourceId)
            }

    fun observe(
        after: Long = 0L,
        cutoffs: List<Long> = emptyList(),
    ): Flow<List<InterestSignal>> = privateMode.changes().distinctUntilChanged()
        .flatMapLatest { hidden ->
            if (hidden) {
                flowOf(emptyList())
            } else {
                combine(
                    observeLibrary(InterestMedia.VIDEO, video.visibleIds(), after, cutoffs),
                    observeLibrary(InterestMedia.MANGA, manga.visibleIds(), after, cutoffs),
                ) { videoRows, mangaRows ->
                    if (privateMode.get()) emptyList() else (videoRows + mangaRows).sortedByDescending { it.latest }
                }
            }
        }
        .flowOn(Dispatchers.IO)
        .buffer(0)

    private fun observeLibrary(
        media: InterestMedia,
        visibleIds: Flow<Set<Long>>,
        after: Long,
        cutoffs: List<Long>,
    ) =
        visibleIds.flatMapLatest { ids ->
            if (ids.isEmpty()) return@flatMapLatest flowOf(emptyList<InterestSignal>())
            // Deduplicate within this permission snapshot only. A change of allowed sources
            // invalidates manual rules even when neither source has a matching history row.
            flow {
                // All partitions observe the same tables. One listener is enough. Bind a new
                // timestamp on each read so playback after subscription can still be counted.
                val partitions = ids.chunked(MAX_SOURCE_BINDINGS)
                query(media, partitions.first(), clock.millis(), after).asFlow().conflate().collect {
                    emit(readLibrary(media, partitions, after))
                    // Coalesce bursts of playback position updates before rerunning the aggregate.
                    // Visibility changes cancel this delay through flatMapLatest above.
                    delay(2_000)
                }
            }.distinctUntilChanged { old, new -> equivalentSignals(old, new, cutoffs) }
        }.buffer(0)

    private suspend fun readLibrary(
        media: InterestMedia,
        partitions: List<List<Long>>,
        after: Long,
    ): List<InterestSignal> = try {
        val now = clock.millis()
        partitions.flatMap { sources ->
            query(media, sources, now, after).awaitAsList().mapNotNull { row ->
                row.signal(media, now)?.takeIf { eligibleSource(media, it.sourceId) }
            }
        }.combineDuplicateWorks().sortedByDescending { it.latest }.take(MAX_WORKS)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        // Keep listening after a transient database failure and leave the other medium usable.
        emptyList()
    }

    private suspend fun query(
        media: InterestMedia,
        ids: List<Long>,
        now: Long,
        after: Long,
    ): Query<InterestRow> = when (media) {
        InterestMedia.VIDEO -> videoDb.await {
            videoInterestsQueries.recent(now, after, ids, MAX_WORKS.toLong(), ::InterestRow)
        }
        InterestMedia.MANGA -> mangaDb.await {
            mangaInterestsQueries.recent(now, after, ids, MAX_WORKS.toLong(), ::InterestRow)
        }
    }

    private companion object {
        const val MAX_WORKS = 240
        const val MAX_SOURCE_BINDINGS = 800
    }
}

private val InterestSignal.latest get() = maxOf(favoriteAt ?: 0L, engagedAt ?: 0L)

/** URL-equivalent rows are one work. Count one save and the most recent playback or reading. */
private fun List<InterestSignal>.combineDuplicateWorks(): List<InterestSignal> {
    if (none { it.otherIds.isNotEmpty() }) return this
    // A library contains one medium and ids are unique across its sources.
    return groupBy { minOf(it.entryId, it.otherIds.minOrNull() ?: it.entryId) }.values.map { rows ->
        if (rows.size == 1) return@map rows.first()
        val latest = rows.maxBy { it.latest }
        val engagement = rows.filter { it.engagedAt != null }.maxByOrNull { it.engagedAt ?: 0L }
        latest.copy(
            favoriteAt = rows.mapNotNull { it.favoriteAt }.maxOrNull(),
            engagedAt = engagement?.engagedAt,
            completed = engagement?.completed == true,
        )
    }
}

/** Keep exact millisecond timestamps but avoid rescoring a whole catalogue for every playhead tick. */
internal fun equivalentSignals(
    previous: List<InterestSignal>,
    next: List<InterestSignal>,
    cutoffs: List<Long>,
): Boolean =
    previous.size == next.size &&
        previous.indices.all { index ->
            val old = previous[index]
            val new = next[index]
            old.entryId == new.entryId &&
                old.otherIds == new.otherIds &&
                old.sourceId == new.sourceId &&
                old.media == new.media &&
                old.genres == new.genres &&
                old.favoriteAt == new.favoriteAt &&
                old.completed == new.completed &&
                equivalentActivity(old.engagedAt, new.engagedAt, cutoffs)
        }

private fun equivalentActivity(old: Long?, new: Long?, cutoffs: List<Long>): Boolean {
    if (old == new) return true
    if (old == null || new == null || old / 60_000 != new / 60_000) return false
    // The first interaction after a per-interest reset must count even within the same minute.
    return cutoffs.none { (old > it) != (new > it) }
}

private data class InterestRow(
    val entryId: Long,
    val sourceId: Long,
    val encodedGenres: String?,
    val privacyGenres: String?,
    val favoriteAt: Long?,
    val engagedAt: Long?,
    val completedAt: Long?,
    val otherIds: String,
    val otherGenres: String?,
) {
    fun signal(media: InterestMedia, now: Long): InterestSignal? {
        if (entryId <= 0) return null
        val favorite = favoriteAt?.takeIf { it in 1..now }
        val engagement = engagedAt?.takeIf { it in 1..now }
        if (favorite == null && engagement == null) return null
        val labels = encodedGenres.orEmpty().split(',').map(String::trim).filter(String::isNotEmpty)
        val allLabels = if (privacyGenres == encodedGenres) {
            labels
        } else {
            privacyGenres.orEmpty().split(',').map(String::trim)
        }
        if (NsfwContentPolicy.isNsfw(false, allLabels)) return null
        if (otherGenres != null && NsfwContentPolicy.isNsfw(false, otherGenres.split(',').map(String::trim))) {
            return null
        }
        val genres = labels.asSequence()
            .filter { InterestKey.genre(media, it) != null }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .take(16)
            .toList()
        if (labels.isNotEmpty() && genres.isEmpty()) return null
        val completed = engagement != null && completedAt == engagement
        val aliases = if (otherIds.isBlank()) {
            emptySet()
        } else {
            otherIds.splitToSequence(',').mapNotNull { it.toLongOrNull() }.filter { it > 0L }.toSet()
        }
        return InterestSignal(media, entryId, sourceId, genres, favorite, engagement, completed, aliases)
    }
}

/** The owner index is keyed by installation snapshot. Visibility is always evaluated live. */
private class InterestSources<Extension, Source : Any>(
    private val ready: StateFlow<Boolean>,
    private val registered: Flow<*>,
    private val get: (Long) -> Source?,
    private val localId: Long,
    private val installed: StateFlow<List<Extension>>,
    private val disabled: Preference<Set<String>>,
    private val hiddenExtensions: Preference<Set<String>>,
    private val languages: Preference<Set<String>>,
    private val otherMangaLanguages: Preference<Boolean>? = null,
    private val owners: (Extension) -> List<Owner<Source>>,
) {
    private class Index<E, S : Any>(val snapshot: List<E>, val byId: Map<Long, Owner<S>>)

    @Volatile
    private var index: Index<Extension, Source>? = null

    private fun current(): Map<Long, Owner<Source>> {
        val snapshot = installed.value
        index?.takeIf { it.snapshot === snapshot }?.let { return it.byId }
        // A source id with conflicting owners cannot safely inherit either package's privacy.
        val unique = snapshot.flatMap(owners).groupBy { it.id }.mapNotNull { (id, entries) ->
            entries.singleOrNull()?.let { id to it }
        }.toMap()
        index = Index(snapshot, unique)
        return unique
    }

    fun eligible(id: Long): Boolean {
        if (!ready.value || id.toString() in disabled.get()) return false
        val source = get(id) ?: return false
        if (id == localId) return source is LocalAnimeSource || source is LocalMangaSource
        val owner = current()[id] ?: return false
        return owner.instance === source &&
            !owner.adult &&
            owner.pkg !in hiddenExtensions.get() &&
            when (val setting = otherMangaLanguages) {
                null -> owner.language in languages.get()
                else -> mangaHomeLanguageVisible(
                    owner.language,
                    languages.get(),
                    setting.get(),
                    explicitSelection = languages.isSet(),
                )
            }
    }

    fun visibleIds(): Flow<Set<Long>> = combine(
        ready,
        registered,
        installed,
        combine(
            disabled.changes(),
            hiddenExtensions.changes(),
            languages.changes(),
            otherMangaLanguages?.changes() ?: flowOf(false),
        ) { _, _, _, _ -> Unit },
    ) { initialized, _, _, _ ->
        if (!initialized) emptySet() else (current().keys + localId).filterTo(linkedSetOf(), ::eligible)
    }.distinctUntilChanged()
}

private class Owner<S>(val instance: S, val id: Long, val language: String, val pkg: String, val adult: Boolean)

private inline fun <T> readSource(block: () -> T): T? = try {
    block()
} catch (error: CancellationException) {
    throw error
} catch (_: Exception) {
    null
} catch (_: LinkageError) {
    null
}
