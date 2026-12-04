package it.lorelore.nyanime.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.zIndex
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import eu.kanade.presentation.theme.nyanimeGlassColors
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first

private const val ACTIVE_COLOR_MAX_OFFSET = .48f
private const val LIGHT_GLASS_TINT_OPACITY = .68f
private const val DARK_GLASS_TINT_OPACITY = .63f
private const val LIGHT_GLASS_LUMINANCE_THRESHOLD = .5f
private const val TRACK_BORDER_TINT_BLEND = .16f
private const val UNDERLAY_TOP_OPACITY = .61f
private const val UNDERLAY_BOTTOM_OPACITY = .77f
private const val DARK_DOCK_UNDERLAY_TOP_OPACITY = .57f
private const val LIGHT_DOCK_UNDERLAY_TOP_OPACITY = .46f
private const val DOCK_UNDERLAY_BOTTOM_OPACITY = .62f
private const val DARK_DOCK_REFLECTION_OPACITY = .53f
private const val LIGHT_DOCK_REFLECTION_OPACITY = .72f
private const val LIGHT_DOCK_REFRACTION_BOOST = 1.2f
private const val DOCK_REFLECTION_Z_INDEX = 1f
private const val TRACK_GRADIENT_CONTRAST = .18f
private const val LIFT_WIDTH_RATIO = .16f
private const val LIFT_HEIGHT_RATIO = .13f
private const val ELASTIC_WIDTH_RATIO = .43f
private const val ELASTIC_HEIGHT_RATIO = .36f
private const val ELASTIC_ORIGIN_SHIFT = .19f
private const val TRAILING_CORNER_NARROWING = .42f
private const val TRAVEL_LIFT = .72f
private const val HALF_TRAVEL_LIFT_STRETCH = .09f
private const val LANDING_EDGE_OVERTRAVEL_IN_TABS = .05f
private const val EXPANSION_ARRIVAL_TOLERANCE_IN_TABS = .085f
private const val RAIL_EXPANSION_MILLIS = 190
private const val EXPANDED_CONTENT_FADE_MILLIS = 110
private const val RELEASE_LOOK_AHEAD_SECONDS = .08f
private const val MAX_RELEASE_TRAVEL_IN_TABS = .45f
private const val RESTING_HIGHLIGHT_OPACITY = .81f
private const val SELECTOR_LIGHT_ANGLE = 48f
private const val SELECTOR_LIGHT_SWEEP = 32f

private val barShape = RoundedCornerShape(26.dp)
private val barElevation = 6.dp
private val glassEdgeWidth = 1.dp
private val barBlur = 7.dp
private val barRefractionDepth = 18.dp
private val barRefractionDistance = 20.dp
private val barHighlight = Highlight(width = glassEdgeWidth, style = HighlightStyle.Default(angle = 55f))
private val barShadow = Shadow(radius = 16.dp, color = Color.Black.copy(alpha = .24f))
private val indicatorSpacing = 2.dp
private val textTabMinHeight = 48.dp
private val indicatorCornerRadius = 20.dp
private val liftedCornerRadius = 34.dp
private val indicatorShape = RoundedCornerShape(indicatorCornerRadius)
private val indicatorUnderlayInset = 4.dp
private val selectorRefractionDepth = 16.dp
private const val MINIMUM_REFLECTION_BAND = .65f
private val selectorRefractionDistance = 20.dp
private val selectorLiftRefraction = 8.dp
private val selectorMotionRefraction = 5.dp
private val selectorLight = HighlightStyle.Default(angle = SELECTOR_LIGHT_ANGLE)
private val selectorHighlight = Highlight(width = 1.8.dp, style = selectorLight)
private val selectorInnerShadow = InnerShadow(radius = 6.dp, color = Color.Black.copy(alpha = .21f))
private val selectorShadow = Shadow(radius = 9.dp, color = Color.Black.copy(alpha = .31f))
private val lensLift = spring<Float>(dampingRatio = .85f, stiffness = Spring.StiffnessMediumLow)

