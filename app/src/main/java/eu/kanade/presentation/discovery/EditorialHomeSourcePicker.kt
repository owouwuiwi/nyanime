package eu.kanade.presentation.discovery

import android.os.Build
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.theme.LocalNyanimeStyle
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.DeviceUtil
import it.lorelore.nyanime.navigation.GlassCategorySelection
import it.lorelore.nyanime.navigation.glassReflectionSource
import it.lorelore.nyanime.navigation.navigationGlassTrack
import kotlin.math.abs

internal data class EditorialHomeSource(val id: String, val label: String)

private val sourceRailInset = 4.dp

@Composable
internal fun EditorialHomeSourcePicker(
    choices: List<EditorialHomeSource>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
) {
    if (choices.size < 2) return
    val selectedIndex = remember(choices, selectedId) { choices.indexOfFirst { it.id == selectedId } + 1 }
    val scroll = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
    val gesture = remember(choices) { SourceRailGesture() }
    LaunchedEffect(selectedIndex, gesture) {
        gesture.pendingIndex = null
        if (scroll.layoutInfo.visibleItemsInfo.none { it.index == selectedIndex }) {
            scroll.scrollToItem(selectedIndex)
        }
    }

    val modern = LocalNyanimeStyle.current
    val active = LocalHomeContentActive.current
    val context = LocalContext.current
    val supportsRefraction = remember(context) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !DeviceUtil.isLowRamDevice(context)
    }
    val refractionEnabled = modern && active && supportsRefraction && LocalView.current.isHardwareAccelerated
    val motion = modern && appMotionEnabled() && active
    val backdrop = if (refractionEnabled && motion) rememberLayerBackdrop() else null
    val allLabel = stringResource(R.string.home_editorial_all_sources)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val verticalInset = with(LocalDensity.current) { sourceRailInset.roundToPx() }
    val currentSelection by rememberUpdatedState(selectedIndex)
    val currentSelect by rememberUpdatedState(onSelect)
    val highlightedIndex by remember(scroll, gesture, rtl, verticalInset) {
        derivedStateOf {
            val target = gesture.dragged ?: scroll.sourceBounds(gesture.focusedIndex(currentSelection), rtl, verticalInset)
            if (target == null) null else gesture.covered?.let { scroll.closestSource(it.center.x, rtl) }
        }
    }

    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        if (modern) {
            Box(Modifier.matchParentSize().navigationGlassTrack(refractionEnabled))
            SourceRailLens(
                scroll, selectedIndex, gesture, rtl, verticalInset, motion, refractionEnabled, backdrop,
                Modifier.matchParentSize(),
            )
        }
        LazyRow(
            state = scroll,
            contentPadding = if (modern) PaddingValues(horizontal = sourceRailInset) else PaddingValues(),
            horizontalArrangement = Arrangement.spacedBy(if (modern) sourceRailInset else 8.dp),
            modifier = Modifier.fillMaxWidth()
                .padding(vertical = if (modern) sourceRailInset else 0.dp)
                .glassReflectionSource(backdrop)
                .selectableGroup()
                .semantics { collectionInfo = CollectionInfo(1, choices.size + 1) },
        ) {
            items(count = choices.size + 1, key = { index -> choices.getOrNull(index - 1)?.let { "source:${it.id}" } ?: "all" }) { index ->
                val source = choices.getOrNull(index - 1)
                val label = source?.label ?: allLabel
                val selected = selectedIndex == index
                if (modern) {
                    val touch = if (active) Modifier.pointerInput(index, scroll, gesture, rtl, verticalInset) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            gesture.pressedIndex = index
                            gesture.fromDrag = false
                            try {
                                // Drag the selected glass. A swipe on any other label scrolls the rail.
                                if (index != currentSelection) {
                                    waitForUpOrCancellation()
                                    return@awaitEachGesture
                                }
                                val origin = scroll.sourceBounds(index, rtl, verticalInset) ?: return@awaitEachGesture
                                var overSlop = 0f
                                val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                                    overSlop = over
                                    change.consume()
                                } ?: return@awaitEachGesture
                                gesture.fromDrag = true
                                gesture.dragged = origin.shiftHorizontally(overSlop, scroll.layoutInfo.viewportSize.width)
                                val completed = horizontalDrag(start.id) { change ->
                                    gesture.dragged = gesture.dragged?.shiftHorizontally(
                                        change.positionChange().x, scroll.layoutInfo.viewportSize.width,
                                    )
                                    change.consume()
                                }
                                if (completed) {
                                    val center = gesture.dragged?.center?.x ?: origin.center.x
                                    val destination = scroll.closestSource(center, rtl)
                                    if (destination != null && destination != currentSelection) {
                                        gesture.pendingIndex = destination
                                        currentSelect(choices.getOrNull(destination - 1)?.id)
                                    }
                                }
                            } finally {
                                gesture.pressedIndex = null
                                gesture.dragged = null
                            }
                        }
                    } else Modifier
                    Box(
                        Modifier.heightIn(min = 48.dp).widthIn(max = 280.dp).then(touch)
                            .selectable(
                                selected = selected,
                                interactionSource = null,
                                indication = null,
                                enabled = active,
                                role = Role.Tab,
                                onClick = {
                                    if (index != currentSelection) gesture.pendingIndex = index
                                    currentSelect(source?.id)
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        SourceLabel(label, highlightedIndex?.let { it == index } ?: (!motion && selected))
                    }
                } else {
                    ClassicSourcePill(label, selected) { currentSelect(source?.id) }
                }
            }
        }
    }
}

