package eu.kanade.presentation.discovery

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.theme.LocalDarkTheme

internal val HomeCinemaRed = Color(0xFFE50914)
internal val cinemaBackground = Color(0xFF08080A)
private val cinemaMuted = Color(0xFFBEBCC3)
private val cinemaColors = darkColorScheme(
    primary = HomeCinemaRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF42191F),
    onPrimaryContainer = Color(0xFFFFE7E8),
    secondary = Color.White,
    onSecondary = cinemaBackground,
    secondaryContainer = Color(0xFF2D2C32),
    onSecondaryContainer = Color.White,
    tertiary = cinemaMuted,
    onTertiary = cinemaBackground,
    background = cinemaBackground,
    onBackground = Color.White,
    surface = cinemaBackground,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF25242A),
    onSurfaceVariant = cinemaMuted,
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFFF2F2F4),
    inverseOnSurface = cinemaBackground,
    inversePrimary = Color(0xFFAE0812),
    surfaceContainerLowest = Color(0xFF0C0C0E),
    surfaceContainerLow = Color(0xFF1A191E),
    surfaceContainer = Color(0xFF202025),
    surfaceContainerHigh = Color(0xFF29282F),
    surfaceContainerHighest = Color(0xFF34333B),
    outline = Color(0xFF84818B),
    outlineVariant = Color(0xFF404047),
)

@Composable
internal fun HomeCinemaTheme(enabled: Boolean, content: @Composable () -> Unit) {
    val colors = if (enabled) cinemaColors else MaterialTheme.colorScheme
    val dark = enabled || LocalDarkTheme.current
    val foreground = if (enabled) colors.onSurface else LocalContentColor.current
    CompositionLocalProvider(
        LocalDarkTheme provides dark,
        LocalContentColor provides foreground,
        LocalCinemaGlass provides enabled,
    ) {
        MaterialTheme(colorScheme = colors, content = content)
    }
}