internal enum class GlassSelectionMaterial(
    val topOpacity: Float,
    val bottomOpacity: Float,
    val chromaticAberration: Boolean,
    val reflectionOpacity: Float = 1f,
    val reflectionScale: Float = 1f,
    val reflectionZIndex: Float = 0f,
) {
    Selector(UNDERLAY_TOP_OPACITY, UNDERLAY_BOTTOM_OPACITY, chromaticAberration = true),
    DarkDock(
        DARK_DOCK_UNDERLAY_TOP_OPACITY,
        DOCK_UNDERLAY_BOTTOM_OPACITY,
        chromaticAberration = false,
        reflectionOpacity = DARK_DOCK_REFLECTION_OPACITY,
        reflectionZIndex = DOCK_REFLECTION_Z_INDEX,
    ),
    LightDock(
        LIGHT_DOCK_UNDERLAY_TOP_OPACITY,
        DOCK_UNDERLAY_BOTTOM_OPACITY,
        chromaticAberration = false,
        reflectionOpacity = LIGHT_DOCK_REFLECTION_OPACITY,
        reflectionScale = LIGHT_DOCK_REFRACTION_BOOST,
        reflectionZIndex = DOCK_REFLECTION_Z_INDEX,
    ),
}

class FloatingNavigationItem(
    val label: String,
    val testTag: String,
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)? = null,
    val longClickLabel: String? = null,
    val tint: Color = Color.Unspecified,
    val icon: (@Composable (highlighted: Boolean) -> Unit)? = null,
)

@Composable
fun FloatingNavigationSurface(backdrop: Backdrop?, content: @Composable (Boolean) -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = 12.dp,
                end = 12.dp,
                top = FloatingNavigationLayout.topMargin,
                bottom = FloatingNavigationLayout.bottomMargin,
            ),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < 350.dp || LocalDensity.current.fontScale > 1.3f
            Box(Modifier.matchParentSize().navigationGlassRail(backdrop, nyanimeGlassColors.lensTop))
            Row(
                Modifier.fillMaxWidth().padding(FloatingNavigationLayout.contentPadding),
                horizontalArrangement = Arrangement.spacedBy(indicatorSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                content(compact)
            }
        }
    }
}

/** A floating glass track with a local backdrop for selectors that do not overlay screen content. */
@Composable
fun Modifier.navigationGlassTrack(refractionEnabled: Boolean): Modifier {
    val colors = MaterialTheme.colorScheme
    val backdrop = if (refractionEnabled) {
        val gradient = remember(colors) {
            Brush.verticalGradient(
                listOf(
                    lerp(colors.surfaceContainerHigh, colors.onSurface, TRACK_GRADIENT_CONTRAST),
                    colors.surfaceContainerLow,
                ),
            )
        }
        rememberCanvasBackdrop { drawRect(gradient) }
    } else {
        null
    }
    return navigationGlassRail(backdrop, colors.outlineVariant)
}

/** Clips scrolling content to the same outline used by the glass track. */
fun Modifier.clipToNavigationGlassTrack(): Modifier = clip(barShape)

@Composable
private fun Modifier.navigationGlassRail(
    backdrop: Backdrop?,
    borderTint: Color,
): Modifier {
    val colors = MaterialTheme.colorScheme
    val body = colors.surfaceContainerHigh
    if (backdrop == null) {
        return shadow(barElevation, barShape, clip = false)
            .background(body, barShape)
            .border(glassEdgeWidth, lerp(colors.outlineVariant, borderTint, TRACK_BORDER_TINT_BLEND), barShape)
    }
    val opacity = if (body.luminance() > LIGHT_GLASS_LUMINANCE_THRESHOLD) {
        LIGHT_GLASS_TINT_OPACITY
    } else {
        DARK_GLASS_TINT_OPACITY
    }
    return drawBackdrop(
        backdrop = backdrop,
        shape = { barShape },
        effects = {
            vibrancy()
            blur(barBlur.toPx())
            lens(barRefractionDepth.toPx(), barRefractionDistance.toPx(), depthEffect = true)
        },
        highlight = { barHighlight },
        shadow = { barShadow },
        onDrawSurface = { drawRect(body.copy(alpha = opacity)) },
    )
}

