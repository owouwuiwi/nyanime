package it.lorelore.nyanime.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.theme.cinemaHairline
import eu.kanade.presentation.theme.cinemaPanel
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt

private val itemSpacing = 2.dp
private val itemShape = RoundedCornerShape(20.dp)
private const val SELECTION_DURATION_MILLIS = 180

@Composable
fun FlatNavigationSurface(content: @Composable (compact: Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val cinema = LocalCinemaGlass.current
    Surface(
        modifier = Modifier.fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = 12.dp,
                end = 12.dp,
                top = FloatingNavigationLayout.topMargin,
                bottom = FloatingNavigationLayout.bottomMargin,
            ),
        shape = RoundedCornerShape(26.dp),
        color = if (cinema) colors.cinemaPanel else colors.surfaceContainerHigh,
        border = if (cinema) colors.cinemaHairline else BorderStroke(1.dp, colors.outlineVariant),
        shadowElevation = 6.dp,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < 350.dp || LocalDensity.current.fontScale > 1.3f
            Box(Modifier.fillMaxWidth().padding(FloatingNavigationLayout.contentPadding)) {
                content(compact)
            }
        }
    }
}

@Composable
fun FlatNavigationItems(
    items: List<FloatingNavigationItem>,
    selectedIndex: Int,
    compact: Boolean,
    motionEnabled: Boolean,
    draggable: Boolean = false,
) {
    if (items.isEmpty()) return
    val currentItems by rememberUpdatedState(items)
    val direction = LocalLayoutDirection.current
    val colors = MaterialTheme.colorScheme
    val selection = items.getOrNull(selectedIndex)
    val tint = selection?.tint ?: Color.Unspecified
    val cinema = LocalCinemaGlass.current && tint == Color.Unspecified
    val indicatorColor = when {
        cinema -> colors.onSurface
        tint == Color.Unspecified -> colors.primaryContainer
        else -> tint
    }
    var dragPosition by remember { mutableFloatStateOf(Float.NaN) }
    val destination by rememberUpdatedState(selectedIndex.coerceAtLeast(0).toFloat())
    val position = remember { Animatable(destination) }
    val displayed by remember(position, motionEnabled) {
        derivedStateOf {
            when {
                !dragPosition.isNaN() -> dragPosition
                motionEnabled -> position.value
                else -> destination
            }
        }
    }
    val coveredIndex by remember(position, motionEnabled) {
        derivedStateOf(structuralEqualityPolicy()) { displayed.roundToInt() }
    }
    LaunchedEffect(motionEnabled) {
        snapshotFlow { dragPosition to destination }.collectLatest { (drag, target) ->
            when {
                !drag.isNaN() -> position.snapTo(drag)
                motionEnabled -> position.animateTo(target, tween(SELECTION_DURATION_MILLIS))
                else -> position.snapTo(target)
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().selectableGroup().drawWithCache {
            val gap = itemSpacing.roundToPx().toFloat()
            val cellWidth = ((size.width - gap * (items.size - 1)) / items.size).coerceAtLeast(0f)
            val corner = CornerRadius(20.dp.toPx())
            onDrawBehind {
                if (selection != null) {
                    val fromStart = displayed * (cellWidth + gap)
                    val left = if (layoutDirection ==
                        LayoutDirection.Ltr
                    ) {
                        fromStart
                    } else {
                        size.width - cellWidth - fromStart
                    }
                    drawRoundRect(indicatorColor, Offset(left, 0f), Size(cellWidth, size.height), corner)
                }
            }
        },
        horizontalArrangement = Arrangement.spacedBy(itemSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, item ->
            val selected = selectedIndex == index
            val drag = if (draggable && selected && items.size > 1) {
                Modifier.pointerInput(index, items.size, direction) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val step = (size.width + itemSpacing.roundToPx()).coerceAtLeast(1)
                        val sign = if (direction == LayoutDirection.Rtl) -1 else 1
                        fun move(x: Float) {
                            dragPosition = (index + sign * (x - size.width / 2f) / step)
                                .coerceIn(0f, currentItems.lastIndex.coerceAtLeast(0).toFloat())
                        }
                        try {
                            val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                                move(change.position.x)
                                change.consume()
                            } ?: return@awaitEachGesture
                            if (horizontalDrag(start.id) { change ->
                                    move(change.position.x)
                                    change.consume()
                                }
                            ) {
                                val destination = dragPosition.roundToInt()
                                if (destination != index) currentItems.getOrNull(destination)?.onClick?.invoke()
                            }
                        } finally {
                            dragPosition = Float.NaN
                        }
                    }
                }
            } else {
                Modifier
            }
            val highlighted = selection != null && coveredIndex == index
            val contentColor = when {
                !highlighted -> colors.onSurfaceVariant
                cinema -> colors.surface
                tint == Color.Unspecified -> colors.onPrimaryContainer
                else -> Color.White
            }
            val interactions = remember { MutableInteractionSource() }
            val focused by interactions.collectIsFocusedAsState()
            val focusRing = if (focused) Modifier.border(2.dp, contentColor, itemShape) else Modifier
            Column(
                Modifier.weight(1f)
                    .heightIn(min = FloatingNavigationLayout.itemMinHeight(compact))
                    .clip(itemShape)
                    .then(focusRing)
                    .then(drag)
                    .combinedClickable(
                        interactionSource = interactions,
                        indication = ripple(),
                        role = Role.Tab,
                        onClick = item.onClick,
                        onLongClick = item.onLongClick,
                        onLongClickLabel = item.longClickLabel,
                    )
                    .semantics {
                        this.selected = selected
                        contentDescription = item.label
                    }
                    .testTag(item.testTag),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item.icon?.let { icon ->
                    CompositionLocalProvider(LocalContentColor provides contentColor) {
                        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { icon(highlighted) }
                    }
                }
                Text(
                    item.label,
                    modifier = Modifier.padding(horizontal = 3.dp),
                    color = contentColor,
                    style = if (item.icon ==
                        null
                    ) {
                        MaterialTheme.typography.labelLarge
                    } else {
                        MaterialTheme.typography.labelSmall
                    },
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    maxLines = if (item.icon == null) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
