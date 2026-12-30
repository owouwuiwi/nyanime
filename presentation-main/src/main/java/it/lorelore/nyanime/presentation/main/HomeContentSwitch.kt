package it.lorelore.nyanime.presentation.main

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.theme.nyanimeGlassColors
import it.lorelore.nyanime.navigation.FlatCategorySelection
import it.lorelore.nyanime.navigation.GlassCategorySelection
import it.lorelore.nyanime.navigation.glassReflectionSource

@Composable
fun HomeContentSwitch(
    selectedHome: String?,
    choices: List<HomeCategory>,
    contentActive: Boolean,
    motionEnabled: Boolean,
    refractionEnabled: Boolean,
    prioritizeLabel: @Composable (String) -> String,
    onSelect: (String?) -> Unit,
    onPrioritizeCategory: (HomeCategory) -> Unit,
    useGlass: Boolean,
    labelWidths: Map<String?, Dp>,
    labelContent: @Composable (HomeCategory, Color, TextStyle) -> Unit,
) {
    if (choices.isEmpty()) return
    val cinema = LocalCinemaGlass.current
    val colors = MaterialTheme.colorScheme
    val lensContent = nyanimeGlassColors.lensContent
    val cinemaLabel = colors.onSurface.copy(alpha = .9f)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val labelStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
    val direction = LocalLayoutDirection.current
    val currentChoices by rememberUpdatedState(choices)
    val currentSelect by rememberUpdatedState(onSelect)
    val currentSelection by rememberUpdatedState(selectedHome)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val horizontalPadding = 16.dp
        val available = (maxWidth - horizontalPadding * 2).coerceAtLeast(1.dp)
        val widths = remember(choices, available, density, labelStyle, textMeasurer, labelWidths) {
            choices.map { category ->
                val labelWidth = labelWidths[category.id] ?: with(density) {
                    textMeasurer.measure(AnnotatedString(category.title), style = labelStyle).size.width.toDp()
                }
                (labelWidth + 24.dp).coerceIn(64.dp, 220.dp).coerceAtMost(available)
            }
        }
        val pageWidth = remember(widths, available, cinema) {
            if (cinema) {
                val rowWidth = widths.fold(0.dp) { total, width -> total + width } + 8.dp * (widths.size - 1)
                maxOf(available, rowWidth + 1.dp)
            } else {
                available
            }
        }
        val pages = remember(widths, pageWidth, cinema) {
            if (cinema) {
                listOf(listOf(widths.indices.toList()))
            } else {
                categoryPages(
                    widths.map {
                        it.value
                    },
                    pageWidth.value,
                    8f,
                )
            }
        }
        val inset = with(density) { if (cinema) 6.dp.toPx() else 0f }
        // Avoid allocating an unbounded reflection texture for a large extension catalogue.
        val reflect = refractionEnabled && (!cinema || pageWidth <= available * 2)
        val scroll = rememberScrollState()
        val reflectionPages = if (useGlass && reflect && motionEnabled) {
            val pageWidthPx = with(density) { pageWidth.roundToPx().coerceAtLeast(1) }
            val viewportWidthPx = with(density) { maxWidth.roundToPx() }
            val horizontalPaddingPx = with(density) { horizontalPadding.roundToPx() }
            val visiblePages by remember(scroll, pageWidthPx, viewportWidthPx, horizontalPaddingPx, pages.size) {
                derivedStateOf(structuralEqualityPolicy()) {
                    val start = scroll.value - horizontalPaddingPx
                    val end = start + viewportWidthPx - 1
                    val first = (start.coerceAtLeast(0) / pageWidthPx).coerceAtMost(pages.lastIndex)
                    val last = (end.coerceAtLeast(0) / pageWidthPx).coerceAtMost(pages.lastIndex)
                    first..last
                }
            }
            visiblePages.associateWith { pageIndex -> key(pageIndex) { rememberLayerBackdrop() } }
        } else {
            emptyMap()
        }
        val contentCoordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
        val identities = remember(choices) { choices.mapTo(hashSetOf()) { it.id } }
        val categoryBounds = remember(identities) { mutableStateMapOf<String?, Rect>() }
        val gesture = remember(identities) { CategoryGlassGesture() }
        val selectedBounds by remember(categoryBounds) {
            derivedStateOf(structuralEqualityPolicy()) { categoryBounds[currentSelection] }
        }
        var coveredBounds by remember(identities) { mutableStateOf<Rect?>(null) }
        val coveredCategory by remember(categoryBounds, gesture, useGlass) {
            derivedStateOf(structuralEqualityPolicy()) {
                val coverage = if (useGlass) coveredBounds else gesture.target ?: selectedBounds
                if (coverage == null) return@derivedStateOf null
                if (gesture.target == null) {
                    currentChoices
                        .firstOrNull { it.id == currentSelection && categoryBounds[it.id] == coverage }
                        ?.orderKey
                } else {
                    currentChoices.asSequence()
                        .filter { category -> categoryBounds[category.id]?.center?.let(coverage::contains) == true }
                        .minByOrNull { categoryBounds.getValue(it.id).distanceSquaredTo(coverage.center) }
                        ?.orderKey
                }
            }
        }
        Box(
            Modifier.fillMaxWidth()
                .horizontalScroll(scroll)
                .selectableGroup()
                .padding(horizontal = horizontalPadding)
                .onPlaced { contentCoordinates.value = it },
        ) {
            HomeCategoryIndicator(
                useGlass = useGlass,
                gesture = gesture,
                selectedBounds = selectedBounds,
                motionEnabled = motionEnabled,
                modifier = Modifier.matchParentSize(),
                refractionEnabled = reflect,
                reflectionSources = reflectionPages.values.toList(),
                onCoveredTargetChange = { coveredBounds = it },
            )
            Row {
                pages.forEachIndexed { pageIndex, page ->
                    Column(
                        Modifier.width(pageWidth).glassReflectionSource(reflectionPages[pageIndex]),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        page.forEach { row ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                Arrangement.spacedBy(
                                    8.dp,
                                    if (cinema) Alignment.Start else Alignment.CenterHorizontally,
                                ),
                            ) {
                                row.forEach { index ->
                                    val category = choices[index]
                                    key(category.orderKey) {
                                        val bringIntoView = remember { BringIntoViewRequester() }
                                        val isSelected = selectedHome == category.id
                                        val anchor = if (isSelected) selectedBounds else null
                                        LaunchedEffect(anchor, pageWidth, index, contentActive) {
                                            if (anchor != null && contentActive) bringIntoView.bringIntoView()
                                        }
                                        val dragModifier = if (isSelected && contentActive) {
                                            Modifier.pointerInput(category.orderKey, widths, pages, direction) {
                                                awaitEachGesture {
                                                    val down = awaitFirstDown(requireUnconsumed = false)
                                                    gesture.pressed = true
                                                    try {
                                                        if (currentChoices.size == 1) {
                                                            waitForUpOrCancellation()
                                                            return@awaitEachGesture
                                                        }
                                                        val origin =
                                                            categoryBounds[category.id] ?: return@awaitEachGesture
                                                        val extent =
                                                            contentCoordinates.value?.size ?: return@awaitEachGesture
                                                        var overSlop = Offset.Zero
                                                        val start =
                                                            awaitTouchSlopOrCancellation(down.id) { change, movement ->
                                                                overSlop = movement
                                                                change.consume()
                                                            } ?: return@awaitEachGesture
                                                        gesture.fromDrag = true
                                                        gesture.target = origin.moveInside(overSlop, extent)
                                                        val completed = drag(start.id) { change ->
                                                            val movement = change.positionChange()
                                                            change.consume()
                                                            gesture.target =
                                                                gesture.target?.moveInside(movement, extent)
                                                        }
                                                        if (completed) {
                                                            val center = gesture.target?.center ?: origin.center
                                                            currentChoices.asSequence()
                                                                .filter { categoryBounds.containsKey(it.id) }
                                                                .minByOrNull {
                                                                    categoryBounds.getValue(
                                                                        it.id,
                                                                    ).distanceSquaredTo(center)
                                                                }
                                                                ?.let { if (it.id != category.id) currentSelect(it.id) }
                                                        }
                                                    } finally {
                                                        gesture.target = null
                                                        gesture.pressed = false
                                                    }
                                                }
                                            }
                                        } else {
                                            Modifier
                                        }
                                        Box(
                                            Modifier.width(widths[index])
                                                .heightIn(min = 48.dp)
                                                .onGloballyPositioned { chip ->
                                                    val container = contentCoordinates.value
                                                    if (container?.isAttached == true && chip.isAttached) {
                                                        val bounds = container.localBoundingBoxOf(
                                                            chip,
                                                            clipBounds = false,
                                                        )
                                                        if (bounds.width > 0f && bounds.height > 0f) {
                                                            categoryBounds[category.id] = Rect(
                                                                bounds.left,
                                                                bounds.top + inset,
                                                                bounds.right,
                                                                bounds.bottom - inset,
                                                            )
                                                        } else {
                                                            categoryBounds.remove(category.id)
                                                        }
                                                    }
                                                }
                                                .then(dragModifier)
                                                .bringIntoViewRequester(bringIntoView)
                                                .clip(RoundedCornerShape(24.dp))
                                                .then(
                                                    if (cinema &&
                                                        !isSelected
                                                    ) {
                                                        Modifier.categorySurface(
                                                            inset,
                                                            colors.surface,
                                                            colors.onSurface,
                                                        )
                                                    } else {
                                                        Modifier
                                                    },
                                                )
                                                .combinedClickable(
                                                    interactionSource = null,
                                                    indication = null,
                                                    onClick = {
                                                        gesture.fromDrag = false
                                                        currentSelect(category.id)
                                                    },
                                                    onLongClick = {
                                                        if (choices.firstOrNull() != category) {
                                                            haptics.performHapticFeedback(
                                                                HapticFeedbackType.LongPress,
                                                            )
                                                            onPrioritizeCategory(category)
                                                        }
                                                    },
                                                    onLongClickLabel = prioritizeLabel(category.title),
                                                )
                                                .semantics {
                                                    role = Role.Tab
                                                    selected = isSelected
                                                    contentDescription = "Home ${category.title}"
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            val color = when {
                                                cinema -> if (isSelected) lensContent else cinemaLabel
                                                coveredCategory != category.orderKey ->
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                useGlass -> Color.White
                                                else -> MaterialTheme.colorScheme.onPrimaryContainer
                                            }
                                            labelContent(category, color, labelStyle)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.categorySurface(inset: Float, fill: Color, outline: Color): Modifier = drawBehind {
    val rim = 1.dp.toPx()
    val height = size.height - 2 * inset - rim
    if (height <= 0f) return@drawBehind
    val origin = Offset(rim / 2, inset + rim / 2)
    val dimensions = Size((size.width - rim).coerceAtLeast(0f), height)
    val radius = CornerRadius(height / 2)
    drawRoundRect(fill.copy(alpha = .86f), origin, dimensions, radius)
    drawRoundRect(outline.copy(alpha = .12f), origin, dimensions, radius, style = Stroke(rim))
}

@Stable
private class CategoryGlassGesture {
    var target by mutableStateOf<Rect?>(null)
    var pressed by mutableStateOf(false)
    var fromDrag by mutableStateOf(false)
}

@Composable
private fun HomeCategoryIndicator(
    useGlass: Boolean,
    gesture: CategoryGlassGesture,
    selectedBounds: Rect?,
    motionEnabled: Boolean,
    modifier: Modifier,
    refractionEnabled: Boolean,
    reflectionSources: List<LayerBackdrop>,
    onCoveredTargetChange: (Rect?) -> Unit,
) {
    if (!useGlass) {
        FlatCategorySelection(
            selectedBounds = selectedBounds,
            dragBounds = { gesture.target },
            motionEnabled = motionEnabled,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = modifier,
        )
        return
    }
    GlassCategorySelection(
        target = gesture.target ?: selectedBounds,
        motionEnabled = motionEnabled,
        modifier = modifier,
        refractionEnabled = refractionEnabled,
        reflectionSources = reflectionSources,
        pressed = gesture.pressed,
        fromDrag = gesture.fromDrag,
        onCoveredTargetChange = onCoveredTargetChange,
        onSettled = { if (gesture.target == null) gesture.fromDrag = false },
    )
}

private fun Rect.distanceSquaredTo(point: Offset): Float {
    val dx = maxOf(left - point.x, point.x - right, 0f)
    val dy = maxOf(top - point.y, point.y - bottom, 0f)
    return dx * dx + dy * dy
}

private fun Rect.moveInside(movement: Offset, extent: IntSize): Rect {
    val x = (left + movement.x).coerceIn(0f, (extent.width - width).coerceAtLeast(0f))
    val y = (top + movement.y).coerceIn(0f, (extent.height - height).coerceAtLeast(0f))
    return translate(x - left, y - top)
}