@Composable
fun FloatingNavigationItems(
    items: List<FloatingNavigationItem>,
    selectedIndex: Int,
    compact: Boolean,
    elasticMotion: Boolean,
    refractionEnabled: Boolean,
    expansionIndex: Int? = null,
    expanded: Boolean = false,
    expandedContent: (@Composable () -> Unit)? = null,
) {
    if (items.isEmpty()) {
        if (expanded) expandedContent?.invoke()
        return
    }
    var pressedIndex by remember { mutableStateOf<Int?>(null) }
    var pendingSelection by remember { mutableStateOf<Int?>(null) }
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    var dragExpansionStart by remember { mutableStateOf<Float?>(null) }
    var moveFromDrag by remember { mutableStateOf(false) }
    var width by remember { mutableIntStateOf(0) }
    val gap = with(LocalDensity.current) { indicatorSpacing.roundToPx() }
    val step = (width + gap).toFloat() / items.size
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val currentItems by rememberUpdatedState(items)
    val currentSelection by rememberUpdatedState(selectedIndex)
    val selectItem: (Int) -> Unit = { index ->
        if (index != currentSelection) pendingSelection = index
        currentItems[index].onClick()
    }
    LaunchedEffect(selectedIndex, items.size) { pendingSelection = null }
    val currentExpansionIndex by rememberUpdatedState((expansionIndex ?: selectedIndex).coerceIn(items.indices))
    val dragExpansionIndex by rememberUpdatedState(expansionIndex.takeIf { expandedContent != null })
    val expanding by rememberUpdatedState(expanded)
    val expansion = remember { Animatable(if (expanded) 1f else 0f) }
    val tabsLocked by remember { derivedStateOf { expanding || expansion.value > 0f } }
    val target by remember {
        derivedStateOf {
            when {
                expanding -> dragExpansionStart ?: currentExpansionIndex.toFloat()
                tabsLocked -> currentExpansionIndex.toFloat()
                else -> dragPosition ?: (pressedIndex ?: pendingSelection ?: currentSelection).coerceAtLeast(0).toFloat()
            }
        }
    }
    val travel = remember(elasticMotion) {
        mutableStateOf(SelectorMotion((if (expanded) currentExpansionIndex else selectedIndex.coerceAtLeast(0)).toFloat()))
    }
    LaunchedEffect(elasticMotion) {
        if (!elasticMotion) return@LaunchedEffect
        snapshotFlow { target to (dragPosition != null) }.collect {
            if (!travel.value.isStillAt(target)) {
                var previousFrame = withFrameNanos { it }
                while (!travel.value.isStillAt(target)) {
                    withFrameNanos { frame ->
                        travel.value = travel.value.advance(target, frame - previousFrame, fromDrag = moveFromDrag)
                        previousFrame = frame
                    }
                }
            }
            if (dragPosition == null) moveFromDrag = false
        }
    }
    val indicatorPosition = remember(travel, elasticMotion) {
        derivedStateOf { if (elasticMotion) travel.value.position else target }
    }
    LaunchedEffect(expanded, elasticMotion, currentExpansionIndex) {
        if (!expanded) dragExpansionStart = null
        if (!elasticMotion) {
            expansion.snapTo(if (expanded) 1f else 0f)
            return@LaunchedEffect
        }
        if (expanded && dragExpansionStart == null) {
            snapshotFlow { (indicatorPosition.value - currentExpansionIndex).absoluteValue }
                .first { it <= EXPANSION_ARRIVAL_TOLERANCE_IN_TABS }
        }
        expansion.animateTo(if (expanded) 1f else 0f, tween(RAIL_EXPANSION_MILLIS, easing = FastOutSlowInEasing))
    }
    val contentReady by remember(elasticMotion) {
        derivedStateOf { expanding && (!elasticMotion || expansion.value == 1f) }
    }
    val stretch = remember(travel, direction, elasticMotion) {
        derivedStateOf {
            if (elasticMotion) direction * travel.value.stretch * (1f - expansion.value) else 0f
        }
    }
    val touched by remember { derivedStateOf { !tabsLocked && (pressedIndex != null || dragPosition != null) } }
    val glass = if (MaterialTheme.colorScheme.surfaceContainerHigh.luminance() > LIGHT_GLASS_LUMINANCE_THRESHOLD) {
        GlassSelectionMaterial.LightDock
    } else {
        GlassSelectionMaterial.DarkDock
    }
    val foreground = if (refractionEnabled && elasticMotion) rememberLayerBackdrop() else null
    val reflection = if (foreground != null) {
        val opticsTravel by remember(travel) {
            derivedStateOf {
                val motion = travel.value
                reflectionTravel(motion.hasRefractionTravel(target), motion.isStillAt(target))
            }
        }
        val sources = remember(foreground) { listOf(foreground) }
        rememberGlassReflection(sources, touched, opticsTravel) { glass.reflectionOpacity * (1f - expansion.value) }
    } else {
        null
    }
    val lift = rememberSelectorLift(touched, elasticMotion, stretch)
    val edgeOvertravel = if (elasticMotion) LANDING_EDGE_OVERTRAVEL_IN_TABS else 0f
    val lastIndex = items.lastIndex
    val lensOffset: (Float) -> Int = remember(indicatorPosition, edgeOvertravel, lastIndex) {
        { cellStep ->
            val position = indicatorPosition.value.coerceIn(-edgeOvertravel, lastIndex + edgeOvertravel)
            (position * cellStep * (1f - expansion.value)).roundToInt()
        }
    }
    val lensColor = nyanimeGlassColors.lensTop
    val drawTint: (DrawScope.(Float, Float) -> Unit)? = if (items.any { it.tint != Color.Unspecified }) {
        val palette = items.map { it.tint }
        val brush = remember(palette, lensColor, direction, step, gap) {
            val colors = palette.map { if (it == Color.Unspecified) lensColor else it }
            val orderedColors = if (direction > 0f) colors else colors.asReversed()
            selectorColorField(orderedColors, step, gap)
        }
        remember(
            brush,
            width,
            step,
            direction,
            lastIndex,
            lensOffset,
            refractionEnabled,
            indicatorPosition,
            lift,
            stretch,
        ) {
            { inset, corner ->
                val offset = lensOffset(step)
                val left = if (direction > 0f) offset.toFloat() else width - size.width - offset
                val strain = stretch.value
                val liftProgress = lift.value
                val scale = selectorScaleX(liftProgress, strain)
                // Match the shader to the stationary rail even while the lens stretches about its pivot.
                val origin = left + (1f - scale) * selectorPivotX(strain) * size.width
                val position = indicatorPosition.value
                val nearest = position.roundToInt().coerceIn(0, lastIndex)
                val physicalIndex = if (direction > 0f) nearest else lastIndex - nearest
                drawSelectorColorField(
                    brush = brush,
                    physicalOrigin = origin,
                    physicalScale = scale,
                    cellCenter = (physicalIndex + .5f) * step - gap / 2f,
                    step = step,
                    blend = selectorColorBlend(position - nearest, strain, liftProgress),
                    inset = inset,
                    corner = corner,
                    refracting = refractionEnabled,
                )
            }
        }
    } else {
        null
    }
    val press = if (tabsLocked) Modifier else Modifier.pointerInput(step, direction, items.size) {
        if (step <= 0f) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val x = if (direction > 0f) down.position.x else size.width - down.position.x
            moveFromDrag = false
            dragExpansionStart = null
            pressedIndex = (x / step).toInt().coerceIn(items.indices)
            try {
                // Move the lens on touch-down while the button owns selection and long press.
                do {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                } while (event.changes.any { it.pressed })
            } finally {
                pressedIndex = null
            }
        }
    }
    val drag = if (!tabsLocked && selectedIndex in items.indices && items.size > 1 && step > 0f) {
        Modifier.pointerInput(selectedIndex, items.size, step, direction) {
            val velocity = VelocityTracker()
            try {
                detectHorizontalDragGestures(
                    onDragStart = {
                        velocity.resetTracking()
                        moveFromDrag = true
                        dragPosition = pressedIndex?.toFloat() ?: indicatorPosition.value
                    },
                    onDragEnd = {
                        val releaseTravel = (direction * velocity.calculateVelocity().x / step * RELEASE_LOOK_AHEAD_SECONDS)
                            .coerceIn(-MAX_RELEASE_TRAVEL_IN_TABS, MAX_RELEASE_TRAVEL_IN_TABS)
                        val destination = dragPosition?.let { (it + releaseTravel).roundToInt().coerceIn(currentItems.indices) }
                        if (destination != null && destination == dragExpansionIndex) {
                            dragExpansionStart = indicatorPosition.value
                        }
                        dragPosition = null
                        if (destination != null && destination != selectedIndex) {
                            selectItem(destination)
                        }
                    },
                    onDragCancel = { dragPosition = null },
                ) { change, amount ->
                    change.consume()
                    velocity.addPosition(change.uptimeMillis, change.position)
                    dragPosition = ((dragPosition ?: selectedIndex.toFloat()) + direction * amount / step)
                        .coerceIn(0f, items.lastIndex.toFloat())
                }
            } finally {
                dragPosition = null
            }
        }
    } else {
        Modifier
    }
    Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width }.then(press).then(drag)) {
        if (tabsLocked || selectedIndex in items.indices) {
            GlassSelection(
                modifier = Modifier.matchParentSize()
                    .layout { measurable, constraints ->
                        val available = (constraints.maxWidth - gap * (items.size - 1)).coerceAtLeast(0)
                        val cellWidth = available.toFloat() / items.size
                        val fill = expansion.value
                        val lensWidth = (cellWidth + (constraints.maxWidth - cellWidth) * fill).roundToInt()
                        val indicator = measurable.measure(Constraints.fixed(lensWidth, constraints.maxHeight))
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            indicator.placeRelative(lensOffset(cellWidth + gap), 0)
                        }
                    },
                reflection = reflection,
                refractionEnabled = refractionEnabled,
                lift = lift,
                stretch = stretch,
                drawTint = drawTint,
                material = glass,
            )
        }
        Row(
            Modifier.fillMaxWidth()
                .then(if (tabsLocked) Modifier.clearAndSetSemantics {} else Modifier.selectableGroup())
                .graphicsLayer { alpha = 1f - expansion.value }
                .glassReflectionSource(foreground),
            horizontalArrangement = Arrangement.spacedBy(indicatorSpacing),
        ) {
            items.forEachIndexed { index, item ->
                FloatingNavigationButton(
                    item,
                    compact,
                    selected = selectedIndex == index,
                    enabled = !tabsLocked,
                    index = index,
                    indicator = indicatorPosition.takeIf { selectedIndex in items.indices },
                    onClick = { selectItem(index) },
                )
            }
        }
        if (expandedContent != null) {
            AnimatedVisibility(
                visible = contentReady,
                modifier = Modifier.fillMaxWidth().align(Alignment.Center),
                enter = if (elasticMotion) fadeIn(tween(EXPANDED_CONTENT_FADE_MILLIS)) else fadeIn(snap()),
                exit = ExitTransition.None,
            ) {
                CompositionLocalProvider(LocalContentColor provides nyanimeGlassColors.lensContent) { expandedContent() }
            }
        }
    }
}

