package eu.kanade.tachiyomi.data.download.anime

import eu.kanade.tachiyomi.data.download.transfer.DownloadFileGate

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EpisodeDownloadGateTest {
    @Test
    fun `replacement waits for cleanup while unrelated episodes can start`() = runBlocking {
        val gate = DownloadFileGate()
        val cleaning = CompletableDeferred<Unit>()
        val finishCleanup = CompletableDeferred<Unit>()
        val previous = launch(start = CoroutineStart.UNDISPATCHED) {
            gate.run(1) {
                try {
                    awaitCancellation()
                } finally {
                    withContext(NonCancellable) {
                        cleaning.complete(Unit)
                        finishCleanup.await()
                    }
                }
            }
        }

        try {
            previous.cancel()
            withTimeout(2_000) { cleaning.await() }
            val replacementStarted = CompletableDeferred<Unit>()
            val replacement = launch(start = CoroutineStart.UNDISPATCHED) {
                gate.run(1) { replacementStarted.complete(Unit) }
            }
            assertFalse(replacementStarted.isCompleted)
            assertTrue(withTimeout(2_000) { gate.run(2) { true } })
            finishCleanup.complete(Unit)
            withTimeout(2_000) {
                replacement.join()
                replacementStarted.await()
            }
        } finally {
            finishCleanup.complete(Unit)
        }
    }
}
