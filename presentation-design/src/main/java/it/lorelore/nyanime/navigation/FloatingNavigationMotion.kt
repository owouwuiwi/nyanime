package it.lorelore.nyanime.navigation

import androidx.compose.animation.core.FloatSpringSpec
import kotlin.math.absoluteValue

private const val TRAVEL_DAMPING = .86f
private const val TRAVEL_STIFFNESS = 600f
private const val MAX_SPEED_TABS_PER_SECOND = 10f
private const val HALF_STRETCH_SPEED_TABS_PER_SECOND = 3f
private const val STOP_DISTANCE_TABS = .0015f
private const val STOP_SPEED_TABS_PER_SECOND = .035f
private const val MAX_FRAME_NANOS = 50_000_000L
private const val NANOS_PER_SECOND = 1_000_000_000f

private val travelSpring = FloatSpringSpec(
    dampingRatio = TRAVEL_DAMPING,
    stiffness = TRAVEL_STIFFNESS,
    visibilityThreshold = STOP_DISTANCE_TABS,
)

internal data class SelectorMotion(val position: Float, val velocity: Float = 0f) {
    val stretch: Float
        get() = velocity / (velocity.absoluteValue + HALF_STRETCH_SPEED_TABS_PER_SECOND)

    fun isStillAt(target: Float): Boolean = position == target && velocity == 0f

    fun advance(target: Float, elapsedNanos: Long): SelectorMotion {
        val frameTime = elapsedNanos.coerceIn(0L, MAX_FRAME_NANOS)
        val travelLimit = MAX_SPEED_TABS_PER_SECOND * (frameTime / NANOS_PER_SECOND)
        val nextPosition = travelSpring.getValueFromNanos(frameTime, position, target, velocity)
            .coerceIn(position - travelLimit, position + travelLimit)
        val nextVelocity = travelSpring.getVelocityFromNanos(frameTime, position, target, velocity)
            .coerceIn(-MAX_SPEED_TABS_PER_SECOND, MAX_SPEED_TABS_PER_SECOND)
        return if ((nextPosition - target).absoluteValue < STOP_DISTANCE_TABS &&
            nextVelocity.absoluteValue < STOP_SPEED_TABS_PER_SECOND
        ) {
            SelectorMotion(target)
        } else {
            SelectorMotion(nextPosition, nextVelocity)
        }
    }
}