private fun selectorCorner(lift: Float) = lerpDp(indicatorCornerRadius, liftedCornerRadius, lift.coerceIn(0f, 1f))

private fun selectorScaleX(lift: Float, stretch: Float): Float =
    1f + LIFT_WIDTH_RATIO * lift.coerceIn(0f, 1f) + ELASTIC_WIDTH_RATIO * stretch.absoluteValue

private fun selectorPivotX(stretch: Float): Float = .5f - ELASTIC_ORIGIN_SHIFT * stretch

@Composable
internal fun GlassSelection(
    modifier: Modifier,
    reflection: GlassReflection?,
    refractionEnabled: Boolean,
    lift: State<Float>,
    stretch: State<Float>,
    drawTint: (DrawScope.(inset: Float, corner: Float) -> Unit)? = null,
    material: GlassSelectionMaterial = GlassSelectionMaterial.Selector,
) {
    val currentTint by rememberUpdatedState(drawTint)
    val lensBackdrop = if (refractionEnabled) {
        val palette = nyanimeGlassColors
        val tintBrush = remember(palette, material) {
            Brush.verticalGradient(
                listOf(palette.lensTop.copy(alpha = material.topOpacity), palette.lensBottom.copy(alpha = material.bottomOpacity)),
            )
        }
        rememberCanvasBackdrop {
            val inset = indicatorUnderlayInset.toPx()
            if (size.minDimension > inset * 2) {
                val corner = (selectorCorner(lift.value) - indicatorUnderlayInset).toPx()
                val tint = currentTint
                if (tint != null) {
                    tint(inset, corner)
                } else {
                    drawRoundRect(
                        brush = tintBrush,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - inset * 2, size.height - inset * 2),
                        cornerRadius = CornerRadius(corner),
                    )
                }
            }
        }
    } else {
        null
    }
    GlassIndicator(modifier, lensBackdrop, lift, stretch, drawTint, reflection, material)
}