@Composable
private fun SourceRailLens(
    scroll: LazyListState,
    selectedIndex: Int,
    gesture: SourceRailGesture,
    rtl: Boolean,
    verticalInset: Int,
    motion: Boolean,
    refractionEnabled: Boolean,
    backdrop: LayerBackdrop?,
    modifier: Modifier,
) {
    val sources = remember(backdrop) { listOfNotNull(backdrop) }
    val index by rememberUpdatedState(selectedIndex)
    val target by remember(scroll, gesture, rtl, verticalInset) {
        derivedStateOf { gesture.dragged ?: scroll.sourceBounds(gesture.focusedIndex(index), rtl, verticalInset) }
    }
    val visible = target != null
    LaunchedEffect(visible) { if (!visible) gesture.covered = null }
    GlassCategorySelection(
        target = target,
        motionEnabled = motion,
        modifier = modifier,
        refractionEnabled = refractionEnabled,
        pressed = gesture.pressedIndex != null,
        fromDrag = gesture.fromDrag,
        onSettled = { if (gesture.dragged == null) gesture.fromDrag = false },
        reflectionSources = sources,
        dockOptics = true,
        onCoveredTargetChange = { gesture.covered = it },
    )
}

@Stable
private class SourceRailGesture {
    var pressedIndex by mutableStateOf<Int?>(null)
    var pendingIndex by mutableStateOf<Int?>(null)
    var dragged by mutableStateOf<Rect?>(null)
    var fromDrag by mutableStateOf(false)
    var covered by mutableStateOf<Rect?>(null)

    fun focusedIndex(selectedIndex: Int): Int = pressedIndex ?: pendingIndex ?: selectedIndex
}

private fun LazyListState.sourceBounds(index: Int, rtl: Boolean, verticalInset: Int): Rect? {
    val viewport = layoutInfo
    val item = viewport.visibleItemsInfo.firstOrNull { it.index == index } ?: return null
    val width = viewport.viewportSize.width
    val start = item.offset - viewport.viewportStartOffset
    val left = (if (rtl) width - start - item.size else start).coerceIn(0, width)
    val right = (if (rtl) width - start else start + item.size).coerceIn(0, width)
    if (left >= right || viewport.viewportSize.height == 0) return null
    return Rect(left.toFloat(), verticalInset.toFloat(), right.toFloat(), (verticalInset + viewport.viewportSize.height).toFloat())
}

private fun LazyListState.closestSource(center: Float, rtl: Boolean): Int? {
    val viewport = layoutInfo
    val logicalCenter = if (rtl) viewport.viewportSize.width - center else center
    val offset = logicalCenter + viewport.viewportStartOffset
    return viewport.visibleItemsInfo.asSequence()
        .filter { it.offset < viewport.viewportEndOffset && it.offset + it.size > viewport.viewportStartOffset }
        .minByOrNull { abs(it.offset + it.size / 2f - offset) }
        ?.index
}

private fun Rect.shiftHorizontally(distance: Float, viewportWidth: Int): Rect {
    val newLeft = (left + distance).coerceIn(0f, (viewportWidth - width).coerceAtLeast(0f))
    return translate(newLeft - left, 0f)
}

@Composable
private fun ClassicSourcePill(label: String, selected: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onSelect,
        shape = RoundedCornerShape(percent = 50),
        color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        modifier = Modifier.heightIn(min = 48.dp).widthIn(max = 280.dp),
    ) { SourceLabel(label, selected, glass = false) }
}

@Composable
private fun SourceLabel(label: String, highlighted: Boolean, glass: Boolean = true) {
    Text(
        label,
        Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
        color = if (glass && highlighted) Color.White else Color.Unspecified,
        style = MaterialTheme.typography.labelLarge,
        // Keep the label width stable while the glass crosses it.
        fontWeight = when {
            glass -> FontWeight.SemiBold
            highlighted -> FontWeight.Bold
            else -> FontWeight.Medium
        },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
