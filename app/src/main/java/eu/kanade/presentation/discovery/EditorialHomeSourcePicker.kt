package eu.kanade.presentation.discovery

import android.os.Build
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.theme.LocalLiquidGlass
import eu.kanade.presentation.theme.nyanimeGlassColors
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.DeviceUtil
import it.lorelore.nyanime.navigation.FlatCategorySelection
import it.lorelore.nyanime.navigation.GlassCategorySelection
import it.lorelore.nyanime.navigation.clipToNavigationGlassTrack
import it.lorelore.nyanime.navigation.glassReflectionSource
import it.lorelore.nyanime.navigation.navigationGlassTrack
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import tachiyomi.domain.discovery.SourceHomeBranding
import kotlin.math.abs

private val sourceLabelHorizontalPadding = 16.dp
private val sourceWordmarkWidth = 80.dp
private val categoryToSourcesSpacing = 8.dp
private val sourceBrandHeight = 22.dp

internal data class EditorialHomeSource(
    val id: String,
    val label: String,
    val branding: SourceHomeBranding? = null,
)

@Composable
internal fun EditorialHomeSourcePicker(
    choices: List<EditorialHomeSource>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
) {
    if (choices.size < 2) return
    val showSourceBrands = sourceHomeLogoEnabled()
    val selectedIndex = remember(choices, selectedId) { choices.indexOfFirst { it.id == selectedId } + 1 }
    val scroll = rememberScrollState()
    val sourceBounds = remember(choices) { mutableStateMapOf<Int, Rect>() }
    val revealSelection = remember { BringIntoViewRequester() }
    val dragTarget = remember(choices) { mutableStateOf<Rect?>(null) }
    var pressed by remember(choices) { mutableStateOf(false) }
    var fromDrag by remember(choices) { mutableStateOf(false) }
    var covered by remember(choices) { mutableStateOf<Rect?>(null) }
    val useGlass = LocalLiquidGlass.current
    val railInset = if (useGlass) 4.dp else 0.dp
    val contentPadding = if (useGlass) railInset else 16.dp
    val density = LocalDensity.current
    val horizontalInset = with(density) { contentPadding.roundToPx().toFloat() }
    val verticalInset = with(density) { railInset.roundToPx().toFloat() }
    val active = LocalHomeContentActive.current
    val allLabel = stringResource(R.string.home_editorial_all_sources)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentSelection by rememberUpdatedState(selectedIndex)
    val currentSelect by rememberUpdatedState(onSelect)
    // The selection animates within the strip. Scrolling only moves the viewport over it.
    val scrollOffset = remember(scroll, rtl) {
        { if (rtl) scroll.value - scroll.maxValue else -scroll.value }
    }
    val selectedBounds = sourceBounds[selectedIndex]
    LaunchedEffect(selectedIndex, active, sourceBounds) {
        if (!active) return@LaunchedEffect
        val bounds = snapshotFlow { sourceBounds[selectedIndex] }.filterNotNull().first()
        val offset = scrollOffset()
        if (bounds.right + offset <= 0f || bounds.left + offset >= scroll.viewportSize) {
            revealSelection.bringIntoView()
        }
    }

    val colors = MaterialTheme.colorScheme
    val labelStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    val context = LocalContext.current
    val motion = active && appMotionEnabled()
    val supportsRefraction = remember(context) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !DeviceUtil.isLowRamDevice(context)
    }
    val refractionEnabled = useGlass && active && supportsRefraction && LocalView.current.isHardwareAccelerated
    val backdrop = if (refractionEnabled && motion) rememberLayerBackdrop() else null
    val highlighted = if (useGlass) {
        covered?.let { bounds ->
            sourceBounds.entries.minByOrNull { abs(it.value.center.x - bounds.center.x) }?.key
        }
    } else {
        null
    }
    val frame = if (useGlass) Modifier.padding(horizontal = 16.dp) else Modifier
    val viewportClip = if (useGlass) Modifier.clipToNavigationGlassTrack() else Modifier.clipToBounds()
    Box(Modifier.fillMaxWidth().padding(top = categoryToSourcesSpacing).then(frame)) {
        val viewport = Modifier.matchParentSize().then(viewportClip)
        if (useGlass) {
            Box(Modifier.matchParentSize().navigationGlassTrack(refractionEnabled))
            GlassCategorySelection(
                target = dragTarget.value ?: selectedBounds,
                motionEnabled = motion,
                modifier = viewport,
                refractionEnabled = refractionEnabled,
                pressed = pressed,
                fromDrag = fromDrag,
                onSettled = { if (dragTarget.value == null) fromDrag = false },
                reflectionSources = remember(backdrop) { listOfNotNull(backdrop) },
                dockOptics = true,
                onCoveredTargetChange = { covered = it },
                horizontalOffset = scrollOffset,
            )
        } else {
            Box(
                viewport.drawBehind {
                    val offset = scrollOffset().toFloat()
                    for (tab in sourceBounds.values) {
                        val bounds = tab.translate(offset, 0f)
                        if (bounds.right <= 0f || bounds.left >= size.width) continue
                        drawRoundRect(
                            colors.surfaceContainerHigh,
                            topLeft = bounds.topLeft,
                            size = bounds.size,
                            cornerRadius = CornerRadius(bounds.height / 2f),
                        )
                    }
                },
            )
            FlatCategorySelection(
                selectedBounds,
                dragBounds = { dragTarget.value },
                motionEnabled = motion,
                color = colors.primaryContainer,
                modifier = viewport,
                radius = null,
                horizontalOffset = scrollOffset,
            )
        }
        Box(Modifier.fillMaxWidth().then(viewportClip).padding(vertical = railInset).glassReflectionSource(backdrop)) {
            Box(
                modifier = Modifier.fillMaxWidth().horizontalScroll(
                    scroll,
                    enabled = active,
                ).padding(horizontal = contentPadding),
                propagateMinConstraints = true,
            ) {
                Row(
                    modifier = Modifier.selectableGroup().semantics {
                        collectionInfo =
                            CollectionInfo(1, choices.size + 1)
                    },
                    horizontalArrangement = Arrangement.spacedBy(if (useGlass) railInset else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (index in 0..choices.size) {
                        val source = choices.getOrNull(index - 1)
                        key(source?.id) {
                            val branding = source?.branding.takeIf { showSourceBrands }
                            val wordmark = branding?.sourceMark()
                            val selected = selectedIndex == index
                            val touch = if (selected && active) {
                                Modifier.dragSourceSelection(
                                    index = index,
                                    choices = choices,
                                    useGlass = useGlass,
                                    bounds = { sourceBounds[index] },
                                    onPress = { pressed = it },
                                    onDrag = {
                                        dragTarget.value = it
                                        if (it != null) fromDrag = useGlass
                                    },
                                    onDrop = { center ->
                                        val visibleStart = -scrollOffset().toFloat()
                                        val visibleEnd = visibleStart + scroll.viewportSize
                                        val destination = sourceBounds.entries.asSequence()
                                            .filter { it.value.right > visibleStart && it.value.left < visibleEnd }
                                            .minByOrNull { abs(it.value.center.x - center) }?.key
                                        if (destination != null && destination != currentSelection) {
                                            currentSelect(choices.getOrNull(destination - 1)?.id)
                                        }
                                    },
                                )
                            } else {
                                Modifier
                            }
                            val reveal = if (selected) Modifier.bringIntoViewRequester(revealSelection) else Modifier
                            Box(
                                Modifier.heightIn(min = 48.dp).widthIn(max = 280.dp)
                                    .onPlaced { coordinates ->
                                        val position = coordinates.positionInParent()
                                        val left = position.x + horizontalInset
                                        val top = position.y + verticalInset
                                        sourceBounds[index] = Rect(
                                            left,
                                            top,
                                            left + coordinates.size.width,
                                            top + coordinates.size.height,
                                        )
                                    }
                                    .then(reveal)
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
                                HomeSourceBrandLabel(
                                    brand = wordmark,
                                    compactFallback = branding?.sourceIcon(),
                                    label = source?.label ?: allLabel,
                                    color = when {
                                        useGlass && (highlighted == index || !motion && selected) ->
                                            nyanimeGlassColors.lensContent
                                        !useGlass && selected -> colors.onPrimaryContainer
                                        else -> colors.onSurface
                                    },
                                    style = labelStyle,
                                    imageHeight = sourceBrandHeight,
                                    modifier = Modifier.padding(
                                        horizontal = sourceLabelHorizontalPadding,
                                        vertical = 13.dp,
                                    )
                                        .then(if (wordmark != null) Modifier.width(sourceWordmarkWidth) else Modifier),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.dragSourceSelection(
    index: Int,
    choices: List<EditorialHomeSource>,
    useGlass: Boolean,
    bounds: () -> Rect?,
    onPress: (Boolean) -> Unit,
    onDrag: (Rect?) -> Unit,
    onDrop: (Float) -> Unit,
): Modifier = pointerInput(index, choices, useGlass) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var target = bounds() ?: return@awaitEachGesture
        onPress(useGlass)
        try {
            val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                target = target.translate(over, 0f)
                onDrag(target)
                change.consume()
            } ?: return@awaitEachGesture
            if (horizontalDrag(start.id) { change ->
                    target = target.translate(change.positionChange().x, 0f)
                    onDrag(target)
                    change.consume()
                }
            ) {
                onDrop(target.center.x)
            }
        } finally {
            onDrag(null)
            onPress(false)
        }
    }
}
