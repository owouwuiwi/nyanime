package it.lorelore.nyanime.presentation.design.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import it.lorelore.nyanime.presentation.design.motion.LocalMotionEnabled
import kotlin.math.cos
import kotlin.math.sin

private const val RotationMillis = 1_150
private const val FullTurn = 360f
private const val SpokeWidth = .11f
private const val SpokeInnerRadius = .275f
private const val SpokeOuterRadius = .405f
private val SpokeOpacity = listOf(1f, .14f, .14f, .18f, .24f, .33f, .47f, .64f, .82f)
private val SpokeDirections = List(SpokeOpacity.size) { index ->
    val angle = Math.toRadians(FullTurn.toDouble() * index / SpokeOpacity.size)
    Offset(sin(angle).toFloat(), -cos(angle).toFloat())
}

@Composable
fun CenteredActivityIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        ActivityIndicator(color = color)
    }
}

/** A fixed-shape indicator for tasks whose duration is unknown. */
@Composable
fun ActivityIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    isActive: Boolean = true,
) {
    val rotation = if (isActive && LocalMotionEnabled.current != false) {
        rememberInfiniteTransition(label = "activityIndicator").animateFloat(
            initialValue = 0f,
            targetValue = FullTurn,
            animationSpec = infiniteRepeatable(tween(RotationMillis, easing = LinearEasing)),
            label = "rotation",
        )
    } else {
        null
    }
    val semantics = if (isActive) Modifier.progressSemantics() else Modifier
    Canvas(
        modifier.size(20.dp)
            .then(semantics)
            .graphicsLayer { rotationZ = rotation?.value ?: 0f },
    ) {
        val diameter = size.minDimension
        SpokeDirections.forEachIndexed { index, direction ->
            drawLine(
                color = color,
                start = center + direction * (diameter * SpokeInnerRadius),
                end = center + direction * (diameter * SpokeOuterRadius),
                strokeWidth = diameter * SpokeWidth,
                cap = StrokeCap.Round,
                alpha = SpokeOpacity[index],
            )
        }
    }
}
