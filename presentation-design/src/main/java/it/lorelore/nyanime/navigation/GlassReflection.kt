package it.lorelore.nyanime.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.absoluteValue

private const val REFLECTION_ENTER_MILLIS = 150
private const val REFLECTION_EXIT_MILLIS = 240
private const val OPTICAL_TRAVEL_THRESHOLD = .12f
private const val REFLECTION_OPACITY_FEATHER = .75f

internal val reflectionReleaseEasing = Easing { elapsed ->
    elapsed + elapsed * elapsed * (1f - elapsed)
}

internal fun SelectorMotion.hasRefractionTravel(target: Float): Boolean =
    (position - target).absoluteValue > OPTICAL_TRAVEL_THRESHOLD

internal enum class ReflectionTravel { Moving, Settling, Idle }

internal fun reflectionTravel(moving: Boolean, settled: Boolean): ReflectionTravel = when {
    moving -> ReflectionTravel.Moving
    settled -> ReflectionTravel.Idle
    else -> ReflectionTravel.Settling
}

internal data class ReflectionActivity(val reflects: Boolean = false, val followsTouch: Boolean = false) {
    fun update(pressed: Boolean, travel: ReflectionTravel): ReflectionActivity {
        val touchOwnsTravel = pressed || (travel != ReflectionTravel.Idle && followsTouch)
        return ReflectionActivity(pressed || (travel == ReflectionTravel.Moving && !touchOwnsTravel), touchOwnsTravel)
    }
}

internal class GlassReflection(val backdrop: Backdrop, val strength: State<Float>)

fun Modifier.glassReflectionSource(backdrop: LayerBackdrop?): Modifier =
    if (backdrop == null) this else layerBackdrop(backdrop).graphicsLayer()

@Composable
internal fun rememberGlassReflection(
    sources: List<LayerBackdrop>,
    pressed: Boolean,
    travel: ReflectionTravel,
    contentAlpha: () -> Float = { 1f },
): GlassReflection? {
    if (sources.isEmpty()) return null
    val sample = if (sources.size == 1) sources.single() else rememberCombinedBackdrop(*sources.toTypedArray())
    val gesture by rememberUpdatedState(pressed to travel)
    val currentContentAlpha by rememberUpdatedState(contentAlpha)
    val animation = remember { Animatable(0f) }
    LaunchedEffect(animation) {
        var activity = ReflectionActivity()
        snapshotFlow { gesture }
            .map { (touching, moving) ->
                activity = activity.update(touching, moving)
                activity.reflects
            }
            .distinctUntilChanged()
            .collectLatest { reflects ->
                val target = if (reflects) 1f else 0f
                if (animation.value != target) {
                    animation.animateTo(
                        targetValue = target,
                        animationSpec = tween(
                            if (reflects) REFLECTION_ENTER_MILLIS else REFLECTION_EXIT_MILLIS,
                            easing = if (reflects) FastOutSlowInEasing else reflectionReleaseEasing,
                        ),
                    )
                }
            }
    }
    val strength = animation.asState()
    val backdrop = rememberBackdrop(sample) { drawForeground ->
        val phase = strength.value
        val alpha = phase * (1f + REFLECTION_OPACITY_FEATHER * (1f - phase)) * currentContentAlpha()
        if (alpha > 0f) {
            // Fade the sampled copy rather than the foreground the user reads.
            sources.forEach { it.graphicsLayer.alpha = alpha }
            drawForeground()
        }
    }
    return remember(backdrop, strength) { GlassReflection(backdrop, strength) }
}
