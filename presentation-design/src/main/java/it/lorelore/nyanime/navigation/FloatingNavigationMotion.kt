package it.lorelore.nyanime.navigation

import androidx.compose.animation.core.FloatSpringSpec
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.MotionDurationScale
import kotlin.coroutines.coroutineContext
import kotlin.math.absoluteValue
import kotlin.math.exp
import kotlin.math.roundToInt

private const val TRAVEL_DAMPING = .86f
private const val DRAG_STIFFNESS = 600f
private const val TAP_STIFFNESS = 660f
private const val DRAG_SPEED_TABS_PER_SECOND = 10f
private const val TAP_SPEED_TABS_PER_SECOND = 12f
private const val STRETCH_SPEED_SCALE = 2.5f
private const val STOP_DISTANCE_TABS = .0015f
private const val STOP_SPEED_TABS_PER_SECOND = .035f
private const val STOP_DEFORMATION_SPEED_TABS_PER_SECOND = .075f
private const val DEFORMATION_RESPONSE_SECONDS = .05f
private const val MAX_FRAME_NANOS = 50_000_000L
private const val NANOS_PER_SECOND = 1_000_000_000f
private const val NANOS_PER_MILLISECOND = 1_000_000L
private const val RELEASE_LOOK_AHEAD_SECONDS = .08f
private const val MAX_RELEASE_TRAVEL_IN_TABS = .45f

/** Match the actual cell centres, including the half gap at each logical boundary. */
internal class SelectorTrack(private val width: Int, private val gap: Int, private val count: Int, rtl: Boolean) {
    val direction = if (rtl) -1f else 1f
    val step = (width + gap).toFloat() / count

    fun positionAt(x: Float): Float {
        val logicalX = if (direction > 0f) x else width - x
        return ((logicalX + gap / 2f) / step - .5f).coerceIn(0f, count - 1f)
    }

    fun releaseIndex(position: Float, velocityX: Float): Int {
        val travel = (direction * velocityX / step * RELEASE_LOOK_AHEAD_SECONDS)
            .coerceIn(-MAX_RELEASE_TRAVEL_IN_TABS, MAX_RELEASE_TRAVEL_IN_TABS)
        return (position + travel).roundToInt().coerceIn(0, count - 1)
    }
}

/** Spring sampling uses whole milliseconds. Preserve the fraction across high refresh rate frames. */
internal class SelectorClock {
    private var remainder = 0L

    fun advance(elapsedNanos: Long, scale: Float): Long {
        val scaled = (elapsedNanos.coerceIn(0L, MAX_FRAME_NANOS) / scale).toLong().coerceAtMost(MAX_FRAME_NANOS)
        val total = scaled + remainder
        remainder = total % NANOS_PER_MILLISECOND
        return total - remainder
    }
}

@OptIn(ExperimentalComposeUiApi::class)
internal suspend fun animateSelector(
    settled: () -> Boolean,
    snapToTarget: () -> Unit,
    advance: (Long) -> Unit,
) {
    if (settled()) return
    val durationScale = coroutineContext[MotionDurationScale]
    val clock = SelectorClock()
    var previous = Long.MIN_VALUE
    while (!settled()) {
        val scale = durationScale?.scaleFactor ?: 1f
        if (scale <= 0f) {
            snapToTarget()
            return
        }
        withFrameNanos { frame ->
            if (previous != Long.MIN_VALUE) {
                val delta = clock.advance(frame - previous, scale)
                if (delta > 0L) advance(delta)
            }
            previous = frame
        }
    }
}

private val dragSpring = FloatSpringSpec(
    dampingRatio = TRAVEL_DAMPING,
    stiffness = DRAG_STIFFNESS,
    visibilityThreshold = STOP_DISTANCE_TABS,
)
private val tapSpring = FloatSpringSpec(
    dampingRatio = TRAVEL_DAMPING,
    stiffness = TAP_STIFFNESS,
    visibilityThreshold = STOP_DISTANCE_TABS,
)

internal data class SelectorMotion(
    val position: Float,
    val velocity: Float = 0f,
    val deformationVelocity: Float = 0f,
) {
    val stretch: Float
        get() {
            val speed = deformationVelocity / (deformationVelocity.absoluteValue + STRETCH_SPEED_SCALE)
            return speed * speed.absoluteValue
        }

    fun isStillAt(target: Float): Boolean = position == target && velocity == 0f && deformationVelocity == 0f

    fun advance(target: Float, elapsedNanos: Long, fromDrag: Boolean): SelectorMotion {
        val frameTime = elapsedNanos.coerceIn(0L, MAX_FRAME_NANOS)
        if (frameTime == 0L || isStillAt(target)) return this
        val elapsedSeconds = frameTime / NANOS_PER_SECOND
        val maxSpeed = if (fromDrag) DRAG_SPEED_TABS_PER_SECOND else TAP_SPEED_TABS_PER_SECOND
        val travelSpring = if (fromDrag) dragSpring else tapSpring
        val travelLimit = maxSpeed * elapsedSeconds
        val nextPosition = travelSpring.getValueFromNanos(frameTime, position, target, velocity)
            .coerceIn(position - travelLimit, position + travelLimit)
        val nextVelocity = travelSpring.getVelocityFromNanos(frameTime, position, target, velocity)
            .coerceIn(-maxSpeed, maxSpeed)
        val arrived = (nextPosition - target).absoluteValue < STOP_DISTANCE_TABS &&
            nextVelocity.absoluteValue < STOP_SPEED_TABS_PER_SECOND
        val visiblePosition = if (arrived) target else nextPosition
        val visibleSpeed = (visiblePosition - position) / elapsedSeconds
        // Follow the rendered motion across touch samples, which can arrive on different frames.
        val blend = 1f - exp(-elapsedSeconds / DEFORMATION_RESPONSE_SECONDS)
        val deformation = deformationVelocity + (visibleSpeed - deformationVelocity) * blend
        if (arrived && deformation.absoluteValue < STOP_DEFORMATION_SPEED_TABS_PER_SECOND) return SelectorMotion(target)
        return SelectorMotion(visiblePosition, if (arrived) 0f else nextVelocity, deformation)
    }
}
