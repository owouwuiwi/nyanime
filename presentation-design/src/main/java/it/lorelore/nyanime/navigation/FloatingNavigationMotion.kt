package it.lorelore.nyanime.navigation

import androidx.compose.animation.core.FloatSpringSpec
import kotlin.math.absoluteValue
import kotlin.math.exp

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
