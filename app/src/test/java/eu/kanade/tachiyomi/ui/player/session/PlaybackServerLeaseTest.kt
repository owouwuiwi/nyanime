package eu.kanade.tachiyomi.ui.player.session

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class PlaybackServerLeaseTest {
    private val dispatcher = StandardTestDispatcher()
    private val server = Any()
    private var stops = 0

    private fun lease(start: (Any) -> Int) = PlaybackServerLease(
        start = start,
        stop = { stops++ },
        onStopFailure = { throw it },
        io = dispatcher,
    )

    @Test
    fun missingServerOrUnboundPortNeverLoadsThePlaceholderUrl() = runTest(dispatcher) {
        val missing = lease { error("Cannot start a missing server") }
        val error = runCatching { missing.serve({ null }, { true }) { error("Unexpected load") } }.exceptionOrNull()
        assertTrue(error is PlaybackServerUnavailable)
        assertEquals(0, stops)
        for (port in listOf(-1, 0, 65_536)) {
            val result = runCatching {
                lease { port }.serve({ server }, { true }) { error("Unexpected load") }
            }
            assertTrue(result.exceptionOrNull() is PlaybackServerUnavailable)
        }
        assertEquals(3, stops)
    }

    @Test
    fun staleGenerationDuringFactoryOrStartupAlwaysReleasesItsOwnServer() = runTest(dispatcher) {
        var current = true
        val owner = lease {
            current = false
            12_345
        }
        owner.serve({ server.also { current = false } }, { current }) { error("Unexpected publication") }
        current = true
        owner.serve({ server }, { current }) { error("Unexpected publication") }
        assertEquals(2, stops)
    }

    @Test
    fun cancellationDuringStartCannotPublishTheOldVideo() = runBlocking {
        val entered = CountDownLatch(1)
        val unblock = CountDownLatch(1)
        val released = AtomicInteger()
        val updates = AtomicInteger()
        val owner = PlaybackServerLease<Any>(
            start = {
                entered.countDown()
                check(unblock.await(4, TimeUnit.SECONDS))
                12_345
            },
            stop = { released.incrementAndGet() },
            onStopFailure = { throw it },
        )
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            owner.serve({ server }, { true }) { updates.incrementAndGet() }
        }
        try {
            assertTrue(entered.await(2, TimeUnit.SECONDS))
            job.cancel()
        } finally {
            unblock.countDown()
            job.cancelAndJoin()
        }
        assertEquals(0, updates.get())
        assertEquals(1, released.get())
    }

    @Test
    fun reusedServerCannotBeRestartedBeforeItsOldStopCompletesOffMain() = runBlocking {
        val caller = Thread.currentThread()
        val firstPlaying = CompletableDeferred<Unit>()
        val secondPlaying = CompletableDeferred<Unit>()
        val stopping = CountDownLatch(1)
        val unblock = CountDownLatch(1)
        val releases = AtomicInteger()
        val started = AtomicInteger()
        val onCaller = AtomicInteger()
        val owner = PlaybackServerLease<Any>(
            start = {
                if (Thread.currentThread() === caller) onCaller.incrementAndGet()
                assertSame(server, it)
                12_000 + started.incrementAndGet()
            },
            stop = {
                if (Thread.currentThread() === caller) onCaller.incrementAndGet()
                if (releases.incrementAndGet() == 1) {
                    stopping.countDown()
                    check(unblock.await(4, TimeUnit.SECONDS))
                }
            },
            onStopFailure = { throw it },
        )
        val first = launch {
            owner.serve({ server }, { true }) { firstPlaying.complete(Unit) }
        }
        withTimeout(3_000) { firstPlaying.await() }
        first.cancel()
        val second = launch(start = CoroutineStart.UNDISPATCHED) {
            owner.serve({ server }, { true }) {
                assertEquals(12_002, it)
                secondPlaying.complete(Unit)
            }
        }
        try {
            assertTrue(stopping.await(2, TimeUnit.SECONDS))
            assertEquals(1, started.get())
            assertFalse(secondPlaying.isCompleted)
            unblock.countDown()
            withTimeout(3_000) { secondPlaying.await() }
            assertEquals(1, releases.get())
        } finally {
            unblock.countDown()
            first.cancelAndJoin()
            second.cancelAndJoin()
        }
        assertEquals(2, releases.get())
        assertEquals(0, onCaller.get())
    }

    @Test
    fun cancellationsAndPlaybackFailuresAreNotReportedAsServerStartupErrors() = runTest(dispatcher) {
        val cancelled = CancellationException("Superseded")
        val launchFailure = runCatching {
            lease { throw cancelled }.serve({ server }, { true }) { error("Unexpected load") }
        }.exceptionOrNull()
        assertPropagated(cancelled, launchFailure)
        val loadError = IOException("Load failed")
        val loadFailure = runCatching {
            lease { 12_345 }.serve({ server }, { true }) { throw loadError }
        }.exceptionOrNull()
        assertPropagated(loadError, loadFailure)
        assertEquals(2, stops)
    }

    private fun assertPropagated(original: Throwable, actual: Throwable?) {
        // Coroutine stack-trace recovery may make a same-type copy with the original as its cause.
        assertEquals(original.javaClass, actual?.javaClass)
        assertEquals(original.message, actual?.message)
        assertSame(original, actual?.cause ?: actual)
    }
}
