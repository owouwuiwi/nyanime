package it.lorelore.nyanime.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest

private val categoryMotionUnit = 64.dp

/** Paints a solid selection in the same coordinates as the tabs. */
@Composable
fun FlatCategorySelection(
    selectedBounds: Rect?,
    dragBounds: () -> Rect?,
    motionEnabled: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    radius: Dp? = 16.dp,
    horizontalOffset: () -> Int = { 0 },
) {
    if (selectedBounds == null) return
    val unit = with(LocalDensity.current) { categoryMotionUnit.toPx() }
    val destination by rememberUpdatedState(selectedBounds.scaledBy(1f / unit))
    val drag by rememberUpdatedState(dragBounds)
    val travel = remember(unit, motionEnabled) { mutableStateOf(CategoryMotion(destination)) }
    LaunchedEffect(unit, motionEnabled) {
        if (motionEnabled) {
            snapshotFlow { drag() to destination }.collectLatest { (heldBounds, target) ->
                if (heldBounds != null) {
                    travel.value = CategoryMotion(heldBounds.scaledBy(1f / unit))
                } else if (!travel.value.isStillAt(target)) {
                    var previous = withFrameNanos { it }
                    while (!travel.value.isStillAt(target)) {
                        withFrameNanos { frame ->
                            travel.value = travel.value.advance(target, frame - previous)
                            previous = frame
                        }
                    }
                }
            }
        }
    }
    Box(modifier.drawBehind {
        val bounds = drag() ?: if (motionEnabled) {
            travel.value.bounds.scaledBy(unit)
        } else {
            selectedBounds
        }
        drawRoundRect(
            color,
            topLeft = bounds.translate(horizontalOffset().toFloat(), 0f).topLeft,
            size = bounds.size,
            cornerRadius = CornerRadius(radius?.toPx() ?: bounds.height / 2f),
        )
    })
}

private fun Rect.scaledBy(scale: Float) = Rect(left * scale, top * scale, right * scale, bottom * scale)