@Composable
internal fun rememberSelectorLift(pressed: Boolean, motionEnabled: Boolean, stretch: State<Float>): State<Float> {
    val touch = animateFloatAsState(
        targetValue = if (motionEnabled && pressed) 1f else 0f,
        animationSpec = if (motionEnabled) lensLift else snap(),
        label = "navigationLensLift",
    )
    return remember(touch, stretch) {
        derivedStateOf {
            val press = touch.value.coerceIn(0f, 1f)
            val strain = stretch.value.absoluteValue
            press + (1f - press) * TRAVEL_LIFT * strain / (strain + HALF_TRAVEL_LIFT_STRETCH)
        }
    }
}

@Composable
private fun GlassIndicator(
    modifier: Modifier,
    backdrop: Backdrop?,
    lift: State<Float>,
    tension: State<Float>,
    drawTint: (DrawScope.(inset: Float, corner: Float) -> Unit)?,
    reflection: GlassReflection?,
    material: GlassSelectionMaterial,
) {
    val shape = {
        val speed = tension.value
        if (speed == 0f && lift.value <= 0f) {
            indicatorShape
        } else {
            val radius = selectorCorner(lift.value)
            val left = radius * (1f - TRAILING_CORNER_NARROWING * speed.coerceAtLeast(0f))
            val right = radius * (1f - TRAILING_CORNER_NARROWING * (-speed).coerceAtLeast(0f))
            AbsoluteRoundedCornerShape(topLeft = left, topRight = right, bottomRight = right, bottomLeft = left)
        }
    }
    val deform: GraphicsLayerScope.() -> Unit = {
        val liftProgress = lift.value.coerceIn(0f, 1f)
        val speed = tension.value
        scaleX = selectorScaleX(liftProgress, speed)
        scaleY = 1f + LIFT_HEIGHT_RATIO * liftProgress - ELASTIC_HEIGHT_RATIO * speed.absoluteValue
        transformOrigin = TransformOrigin(selectorPivotX(speed), .5f)
    }
    if (backdrop == null) {
        val clipped = modifier.graphicsLayer {
            deform()
            this.shape = shape()
            clip = true
        }
        if (drawTint == null) {
            val palette = nyanimeGlassColors
            val surface = MaterialTheme.colorScheme.surfaceContainerHigh
            val solidTint = remember(palette, surface, material) {
                Brush.verticalGradient(
                    listOf(
                        palette.lensTop.copy(alpha = material.topOpacity).compositeOver(surface),
                        palette.lensBottom.copy(alpha = material.bottomOpacity).compositeOver(surface),
                    ),
                )
            }
            Box(clipped.background(solidTint))
        } else {
            Box(clipped.drawBehind { drawTint(0f, 0f) })
        }
        return
    }
    Box(modifier) {
        if (reflection != null) {
            Box(
                Modifier.matchParentSize().zIndex(material.reflectionZIndex).drawPlainBackdrop(
                    backdrop = reflection.backdrop,
                    shape = shape,
                    effects = {
                        selectorLens(
                            lift.value,
                            tension.value,
                            material.chromaticAberration,
                            reflection.strength.value,
                            material.reflectionScale,
                        )
                    },
                    layerBlock = deform,
                ),
            )
        }
        // Sibling draw layers preserve the original edge without clipping the tinted body.
        Box(
            Modifier.matchParentSize().drawBackdrop(
                backdrop = backdrop,
                shape = shape,
                effects = { selectorLens(lift.value, tension.value, material.chromaticAberration) },
                highlight = {
                    selectorHighlight.copy(
                        alpha = RESTING_HIGHLIGHT_OPACITY + (1f - RESTING_HIGHLIGHT_OPACITY) * lift.value.coerceIn(0f, 1f),
                        style = selectorLight.copy(angle = SELECTOR_LIGHT_ANGLE + SELECTOR_LIGHT_SWEEP * tension.value),
                    )
                },
                shadow = { selectorShadow },
                innerShadow = { selectorInnerShadow },
                layerBlock = deform,
            ),
        )
    }
}

