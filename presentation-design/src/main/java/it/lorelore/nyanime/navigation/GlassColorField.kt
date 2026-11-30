package it.lorelore.nyanime.navigation

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import kotlin.math.absoluteValue

private const val TRANSITION_HALF_CELL = .24f
private const val TRANSITION_INTERVALS = 4
private const val RESTING_PLATEAU_MARGIN_IN_CELLS = .01f
private const val FULL_COLOR_TRAVEL_IN_CELLS = .30f
private const val FULL_COLOR_STRETCH = .30f
private const val GLASS_COLOR_OPACITY = .80f
private const val GLASS_BOTTOM_OPACITY = .85f
private const val OPAQUE_COLOR_DEPTH = .28f
private const val GLASS_COLOR_DEPTH = (GLASS_BOTTOM_OPACITY - GLASS_COLOR_OPACITY) / (1f - GLASS_COLOR_OPACITY)

private val glassShade = Brush.verticalGradient(
    listOf(Color.Transparent, Color.Black.copy(alpha = GLASS_COLOR_DEPTH)),
)
private val opaqueShade = Brush.verticalGradient(
    listOf(Color.Transparent, Color.Black.copy(alpha = OPAQUE_COLOR_DEPTH)),
)

internal fun selectorColorField(colors: List<Color>, step: Float, gap: Int): Brush {
    val stops = buildList {
        add(0f to colors.first())
        for (index in 1..colors.lastIndex) {
            for (sample in 0..TRANSITION_INTERVALS) {
                val progress = sample.toFloat() / TRANSITION_INTERVALS
                val position = (index + (2f * progress - 1f) * TRANSITION_HALF_CELL) / colors.size
                val weight = progress * progress * (3f - 2f * progress)
                add(position to lerp(colors[index - 1], colors[index], weight))
            }
        }
        add(1f to colors.last())
    }
    val start = -gap / 2f
    return Brush.horizontalGradient(*stops.toTypedArray(), startX = start, endX = start + step * colors.size)
}

internal fun selectorColorBlend(centerOffset: Float, stretch: Float, lift: Float): Float {
    val progress = maxOf(
        centerOffset.absoluteValue / FULL_COLOR_TRAVEL_IN_CELLS,
        stretch.absoluteValue / FULL_COLOR_STRETCH,
        lift,
    ).coerceIn(0f, 1f)
    return progress * progress * (3f - 2f * progress)
}

internal fun DrawScope.drawSelectorColorField(
    brush: Brush,
    physicalOrigin: Float,
    physicalScale: Float,
    cellCenter: Float,
    step: Float,
    blend: Float,
    inset: Float,
    corner: Float,
    refracting: Boolean,
) {
    if (size.width <= 0f) return
    val plateau = (1f - 2f * (TRANSITION_HALF_CELL + RESTING_PLATEAU_MARGIN_IN_CELLS)) * step
    val restScale = minOf(physicalScale, plateau / size.width)
    val restOrigin = cellCenter - size.width * restScale / 2f
    val scaleX = restScale + (physicalScale - restScale) * blend
    val origin = restOrigin + (physicalOrigin - restOrigin) * blend
    val interior = Size(size.width - inset * 2f, size.height - inset * 2f)
    withTransform({
        translate(left = -origin / scaleX)
        scale(scaleX = 1f / scaleX, scaleY = 1f, pivot = Offset.Zero)
    }) {
        drawRoundRect(
            brush = brush,
            topLeft = Offset(origin + inset * scaleX, inset),
            size = Size(interior.width * scaleX, interior.height),
            cornerRadius = CornerRadius(corner * scaleX, corner),
            alpha = if (refracting) GLASS_COLOR_OPACITY else 1f,
        )
    }
    drawRoundRect(
        brush = if (refracting) glassShade else opaqueShade,
        topLeft = Offset(inset, inset),
        size = interior,
        cornerRadius = CornerRadius(corner),
    )
}
