package eu.kanade.presentation.discovery

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalAbsoluteTonalElevation
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTonalElevationEnabled
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isContainer
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.motion.modernMotionEnabled
import eu.kanade.presentation.motion.posterForeground
import eu.kanade.presentation.theme.LocalNyanimeStyle
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.DeviceUtil
import it.lorelore.nyanime.navigation.GlassCategorySelection
import it.lorelore.nyanime.navigation.glassReflectionSource
import tachiyomi.domain.discovery.SourceHomeGroup
import androidx.compose.ui.res.stringResource as androidStringResource

@Composable
fun DiscoveryHomeHeader(
    selectedHome: String?,
    onSelect: (String?) -> Unit,
    onBack: (() -> Unit)?,
    onSearch: (() -> Unit)?,
    onRefresh: () -> Unit,
    homes: List<SourceHomeGroup>,
    logo: SourceHomeLogo? = null,
    artworkRefreshKey: Int = 0,
    onUpdates: (() -> Unit)? = null,
    hasUpdates: Boolean = false,
    categoryOrder: String = "",
    onPrioritizeCategory: (HomeCategory) -> Unit = {},
    nativeFallback: Boolean = false,
) {
    if (!LocalNyanimeStyle.current) {
        return eu.kanade.presentation.discovery.legacy.DiscoveryHomeHeader(
            selectedHome,
            onSelect,
            onBack,
            onSearch,
            onRefresh,
            homes,
            logo,
            artworkRefreshKey,
            onUpdates,
            hasUpdates,
            nativeFallback,
        )
    }
    val host = LocalDiscoveryHeaderHost.current
    val continuity = LocalHomeContinuity.current
    if (host != null && LocalHomeContentActive.current) {
        SideEffect { host.update(logo, artworkRefreshKey, hasUpdates, onUpdates) }
    }
    val colors = MaterialTheme.colorScheme
    val headerColor = if (continuity != null) Color.Transparent else colors.background
    val background = if (headerColor == colors.surface && LocalTonalElevationEnabled.current) {
        colors.surfaceColorAtElevation(LocalAbsoluteTonalElevation.current)
    } else {
        headerColor
    }
    val foreground = if (continuity == null) Modifier.posterForeground(zIndex = 3f) else Modifier
    CompositionLocalProvider(LocalContentColor provides contentColorFor(headerColor)) {
        // Let the lifted selector draw beyond the first and last category rows.
        Column(
            foreground.background(background)
                .semantics {
                    @Suppress("DEPRECATION")
                    isContainer = true
                }
                .pointerInput(Unit) {}
                .then(if (host == null) Modifier.statusBarsPadding() else Modifier),
        ) {
            if (host == null) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(min = 54.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onBack != null) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.ArrowBack,
                                    androidStringResource(R.string.home_back),
                                )
                            }
                        }
                        SourceHomeWordmark(
                            logo,
                            Modifier.weight(1f).padding(start = 4.dp),
                            refreshKey = artworkRefreshKey,
                        )
                        HomeHeaderActions(onUpdates, hasUpdates)
                    }
                }
            }
            HomeContentSwitch(
                selectedHome,
                homes,
                categoryOrder,
                onSelect,
                onPrioritizeCategory,
                nativeFallback,
            )
        }
    }
}

@Composable
private fun HomeHeaderActions(onUpdates: (() -> Unit)?, hasUpdates: Boolean) {
    val motion = appMotionEnabled()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Crossfade(
                targetState = onUpdates != null && hasUpdates,
                animationSpec = tween(if (motion) 160 else 0),
                label = "homeUpdatesAction",
            ) { visible ->
                if (visible) {
                    IconButton(onClick = { onUpdates?.invoke() }) {
                        Icon(
                            Icons.Outlined.Adjust,
                            contentDescription = androidStringResource(R.string.home_updates),
                        )
                    }
                }
            }
        }
        eu.kanade.tachiyomi.ui.watch.WatchTogetherButton()
        it.lorelore.nyanime.notifications.NotificationAccessWarningButton()
    }
}

