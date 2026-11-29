package it.lorelore.nyanime.navigation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.absoluteValue

class SelectorMotionTest {
    @Test
    fun deformationGrowsWithSpeedAndMirrorsTheDirection() {
        val still = SelectorMotion(0f)
        val slow = SelectorMotion(position = 0f, velocity = 1f)
        val fast = SelectorMotion(position = 0f, velocity = 8f)

        assertEquals(0f, still.stretch)
        assertTrue(slow.stretch > 0f)
        assertTrue(fast.stretch > slow.stretch)
        assertEquals(-fast.stretch, fast.copy(velocity = -fast.velocity).stretch)
    }

    @Test
    fun distantTapAndMovingTargetUseTheSameSpeedLimit() {
        val frame = 16_000_000L
        var tap = SelectorMotion(0f)
        var drag = SelectorMotion(0f)
        repeat(50) { index ->
            val nextTap = tap.advance(4f, frame)
            val nextDrag = drag.advance((index * .12f).coerceAtMost(4f), frame)
            for ((before, after) in listOf(tap to nextTap, drag to nextDrag)) {
                assertTrue((after.position - before.position).absoluteValue <= .162f)
                assertTrue(after.velocity.absoluteValue <= 10f)
            }
            tap = nextTap
            drag = nextDrag
        }
        repeat(60) {
            tap = tap.advance(4f, frame)
            drag = drag.advance(4f, frame)
        }
        assertTrue(tap.isStillAt(4f))
        assertEquals(tap, drag)
    }

    @Test
    fun draggingBackKeepsMomentumUntilTheSpringChangesDirection() {
        val movingRight = SelectorMotion(position = 1f, velocity = 6f)
        val firstReturnFrame = movingRight.advance(0f, 4_000_000L)
        assertTrue(firstReturnFrame.stretch > 0f)
        assertTrue(firstReturnFrame.stretch < movingRight.stretch)
        var motion = firstReturnFrame
        repeat(10) { motion = motion.advance(0f, 16_000_000L) }
        assertTrue(motion.velocity < 0f)
    }
}
