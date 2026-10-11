package eu.kanade.tachiyomi.ui.player.session

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

internal class PlaybackServerUnavailable(cause: Throwable) : IOException(cause)

/**
 * The video job owns its server for the whole playback, including partial startup.
 * Acquire the next server only after the previous stop has returned. An extension
 * may legitimately hand the two jobs the very same object.
 */
internal class PlaybackServerLease<S : Any>(
    private val start: (S) -> Int,
    private val stop: (S) -> Unit,
    private val onStopFailure: (Exception) -> Unit,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val ownership = Mutex()

    suspend fun serve(
        create: () -> S?,
        current: () -> Boolean,
        play: suspend (Int) -> Unit,
    ) = withContext(io) {
        ownership.withLock {
            ensureActive()
            if (!current()) return@withLock
            val server = starting { checkNotNull(create()) }
            try {
                ensureActive()
                if (!current()) return@withLock
                val port = starting { start(server).also { check(it in 1..65535) } }
                // A blocking extension can return normally even after cancellation.
                ensureActive()
                if (!current()) return@withLock
                play(port)
                awaitCancellation()
            } finally {
                // stop() is synchronous. This finally runs on IO even if the job is cancelled.
                try {
                    stop(server)
                } catch (error: Exception) {
                    onStopFailure(error)
                }
            }
        }
    }

    private inline fun <T> starting(block: () -> T): T = try {
        block()
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: Exception) {
        throw PlaybackServerUnavailable(error)
    } catch (error: LinkageError) {
        throw PlaybackServerUnavailable(error)
    }
}
