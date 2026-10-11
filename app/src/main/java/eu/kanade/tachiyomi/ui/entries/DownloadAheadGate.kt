package eu.kanade.tachiyomi.ui.entries

import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

/**
 * One download-ahead batch per active episode/chapter. Checking the disk, scanning the queue
 * and re-enqueuing the same titles on every playback tick would also undo manual cancellation.
 */
internal class DownloadAheadGate(private val elapsedMillis: () -> Long) {
    private var active: Request? = null

    @Synchronized
    fun begin(partId: Long): Request? {
        val previous = active
        if (previous?.partId == partId && elapsedMillis() < previous.retryAt) return null
        return Request(partId).also { active = it }
    }

    inner class Request(val partId: Long) {
        @Volatile
        var retryAt: Long = Long.MAX_VALUE
            private set

        suspend fun enqueueIfReady(action: suspend () -> Boolean) {
            val submitted = try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                logcat(LogPriority.WARN, error) { "Unable to prepare offline items" }
                false
            }
            // The following part may still be downloading. Older requests can only update their own slot.
            if (!submitted) retryAt = elapsedMillis() + 30_000L
        }
    }
}
