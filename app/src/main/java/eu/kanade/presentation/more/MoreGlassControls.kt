package eu.kanade.presentation.more

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GetApp
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.motion.ModernMotion
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.theme.LocalDarkTheme
import eu.kanade.tachiyomi.R
import kotlin.math.min

private val IconWellSize = 34.dp
private val IconWellCornerRadius = 12.dp
private val SwitchWidth = 48.dp
private val SwitchHeight = 29.dp
private val ThumbMargin = 4.dp
private val DarkPanelTint = Color(0xFF372732)
private val LightPanelTint = Color(0xFFFFF8ED)
private val DarkSwitchOn = Color(0xFFAD1D47)
private val LightSwitchOn = Color(0xFFF13623)
private val DarkSwitchHighlight = Color(0xFFFCE6EE)
private val LightSwitchHighlight = Color(0xFFFFF3DC)

@Composable
internal fun morePanelTint(): Color {
    val colors = MaterialTheme.colorScheme
    val accent = if (LocalDarkTheme.current) DarkPanelTint else LightPanelTint
    return lerp(colors.surfaceContainer, accent, .34f).copy(alpha = if (LocalDarkTheme.current) .68f else .78f)
}

@Composable
internal fun Modifier.moreGlassPanel(shape: Shape): Modifier = background(morePanelTint(), shape)

@Composable
internal fun MoreIconWell(icon: ImageVector, emphasized: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val tint = morePanelTint().copy(alpha = 1f)
    val motion = appMotionEnabled()
    val emphasis = animateFloatAsState(
        targetValue = if (emphasized) 1f else 0f,
        animationSpec = remember(motion) { ModernMotion.controlResponse(motion) },
        label = "moreIconWellEmphasis",
    )
    Box(
        Modifier.size(IconWellSize).drawWithCache {
            val normal = Brush.linearGradient(listOf(lerp(tint, Color.White, .18f), colors.surfaceContainerHigh))
            val highlighted = Brush.linearGradient(listOf(lerp(tint, Color.White, .32f), colors.surfaceContainerHigh))
            val corner = CornerRadius(IconWellCornerRadius.toPx())
            onDrawBehind {
                drawRoundRect(normal, cornerRadius = corner)
                val intensity = emphasis.value.coerceIn(0f, 1f)
                if (intensity > 0f) drawRoundRect(highlighted, cornerRadius = corner, alpha = intensity)
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        MoreSatinIcon(icon, Modifier.size(19.dp))
    }
}

@Composable
internal fun MoreSatinIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    dark: Boolean = LocalDarkTheme.current,
    fallbackTint: Color = MaterialTheme.colorScheme.onSurface,
) {
    val drawable = when (icon) {
        Icons.Outlined.GetApp -> if (dark) R.drawable.ic_more_download_satin_dark else R.drawable.ic_more_download_satin_light
        Icons.Outlined.Explore -> if (dark) R.drawable.ic_more_explore_satin_dark else R.drawable.ic_more_explore_satin_light
        Icons.Outlined.Settings -> if (dark) R.drawable.ic_more_settings_satin_dark else R.drawable.ic_more_settings_satin_light
        Icons.Outlined.History -> if (dark) R.drawable.ic_more_history_satin_dark else R.drawable.ic_more_history_satin_light
        Icons.Outlined.QueryStats -> if (dark) R.drawable.ic_more_query_stats_satin_dark else R.drawable.ic_more_query_stats_satin_light
        Icons.Outlined.CloudOff -> if (dark) R.drawable.ic_more_cloud_off_satin_dark else R.drawable.ic_more_cloud_off_satin_light
        Icons.Outlined.VisibilityOff -> if (dark) R.drawable.ic_more_visibility_off_satin_dark else R.drawable.ic_more_visibility_off_satin_light
        else -> null
    }
    if (drawable == null) {
        Icon(icon, contentDescription = null, modifier = modifier, tint = fallbackTint)
    } else {
        Icon(painterResource(drawable), contentDescription = null, modifier = modifier, tint = Color.Unspecified)
    }
}

@Composable
internal fun MoreModeRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val focused by interactions.collectIsFocusedAsState()
    Row(
        Modifier.fillMaxWidth().toggleable(
            value = checked,
            interactionSource = interactions,
            indication = null,
            role = Role.Switch,
            onValueChange = onCheckedChange,
        ).heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MoreIconWell(icon, emphasized = pressed || focused)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        MoreLiquidSwitch(checked, pressed)
    }
}

@Composable
private fun MoreLiquidSwitch(checked: Boolean, pressed: Boolean) {
    val motion = appMotionEnabled()
    val response = remember(motion) { ModernMotion.controlResponse(motion) }
    val progress = animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = response,
        label = "moreModePosition",
    )
    val pressure = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = response,
        label = "moreModePressure",
    )
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val inactive = MaterialTheme.colorScheme.outlineVariant
    val dark = LocalDarkTheme.current
    val active = if (dark) DarkSwitchOn else LightSwitchOn
    val highlight = if (dark) DarkSwitchHighlight else LightSwitchHighlight
    Canvas(Modifier.size(SwitchWidth, SwitchHeight)) {
        val phase = progress.value.coerceIn(0f, 1f)
        val y = size.height / 2f
        val track = lerp(inactive, active, phase)
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(lerp(track, Color.White, .16f), track)),
            cornerRadius = CornerRadius(y),
        )
        val minX = y
        val maxX = size.width - y
        val centre = if (rtl) maxX - (maxX - minX) * phase else minX + (maxX - minX) * phase
        val radius = min(y, size.width / 2f) - ThumbMargin.toPx()
        val spread = if (motion) 1.dp.toPx() * pressure.value else 0f
        val bounds = Size((radius + spread) * 2f, radius * 2f)
        val origin = Offset(centre - radius - spread, y - radius)
        val thumbTint = lerp(track, highlight, .67f)
        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, thumbTint, lerp(track, thumbTint, .78f)),
                center = Offset(centre - radius * .28f, y - radius * .50f),
                radius = radius * 2f,
            ),
            topLeft = origin,
            size = bounds,
            cornerRadius = CornerRadius(radius),
        )
    }
}