private fun BackdropEffectScope.selectorLens(
    lift: Float,
    tension: Float,
    chromaticAberration: Boolean,
    strength: Float = 1f,
    displacementScale: Float = 1f,
) {
    val band = MINIMUM_REFLECTION_BAND + (1f - MINIMUM_REFLECTION_BAND) * strength
    lens(
        // Keep the optical band broad while its displacement recedes toward the rim.
        refractionHeight = selectorRefractionDepth.toPx() * band,
        refractionAmount = (selectorRefractionDistance.toPx() +
            selectorLiftRefraction.toPx() * lift.coerceIn(0f, 1f) +
            selectorMotionRefraction.toPx() * tension.absoluteValue) * strength * displacementScale,
        depthEffect = true,
        chromaticAberration = chromaticAberration,
    )
}

@Composable
private fun RowScope.FloatingNavigationButton(
    item: FloatingNavigationItem,
    compact: Boolean,
    selected: Boolean,
    enabled: Boolean,
    index: Int,
    indicator: State<Float>?,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val icon = item.icon
    val textOnly = icon == null
    val highlighted by remember(indicator, index) {
        derivedStateOf { indicator != null && (indicator.value - index).absoluteValue <= ACTIVE_COLOR_MAX_OFFSET }
    }
    val contentColor = if (highlighted) nyanimeGlassColors.lensContent else colorScheme.onSurface
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val focusColor = if (textOnly && highlighted) contentColor else colorScheme.primary
    val focusRing = if (focused) Modifier.border(glassEdgeWidth, focusColor, indicatorShape) else Modifier
    Column(
        Modifier.weight(1f)
            .heightIn(min = if (textOnly) textTabMinHeight else FloatingNavigationLayout.itemMinHeight(compact))
            .clip(indicatorShape)
            .then(focusRing)
            .combinedClickable(
                enabled = enabled,
                interactionSource = interactions,
                indication = null,
                onLongClick = item.onLongClick,
                onLongClickLabel = item.longClickLabel,
                onClick = onClick,
            )
            .semantics {
                role = Role.Tab
                this.selected = selected
                if (!textOnly) contentDescription = item.label
            }
            .testTag(item.testTag),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                    icon(highlighted)
                }
            }
        }
        Text(
            item.label,
            modifier = if (textOnly) {
                Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
            } else {
                Modifier.padding(horizontal = 3.dp)
            },
            color = contentColor,
            style = if (textOnly) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall,
            fontWeight = when {
                textOnly && selected -> FontWeight.Bold
                textOnly -> FontWeight.Medium
                selected -> FontWeight.SemiBold
                else -> FontWeight.Normal
            },
            maxLines = if (textOnly) Int.MAX_VALUE else 1,
            overflow = if (textOnly) TextOverflow.Clip else TextOverflow.Ellipsis,
            textAlign = if (textOnly) TextAlign.Center else null,
        )
    }
}
