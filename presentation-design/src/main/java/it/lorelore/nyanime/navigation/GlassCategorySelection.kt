package it.lorelore.nyanime.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import kotlin.math.roundToInt

private val categoryMotionUnit = 64.dp
private const val VERTICAL_DEFORMATION_WEIGHT = .5f
private const val LIGHT_DOCK_SURFACE_LUMINANCE = .5f

/** Draws the selection behind tabs whose bounds are measured in the same parent as this indicator. */
@Composable
fun GlassCategorySelection(
    target: Rect?,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
    refractionEnabled: Boolean = false,
    pressed: Boolean = false,
    fromDrag: Boolean = false,
    onSettled: () -> Unit = {},
    reflectionSources: List<LayerBackdrop> = emptyList(),
    dockOptics: Boolean = false,
    onCoveredTargetChange: (Rect?) -> Unit,
    horizontalOffset: () -> Int = { 0 },
) {
    if (target == null) return
    val unit = with(LocalDensity.current) { categoryMotionUnit.toPx() }
    val normalized = Rect(target.left / unit, target.top / unit, target.right / unit, target.bottom / unit)
    val destination by rememberUpdatedState(normalized)
    val targetBounds by rememberUpdatedState(target)
    val onCoverageChange by rememberUpdatedState(onCoveredTargetChange)
    val settle by rememberUpdatedState(onSettled)
    val touching by rememberUpdatedState(pressed)
    val movingFromDrag by rememberUpdatedState(fromDrag)
    var travel by remember(unit, motionEnabled) { mutableStateOf(CategoryMotion(normalized)) }
    val displayed by remember(unit, motionEnabled) { derivedStateOf { if (motionEnabled) travel.bounds else destination } }
    val size by remember(unit, motionEnabled) {
        derivedStateOf(structuralEqualityPolicy()) {
            IntSize((displayed.width * unit).roundToInt(), (displayed.height * unit).roundToInt())
        }
    }
    LaunchedEffect(unit, motionEnabled) {
        snapshotFlow { destination to touching }.collect {
            if (motionEnabled && !travel.isStillAt(destination)) {
                var previousFrame = withFrameNanos { it }
                while (!travel.isStillAt(destination)) {
                    withFrameNanos { frame ->
                        travel = travel.advance(destination, frame - previousFrame, movingFromDrag)
                        previousFrame = frame
                    }
                }
            }
            if (!touching) settle()
        }
    }
    LaunchedEffect(unit, motionEnabled) {
        snapshotFlow {
            targetBounds.takeIf { displayed.contains(destination.center) }
        }.collect { onCoverageChange(it) }
    }
    val stretch = remember(unit, motionEnabled) { derivedStateOf { if (motionEnabled) travel.stretch else 0f } }
    val opticsTravel by remember(unit, motionEnabled) {
        derivedStateOf {
            if (motionEnabled) {
                val bounds = destination
                reflectionTravel(travel.hasRefractionTravel(bounds), travel.isStillAt(bounds))
            } else {
                ReflectionTravel.Idle
            }
        }
    }
    val reflectedLabels = rememberGlassReflection(reflectionSources, motionEnabled && pressed, opticsTravel)
    val lift = rememberSelectorLift(pressed, motionEnabled, stretch)
    val material = when {
        !dockOptics -> GlassSelectionMaterial.Selector
        MaterialTheme.colorScheme.surfaceContainerHigh.luminance() > LIGHT_DOCK_SURFACE_LUMINANCE -> GlassSelectionMaterial.LightDock
        else -> GlassSelectionMaterial.DarkDock
    }
    Box(modifier) {
        GlassSelection(
            modifier = Modifier.matchParentSize()
                .layout { measurable, constraints ->
                    val width = size.width.coerceAtLeast(0)
                    val height = size.height.coerceIn(0, constraints.maxHeight)
                    val lens = measurable.measure(Constraints.fixed(width, height))
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        val bounds = displayed
                        lens.place((bounds.left * unit).roundToInt() + horizontalOffset(), (bounds.top * unit).roundToInt())
                    }
                },
            reflection = reflectedLabels,
            refractionEnabled = refractionEnabled,
            lift = lift,
            stretch = stretch,
            material = material,
        )
    }
}

internal data class CategoryMotion(
    val horizontal: SelectorMotion,
    val vertical: SelectorMotion,
    val width: SelectorMotion,
    val height: SelectorMotion,
) {
    constructor(bounds: Rect) : this(
        SelectorMotion(bounds.center.x),
        SelectorMotion(bounds.center.y),
        SelectorMotion(bounds.width),
        SelectorMotion(bounds.height),
    )

    val bounds: Rect
        get() {
            val halfWidth = width.position / 2f
            val halfHeight = height.position / 2f
            return Rect(
                left = horizontal.position - halfWidth,
                top = vertical.position - halfHeight,
                right = horizontal.position + halfWidth,
                bottom = vertical.position + halfHeight,
            )
        }

    val stretch: Float
        get() = (horizontal.stretch + vertical.stretch * VERTICAL_DEFORMATION_WEIGHT).coerceIn(-1f, 1f)

    fun isStillAt(bounds: Rect): Boolean = horizontal.isStillAt(bounds.center.x) && vertical.isStillAt(bounds.center.y) &&
        width.isStillAt(bounds.width) && height.isStillAt(bounds.height)

    fun hasRefractionTravel(bounds: Rect): Boolean =
        horizontal.hasRefractionTravel(bounds.center.x) || vertical.hasRefractionTravel(bounds.center.y)

    fun advance(bounds: Rect, elapsed: Long, fromDrag: Boolean = false): CategoryMotion = CategoryMotion(
        horizontal.advance(bounds.center.x, elapsed, fromDrag),
        vertical.advance(bounds.center.y, elapsed, fromDrag),
        width.advance(bounds.width, elapsed, fromDrag),
        height.advance(bounds.height, elapsed, fromDrag),
    )
}
