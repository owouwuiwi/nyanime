package it.lorelore.nyanime.navigation

import androidx.compose.ui.geometry.Rect
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.absoluteValue

class SelectorMotionTest {
    @Test
    fun wholeMillisecondSamplingKeepsFractionalFramesAtHighRefreshRates() {
        val clock = SelectorClock()
        val frames = List(120) { clock.advance(8_333_333L, scale = 10f) }
        assertTrue(frames.all { it == 0L || it == 1_000_000L })
        assertTrue(frames.sum() in 99_000_000L..100_000_000L)
        assertEquals(50_000_000L, clock.advance(2_000_000_000L, scale = 1f))
    }

    @Test
    fun dragCentresMirrorAndReversingAtTheEdgeDoesNotAccumulateDrift() {
        val ltr = SelectorTrack(width = 398, gap = 2, count = 4, rtl = false)
        val rtl = SelectorTrack(width = 398, gap = 2, count = 4, rtl = true)
        for (x in listOf(49f, 160f, 349f, 510f, 304f, -100f, 82f)) {
            assertEquals(ltr.positionAt(x), rtl.positionAt(398f - x))
        }
        assertEquals(3f, ltr.positionAt(510f))
        assertEquals(2.55f, ltr.positionAt(304f), .001f)
        assertEquals(0f, ltr.positionAt(-100f))
        assertEquals(1, ltr.releaseIndex(1f, 5000f))
        assertEquals(2, ltr.releaseIndex(1.3f, 500f))
        assertEquals(2, rtl.releaseIndex(1.3f, -500f))
        assertEquals(0, rtl.releaseIndex(0f, 500f))
    }

    @Test
    fun reflectionStartsFadingOnReleaseAndDoesNotFollowTheRestOfThatGesture() {
        val pressed = ReflectionActivity().update(true, ReflectionTravel.Moving)
        val released = pressed.update(false, ReflectionTravel.Moving)
        val settling = released.update(false, ReflectionTravel.Settling)

        assertTrue(pressed.reflects)
        assertFalse(released.reflects)
        assertFalse(settling.update(false, ReflectionTravel.Moving).reflects)
        assertTrue(settling.update(true, ReflectionTravel.Moving).reflects)
        assertTrue(settling.update(false, ReflectionTravel.Idle).update(false, ReflectionTravel.Moving).reflects)
    }

    @Test
    fun programmaticReflectionEndsDuringTheLastVisibleApproach() {
        val atTargetWithResidualDeformation = SelectorMotion(position = 1f, deformationVelocity = .5f)
        val entering = ReflectionActivity().update(false, reflectionTravel(true, false))
        val tail = reflectionTravel(
            atTargetWithResidualDeformation.hasRefractionTravel(1f),
            atTargetWithResidualDeformation.isStillAt(1f),
        )

        assertTrue(entering.reflects)
        assertEquals(ReflectionTravel.Settling, tail)
        assertFalse(entering.update(false, tail).reflects)
    }

    @Test
    fun reflectionReleaseChangesFromTheFirstFrameAndEasesAtTheEnd() {
        val frames = (0..15).map { reflectionReleaseEasing.transform(it / 15f) }

        assertEquals(0f, frames.first())
        assertEquals(1f, frames.last())
        assertTrue(frames.zipWithNext().all { (earlier, later) -> earlier < later })
        assertTrue(frames[1] > .06f)
        assertTrue(1f - frames[14] < .01f)
    }

    @Test
    fun deformationGrowsWithSpeedAndMirrorsTheDirection() {
        val still = SelectorMotion(0f)
        val slow = SelectorMotion(position = 0f, deformationVelocity = 1f)
        val fast = SelectorMotion(position = 0f, deformationVelocity = 8f)

        assertEquals(0f, still.stretch)
        assertTrue(slow.stretch > 0f)
        assertTrue(fast.stretch > slow.stretch)
        assertEquals(-fast.stretch, fast.copy(deformationVelocity = -fast.deformationVelocity).stretch)
    }

    @Test
    fun tapTravelsSlightlyFasterAndBothLandOnTheSameTarget() {
        val frame = 16_000_000L
        var tap = SelectorMotion(0f)
        var drag = SelectorMotion(0f)
        var tapArrival = 0
        var dragArrival = 0
        repeat(80) { index ->
            val nextTap = tap.advance(4f, frame, fromDrag = false)
            val nextDrag = drag.advance(4f, frame, fromDrag = true)
            assertTrue((nextTap.position - tap.position).absoluteValue <= .194f)
            assertTrue((nextDrag.position - drag.position).absoluteValue <= .162f)
            tap = nextTap
            drag = nextDrag
            if (tapArrival == 0 && (tap.position - 4f).absoluteValue < .06f) tapArrival = index + 1
            if (dragArrival == 0 && (drag.position - 4f).absoluteValue < .06f) dragArrival = index + 1
        }
        assertTrue(
            tapArrival > 0 && dragArrival - tapArrival in 2..8,
            "tap: $tapArrival frames, drag: $dragArrival frames",
        )
        assertTrue(tap.isStillAt(4f))
        assertEquals(tap, drag)
    }

    @Test
    fun slowDragMaintainsAnEvenShapeBetweenTouchSamples() {
        var motion = SelectorMotion(0f)
        val stretchSamples = List(80) { frame ->
            val touch = (frame / 4) * .08f
            motion = motion.advance(touch, 16_000_000L, fromDrag = true)
            motion.stretch
        }.drop(32)
        assertTrue(stretchSamples.min() > .06f)
        assertTrue(stretchSamples.max() - stretchSamples.min() < .015f)
    }

    @Test
    fun draggingBackKeepsMomentumUntilTheSpringChangesDirection() {
        val movingRight = SelectorMotion(position = 1f, velocity = 6f, deformationVelocity = 6f)
        val firstReturnFrame = movingRight.advance(0f, 4_000_000L, fromDrag = true)
        assertTrue(firstReturnFrame.stretch > 0f)
        assertTrue(firstReturnFrame.stretch < movingRight.stretch)
        var motion = firstReturnFrame
        repeat(10) { motion = motion.advance(0f, 16_000_000L, fromDrag = true) }
        assertTrue(motion.stretch < 0f)
    }

    @Test
    fun categorySelectionCanTravelToADifferentRowAndWidth() {
        val firstRow = Rect(0f, 0f, 1f, 1f)
        val secondRow = Rect(1f, 1.125f, 2.5f, 2.125f)
        var motion = CategoryMotion(firstRow).advance(secondRow, 16_000_000L)
        assertTrue(motion.bounds.center.x in firstRow.center.x..secondRow.center.x)
        assertTrue(motion.bounds.center.y > firstRow.center.y)
        assertTrue(motion.bounds.width > firstRow.width)
        repeat(80) { motion = motion.advance(secondRow, 16_000_000L) }
        assertTrue(motion.isStillAt(secondRow))
        assertEquals(secondRow, motion.bounds)
    }
}
