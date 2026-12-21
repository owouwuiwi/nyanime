package eu.kanade.tachiyomi.ui.player.session

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AwaitPlaybackSurfaceTest {
    private val foreground = MutableStateFlow(true)
    private val ready = MutableStateFlow(false)

    @Test
    fun leavingBeforeTheFirstFrameDoesNotLoseTheSelectionAfterTenSeconds() = runTest {
        val result = async { awaitPlaybackSurface(foreground, ready) }
        advanceTimeBy(9_000)
        foreground.value = false
        advanceTimeBy(45_000)
        assertFalse(result.isCompleted)
        foreground.value = true
        advanceTimeBy(2_000)
        assertFalse(result.isCompleted)
        ready.value = true
        assertTrue(result.await())
        assertEquals(0, foreground.subscriptionCount.value)
        assertEquals(0, ready.subscriptionCount.value)
    }

    @Test
    fun aStalledVisibleWindowReportsFailureWithoutCancellingTheCaller() = runTest {
        val result = async { awaitPlaybackSurface(foreground, ready) }
        advanceTimeBy(10_000)
        runCurrent()
        assertFalse(result.await())
        assertFalse(result.isCancelled)
    }

    @Test
    fun replacingAWaitingSelectionReleasesBothObservers() = runTest {
        val first = async { awaitPlaybackSurface(foreground, ready) }
        runCurrent()
        assertEquals(1, ready.subscriptionCount.value)
        first.cancelAndJoin()
        assertTrue(first.isCancelled)
        assertEquals(0, foreground.subscriptionCount.value)
        assertEquals(0, ready.subscriptionCount.value)
        ready.value = true
        assertTrue(awaitPlaybackSurface(foreground, ready))
    }
}
