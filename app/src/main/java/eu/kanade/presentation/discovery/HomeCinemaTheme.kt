package eu.kanade.presentation.discovery

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.theme.LocalDarkTheme

internal val HomeCinemaRed = Color(0xFFE50914)
private val cinemaBlack = Color(0xFF08080A)
private val cinemaWhite = Color(0xFFFAFAFC)
private val cinemaInk = Color(0xFF151519)
private val cinemaMuted = Color(0xFFBEBCC3)
private val cinemaDark = darkColorScheme(
    primary = HomeCinemaRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF42191F),
    onPrimaryContainer = Color(0xFFFFE7E8),
    secondary = Color.White,
    onSecondary = cinemaBlack,
    secondaryContainer = Color(0xFF2D2C32),
    onSecondaryContainer = Color.White,
    tertiary = cinemaMuted,
    onTertiary = cinemaBlack,
    background = cinemaBlack,
    onBackground = Color.White,
    surface = cinemaBlack,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF25242A),
    onSurfaceVariant = cinemaMuted,
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFFF2F2F4),
    inverseOnSurface = cinemaBlack,
    inversePrimary = Color(0xFFAE0812),
    surfaceContainerLowest = Color(0xFF0C0C0E),
    surfaceContainerLow = Color(0xFF1A191E),
    surfaceContainer = Color(0xFF202025),
    surfaceContainerHigh = Color(0xFF29282F),
    surfaceContainerHighest = Color(0xFF34333B),
    outline = Color(0xFF84818B),
    outlineVariant = Color(0xFF404047),
)

private val cinemaLight = lightColorScheme(
    primary = HomeCinemaRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE1E4),
    onPrimaryContainer = Color(0xFF8A0710),
    secondary = cinemaInk,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9E9ED),
    onSecondaryContainer = cinemaInk,
    tertiary = Color(0xFF505059),
    onTertiary = Color.White,
    background = cinemaWhite,
    onBackground = cinemaInk,
    surface = cinemaWhite,
    onSurface = cinemaInk,
    surfaceVariant = Color(0xFFEDEDF1),
    onSurfaceVariant = Color(0xFF494951),
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFF232329),
    inverseOnSurface = cinemaWhite,
    inversePrimary = Color(0xFFFFB1B6),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF6F6F8),
    surfaceContainer = Color(0xFFF0F0F3),
    surfaceContainerHigh = Color(0xFFEAEAF0),
    surfaceContainerHighest = Color(0xFFE0E0E6),
    outline = Color(0xFF6D6D75),
    outlineVariant = Color(0xFFC9C9D1),
)

internal fun homeCinemaColors(dark: Boolean): ColorScheme = if (dark) cinemaDark else cinemaLight

internal val ColorScheme.homePanel: Color
    get() = if (background == cinemaWhite) surfaceContainerLowest else surfaceContainerLow

internal val ColorScheme.homeHairline: BorderStroke
    get() = BorderStroke(1.dp, onSurface.copy(alpha = .085f))

@Composable
internal fun HomeCinemaTheme(enabled: Boolean, content: @Composable () -> Unit) {
    val colors = if (enabled) homeCinemaColors(LocalDarkTheme.current) else MaterialTheme.colorScheme
    val foreground = if (enabled) colors.onSurface else LocalContentColor.current
    CompositionLocalProvider(
        LocalContentColor provides foreground,
        LocalCinemaGlass provides enabled,
    ) {
        MaterialTheme(colorScheme = colors, content = content)
    }
}
