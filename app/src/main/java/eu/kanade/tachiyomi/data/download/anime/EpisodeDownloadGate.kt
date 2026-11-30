package eu.kanade.tachiyomi.data.download.anime

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A replacement must wait for cancellation cleanup before touching the episode's files. */
internal class EpisodeDownloadGate {
    private class Entry {
        val mutex = Mutex()
        var users = 0
    }

    private val episodes = mutableMapOf<Long, Entry>()

    suspend fun <T> run(episodeId: Long, operation: suspend () -> T): T {
        val entry = synchronized(episodes) {
            episodes.getOrPut(episodeId, ::Entry).also { it.users++ }
        }
        try {
            return entry.mutex.withLock { operation() }
        } finally {
            synchronized(episodes) {
                if (--entry.users == 0) episodes.remove(episodeId)
            }
        }
    }
}