/** Availability and selection remain owned by the generic extension Home contract. */
@Composable
private fun HomeContentSwitch(
    selectedHome: String?,
    homes: List<SourceHomeGroup>,
    savedOrder: String,
    onSelect: (String?) -> Unit,
    onPrioritizeCategory: (HomeCategory) -> Unit,
    nativeFallback: Boolean,
) {
    val motion = modernMotionEnabled()
    val choices = remember(homes, savedOrder, nativeFallback) {
        HomeCategories.choices(homes, savedOrder, nativeFallback)
    }
    if (choices.isEmpty()) return
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val labelStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
    val context = LocalContext.current
    val supportsRefraction = remember(context) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !DeviceUtil.isLowRamDevice(context)
    }
    val refractionEnabled = supportsRefraction && LocalView.current.isHardwareAccelerated
    val direction = LocalLayoutDirection.current
    val currentChoices by rememberUpdatedState(choices)
    val currentSelect by rememberUpdatedState(onSelect)
    val currentSelection by rememberUpdatedState(selectedHome)
    val contentActive = LocalHomeContentActive.current
    val motionEnabled = motion && contentActive
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val horizontalPadding = 16.dp
        val pageWidth = (maxWidth - horizontalPadding * 2).coerceAtLeast(1.dp)
        val widths = remember(choices, pageWidth, density, labelStyle, textMeasurer) {
            choices.map { category ->
                val labelWidth = with(density) {
                    textMeasurer.measure(AnnotatedString(category.title), style = labelStyle).size.width.toDp()
                }
                (labelWidth + 24.dp).coerceIn(64.dp, 220.dp).coerceAtMost(pageWidth)
            }
        }
        val pages = remember(widths, pageWidth) {
            categoryPages(widths.map { it.value }, pageWidth.value, 8f)
        }
        val scroll = rememberScrollState()
        val reflectionPages = if (refractionEnabled && motionEnabled) {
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
        val coveredCategory by remember(categoryBounds, gesture) {
            derivedStateOf(structuralEqualityPolicy()) {
                val coverage = coveredBounds ?: return@derivedStateOf null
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
            HomeCategoryGlass(
                gesture = gesture,
                selectedBounds = selectedBounds,
                motionEnabled = motionEnabled,
                modifier = Modifier.matchParentSize(),
                refractionEnabled = refractionEnabled,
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
                                Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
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
                                                        val origin = categoryBounds[category.id] ?: return@awaitEachGesture
                                                        val extent = contentCoordinates.value?.size ?: return@awaitEachGesture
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
                                                            gesture.target = gesture.target?.moveInside(movement, extent)
                                                        }
                                                        if (completed) {
                                                            val center = gesture.target?.center ?: origin.center
                                                            currentChoices.asSequence()
                                                                .filter { categoryBounds.containsKey(it.id) }
                                                                .minByOrNull {
                                                                    categoryBounds.getValue(it.id).distanceSquaredTo(center)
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
                                                        val bounds = container.localBoundingBoxOf(chip, clipBounds = false)
                                                        if (bounds.width > 0f && bounds.height > 0f) {
                                                            categoryBounds[category.id] = bounds
                                                        } else {
                                                            categoryBounds.remove(category.id)
                                                        }
                                                    }
                                                }
                                                .then(dragModifier)
                                                .bringIntoViewRequester(bringIntoView)
                                                .clip(RoundedCornerShape(16.dp))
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
                                                    onLongClickLabel =
                                                    androidStringResource(
                                                        R.string.home_prioritize,
                                                        category.title,
                                                    ),
                                                )
                                                .semantics {
                                                    role = Role.Tab
                                                    selected = isSelected
                                                    contentDescription = "Home ${category.title}"
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                category.title,
                                                modifier = Modifier.padding(horizontal = 8.dp),
                                                color = if (coveredCategory == category.orderKey) {
                                                    Color.White
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                style = labelStyle,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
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

@Stable
private class CategoryGlassGesture {
    var target by mutableStateOf<Rect?>(null)
    var pressed by mutableStateOf(false)
    var fromDrag by mutableStateOf(false)
}

@Composable
private fun HomeCategoryGlass(
    gesture: CategoryGlassGesture,
    selectedBounds: Rect?,
    motionEnabled: Boolean,
    modifier: Modifier,
    refractionEnabled: Boolean,
    reflectionSources: List<LayerBackdrop>,
    onCoveredTargetChange: (Rect?) -> Unit,
) {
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

@PreviewLightDark
@Preview(widthDp = 320, fontScale = 1.5f)
@Composable
private fun NyanimeHomeHeaderPreview() {
    TachiyomiPreviewTheme {
        DiscoveryHomeHeader(
            null,
            {},
            null,
            {},
            {},
            homes = listOf(SourceHomeGroup("cartoons", "Cartoni", emptyList())),
        )
    }
}
