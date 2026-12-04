package eu.kanade.presentation.discovery

import it.lorelore.nyanime.navigation.navigationGlassTrack
import it.lorelore.nyanime.navigation.glassReflectionSource
import it.lorelore.nyanime.navigation.GlassCategorySelection
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.presentation.theme.LocalLiquidGlass
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.setValue
import androidx.compose.foundation.LocalIndication
import android.os.Build
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.tachiyomi.R
import it.lorelore.nyanime.navigation.FlatCategorySelection
import kotlin.math.abs

internal data class EditorialHomeSource(val id: String, val label: String)

@Composable
internal fun EditorialHomeSourcePicker(
    choices: List<EditorialHomeSource>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
) {
    if (choices.size < 2) return
    val selectedIndex = remember(choices, selectedId) { choices.indexOfFirst { it.id == selectedId } + 1 }
    val scroll = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
    val dragTarget = remember(choices) { mutableStateOf<Rect?>(null) }
    var pressed by remember(choices) { mutableStateOf(false) }
    var fromDrag by remember(choices) { mutableStateOf(false) }
    var covered by remember(choices) { mutableStateOf<Rect?>(null) }
    val useGlass = LocalLiquidGlass.current
    val railInset = if (useGlass) 4.dp else 0.dp
    val verticalInset = with(LocalDensity.current) { railInset.roundToPx() }
    val active = LocalHomeContentActive.current
    val allLabel = stringResource(R.string.home_editorial_all_sources)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentSelection by rememberUpdatedState(selectedIndex)
    val currentSelect by rememberUpdatedState(onSelect)
    val selectedBounds by remember(scroll, rtl, verticalInset) {
        derivedStateOf { scroll.sourceBounds(currentSelection, rtl, verticalInset) }
    }
    LaunchedEffect(selectedIndex) {
        if (scroll.layoutInfo.visibleItemsInfo.none { it.index == selectedIndex }) {
            scroll.scrollToItem(selectedIndex)
        }
    }

    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val motion = active && appMotionEnabled()
    val supportsRefraction = remember(context) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !DeviceUtil.isLowRamDevice(context)
    }
    val refractionEnabled = useGlass && active && supportsRefraction && LocalView.current.isHardwareAccelerated
    val backdrop = if (refractionEnabled && motion) rememberLayerBackdrop() else null
    val highlighted = if (useGlass) covered?.let { scroll.closestSource(it.center.x, rtl) } else null
    val frame = if (useGlass) Modifier.padding(horizontal = 16.dp) else Modifier.clipToBounds()
    Box(Modifier.fillMaxWidth().then(frame)) {
        if (useGlass) {
            Box(Modifier.matchParentSize().navigationGlassTrack(refractionEnabled))
            GlassCategorySelection(
                target = dragTarget.value ?: selectedBounds,
                motionEnabled = motion,
                modifier = Modifier.matchParentSize(),
                refractionEnabled = refractionEnabled,
                pressed = pressed,
                fromDrag = fromDrag,
                onSettled = { if (dragTarget.value == null) fromDrag = false },
                reflectionSources = remember(backdrop) { listOfNotNull(backdrop) },
                dockOptics = true,
                onCoveredTargetChange = { covered = it },
            )
        } else {
            Box(Modifier.matchParentSize().drawBehind {
                val viewport = scroll.layoutInfo
                for (item in viewport.visibleItemsInfo) {
                    val bounds = viewport.sourceBounds(item.offset, item.size, rtl, 0)
                    drawRoundRect(
                        colors.surfaceContainerHigh,
                        topLeft = bounds.topLeft,
                        size = bounds.size,
                        cornerRadius = CornerRadius(bounds.height / 2f),
                    )
                }
            })
            FlatCategorySelection(
                selectedBounds,
                dragBounds = { dragTarget.value },
                motionEnabled = motion,
                color = colors.primaryContainer,
                modifier = Modifier.matchParentSize(),
                radius = null,
            )
        }
        LazyRow(
            state = scroll,
            contentPadding = PaddingValues(horizontal = if (useGlass) railInset else 16.dp),
            horizontalArrangement = Arrangement.spacedBy(if (useGlass) railInset else 8.dp),
            modifier = Modifier.fillMaxWidth().padding(vertical = railInset)
                .glassReflectionSource(backdrop).selectableGroup()
                .semantics { collectionInfo = CollectionInfo(1, choices.size + 1) },
        ) {
            items(count = choices.size + 1, key = { index -> choices.getOrNull(index - 1)?.let { "source:${it.id}" } ?: "all" }) { index ->
                val source = choices.getOrNull(index - 1)
                val selected = selectedIndex == index
                val touch = if (selected && active) {
                    Modifier.pointerInput(index, choices, rtl, useGlass, verticalInset) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val origin = scroll.sourceBounds(index, rtl, verticalInset) ?: return@awaitEachGesture
                            pressed = useGlass
                            try {
                                val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                                    fromDrag = useGlass
                                    dragTarget.value = origin.shiftHorizontally(over, scroll.layoutInfo.viewportSize.width)
                                    change.consume()
                                } ?: return@awaitEachGesture
                                if (horizontalDrag(start.id) { change ->
                                        dragTarget.value = dragTarget.value?.shiftHorizontally(
                                            change.positionChange().x,
                                            scroll.layoutInfo.viewportSize.width,
                                        )
                                        change.consume()
                                    }
                                ) {
                                    val center = dragTarget.value?.center?.x ?: origin.center.x
                                    val destination = scroll.closestSource(center, rtl)
                                    if (destination != null && destination != currentSelection) {
                                        currentSelect(choices.getOrNull(destination - 1)?.id)
                                    }
                                }
                            } finally {
                                dragTarget.value = null
                                pressed = false
                            }
                        }
                    }
                } else {
                    Modifier
                }
                Box(
                    Modifier.heightIn(min = 48.dp).widthIn(max = 280.dp)
                        .clip(RoundedCornerShape(percent = 50)).then(touch)
                        .selectable(
                            selected = selected,
                            enabled = active,
                            interactionSource = null,
                            indication = if (useGlass) null else LocalIndication.current,
                            role = Role.Tab,
                            onClick = {
                                fromDrag = false
                                currentSelect(source?.id)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        source?.label ?: allLabel,
                        Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                        color = when {
                            useGlass && (highlighted == index || !motion && selected) -> Color.White
                            !useGlass && selected -> colors.onPrimaryContainer
                            else -> colors.onSurface
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = when {
                            useGlass -> FontWeight.SemiBold
                            selected -> FontWeight.Bold
                            else -> FontWeight.Medium
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun LazyListState.sourceBounds(index: Int, rtl: Boolean, inset: Int): Rect? {
    val viewport = layoutInfo
    val item = viewport.visibleItemsInfo.firstOrNull { it.index == index } ?: return null
    val bounds = viewport.sourceBounds(item.offset, item.size, rtl, inset)
    return bounds.takeUnless { it.isEmpty || it.left >= viewport.viewportSize.width || it.right <= 0f }
}

private fun androidx.compose.foundation.lazy.LazyListLayoutInfo.sourceBounds(offset: Int, size: Int, rtl: Boolean, inset: Int): Rect {
    val start = offset - viewportStartOffset
    val left = if (rtl) viewportSize.width - start - size else start
    return Rect(left.toFloat(), inset.toFloat(), (left + size).toFloat(), (inset + viewportSize.height).toFloat())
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
