package eu.kanade.tachiyomi.ui.player.session

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class PlaybackSurfaceQueueTest {
    private val ready = MutableStateFlow(false)
    private val events = mutableListOf<String>()
    private val dispatcher = StandardTestDispatcher()
    private val queue = PlaybackSurfaceQueue<String>(
        dispatcher,
        ready,
        attach = { events += "attach:$it" },
        resize = { width, height -> events += "resize:${width}x$height" },
        detach = { events += "detach" },
        failure = { events += "error" },
    )

    @Test
    fun pausedVideoCanReturnToAnotherHostWithoutRestartingTheDecoder() = runTest(dispatcher) {
        queue.show("video", 640, 360)
        testScheduler.runCurrent()
        assertTrue(ready.value)
        queue.hide()
        assertFalse(ready.value)
        queue.show("video", 640, 360)
        testScheduler.runCurrent()
        assertTrue(ready.value)
        queue.hide()
        queue.show("video", 480, 270)
        queue.show("video", 320, 180)
        testScheduler.runCurrent()
        assertEquals(listOf("attach:video", "resize:640x360", "resize:320x180"), events)
        queue.close()
        queue.close()
        queue.show("video", 1280, 720)
        testScheduler.runCurrent()
        assertFalse(ready.value)
        assertEquals(listOf("attach:video", "resize:640x360", "resize:320x180", "detach"), events)
    }

    @Test
    fun surfaceLostBeforeTheWorkerStartsIsNotInitialized() = runTest(dispatcher) {
        queue.show("video", 640, 360)
        queue.hide()
        testScheduler.runCurrent()
        assertTrue(events.isEmpty())
        queue.show("video", 0, 0)
        queue.close()
        assertFalse(ready.value)
        assertTrue(events.isEmpty())
    }

    @Test
    fun delayedDisposalOfOldViewCannotDisconnectReplacementInSameWindow() = runTest(dispatcher) {
        val old = Any()
        val replacement = Any()
        val lease = PlaybackSurfaceLease<Any>(
            attach = {},
            detach = queue::hide,
            resize = { width, height -> queue.show("video", width, height) },
        )
        lease.initialized()
        lease.activate(old)
        lease.offer(old, Any(), 640, 360)
        testScheduler.runCurrent()
        assertTrue(lease.owns(old))
        lease.activate(replacement)
        assertFalse(lease.owns(old))
        assertFalse(lease.owns(replacement))
        lease.offer(replacement, Any(), 320, 180)
        lease.deactivate(old)
        lease.removed(old)
        testScheduler.runCurrent()
        assertTrue(lease.owns(replacement))
        assertTrue(ready.value)
        assertEquals(listOf("attach:video", "resize:640x360", "resize:320x180"), events)
        lease.close()
        assertFalse(lease.owns(replacement))
        queue.close()
    }

    @Test
    fun closingDuringABlockedNativeAttachDoesNotWaitOnTheUiOrDestroyTheOutputEarly() = runBlocking {
        val entered = CountDownLatch(1)
        val unblock = CountDownLatch(1)
        val detached = AtomicInteger()
        val calls = AtomicInteger()
        val errors = AtomicInteger()
        val output = PlaybackSurfaceQueue<String>(
            Dispatchers.IO,
            ready,
            attach = {
                entered.countDown()
                check(unblock.await(4, TimeUnit.SECONDS))
            },
            resize = { _, _ -> calls.incrementAndGet() },
            detach = { detached.incrementAndGet() },
            failure = { errors.incrementAndGet() },
        )
        output.show("video", 640, 360)
        try {
            assertTrue(entered.await(2, TimeUnit.SECONDS))
            output.hide()
            output.show("video", 320, 180)
            val closing = async(start = CoroutineStart.UNDISPATCHED) { output.close() }
            assertFalse(closing.isCompleted)
            assertFalse(ready.value)
            assertEquals(0, detached.get())
            unblock.countDown()
            withTimeout(3_000) { closing.await() }
        } finally {
            unblock.countDown()
            output.close()
        }
        assertFalse(ready.value)
        assertEquals(0, calls.get())
        assertEquals(1, detached.get())
        assertEquals(0, errors.get())
    }

    @Test
    fun returningWhileAttachIsBlockedAppliesOnlyTheIncomingHostSize() = runBlocking {
        val entered = CountDownLatch(1)
        val unblock = CountDownLatch(1)
        val output = PlaybackSurfaceQueue<String>(
            Dispatchers.IO,
            ready,
            attach = {
                entered.countDown()
                check(unblock.await(4, TimeUnit.SECONDS))
                events += "attach"
            },
            resize = { width, height -> events += "${width}x$height" },
            detach = { events += "detach" },
            failure = { events += "error" },
        )
        output.show("video", 1920, 1080)
        try {
            assertTrue(entered.await(2, TimeUnit.SECONDS))
            output.hide()
            output.show("video", 640, 360)
            output.hide()
            output.show("video", 320, 180)
            assertFalse(ready.value)
            unblock.countDown()
            withTimeout(3_000) { ready.first { it } }
        } finally {
            unblock.countDown()
            output.close()
        }
        assertEquals(listOf("attach", "320x180", "detach"), events)
    }

    @Test
    fun failedRendererCannotBecomeReadyOrReleaseTheSessionTwice() = runTest(dispatcher) {
        val output = PlaybackSurfaceQueue<String>(
            dispatcher,
            ready,
            attach = { events += "attach" },
            resize = { _, _ -> error("Output lost") },
            detach = { events += "detach" },
            failure = { events += it.message.orEmpty() },
        )
        output.show("video", 640, 360)
        testScheduler.runCurrent()
        output.show("video", 320, 180)
        testScheduler.runCurrent()
        assertFalse(ready.value)
        output.close()
        output.close()
        assertEquals(listOf("attach", "Output lost", "detach"), events)
    }
}
