package eu.kanade.tachiyomi.data.download.transfer

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A replacement waits for cancellation cleanup before touching the same item's files. */
internal class DownloadFileGate {
    private class Entry {
        val mutex = Mutex()
        var users = 0
    }

    private val entries = mutableMapOf<Long, Entry>()

    suspend fun <T> run(itemId: Long, operation: suspend () -> T): T {
        val entry = synchronized(entries) {
            entries.getOrPut(itemId, ::Entry).also { it.users++ }
        }
        try {
            return entry.mutex.withLock { operation() }
        } finally {
            synchronized(entries) {
                if (--entry.users == 0) entries.remove(itemId)
            }
        }
    }
}
