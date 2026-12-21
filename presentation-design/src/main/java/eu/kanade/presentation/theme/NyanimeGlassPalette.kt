package eu.kanade.presentation.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

internal object NyanimeAccents {
    val red = Color(0xFFFF3C21)
    val redContainer = Color(0xFFB9210B)
    val scarlet = Color(0xFFF52911)
    val orangeInk = Color(0xFFC43F00)
    val orangeContainer = Color(0xFFFFE4CC)
    val orangeHighlight = Color(0xFFFFA353)
    val redControl = Color(0xFFF23806)
}

data class NyanimeGlassColors(
    val lensTop: Color,
    val lensBottom: Color,
    val lensContent: Color,
    val panelTint: Color,
    val switchHighlight: Color,
    val artworkShade: Color,
    val artworkGlow: Color,
    val artworkAccent: Color,
    val artworkMuted: Color,
    val actionTint: Color,
    val shortcutSurface: Color,
    val shortcutGlow: Color,
    val shortcutFade: Color,
) {
    val activeControl: Color get() = NyanimeAccents.redControl
    val artworkForeground: Color get() = Color(0xFFFFF8EE)
}

private val darkGlass = NyanimeGlassColors(
    lensTop = NyanimeAccents.red,
    lensBottom = NyanimeAccents.scarlet,
    lensContent = Color.White,
    panelTint = Color(0xFF35241E),
    switchHighlight = Color(0xFFFFE5CE),
    artworkShade = Color(0xFF21100B),
    artworkGlow = Color(0xFF721F0C),
    artworkAccent = NyanimeAccents.orangeHighlight,
    artworkMuted = Color(0xFFF4D8C0),
    actionTint = Color(0xFF27140C),
    shortcutSurface = Color(0xFF291812),
    shortcutGlow = Color(0xFF552113),
    shortcutFade = Color(0xFF2C1C16),
)

/** Scope neutral controls to the cinema surfaces without changing the selected theme elsewhere. */
val LocalCinemaGlass = staticCompositionLocalOf { false }

private val cinemaDarkGlass = darkGlass.copy(
    lensTop = Color(0xFF686870),
    lensBottom = Color(0xFF38383E),
    panelTint = Color(0xFF17171A),
    switchHighlight = Color.White,
    artworkShade = Color(0xFF09090B),
    artworkGlow = Color(0xFF38121B),
    artworkAccent = Color(0xFFFF6570),
    artworkMuted = Color(0xFFD8D8DF),
    actionTint = Color(0xFF111114),
    shortcutSurface = Color(0xFF19191D),
    shortcutGlow = Color(0xFF32323A),
    shortcutFade = Color(0xFF121215),
)

private val cinemaLightGlass = cinemaDarkGlass.copy(
    lensTop = Color(0xFFE1E1E7),
    lensBottom = Color(0xFFBDBDC7),
    lensContent = Color(0xFF111116),
    panelTint = Color(0xFFFAFAFC),
    shortcutSurface = Color(0xFFF9F9FC),
    shortcutGlow = Color(0xFFE6E6EB),
    shortcutFade = Color(0xFFF3F3F6),
)

private val lightGlass = NyanimeGlassColors(
    lensTop = Color(0xFFFF5900),
    lensBottom = Color(0xFFD83400),
    lensContent = Color(0xFF2D180B),
    panelTint = Color(0xFFFFF8ED),
    switchHighlight = Color(0xFFFFF0D8),
    artworkShade = Color(0xFF34190A),
    artworkGlow = Color(0xFFA03108),
    artworkAccent = Color(0xFFFFC078),
    artworkMuted = Color(0xFFFFE0C1),
    actionTint = Color(0xFF391D0E),
    shortcutSurface = Color(0xFFFFF8EC),
    shortcutGlow = NyanimeAccents.orangeHighlight,
    shortcutFade = Color(0xFFFFD6A4),
)

internal fun nyanimeGlassPalette(dark: Boolean, cinema: Boolean = false): NyanimeGlassColors = when {
    cinema -> if (dark) cinemaDarkGlass else cinemaLightGlass
    dark -> darkGlass
    else -> lightGlass
}

val nyanimeGlassColors: NyanimeGlassColors
    @Composable get() = nyanimeGlassPalette(LocalDarkTheme.current, LocalCinemaGlass.current)

data class NyanimeSatinColors(val top: Color, val middle: Color, val bottom: Color, val edge: Color)

object NyanimeSatinPalette {
    val dark = NyanimeSatinColors(Color(0xFFF7F4F1), Color(0xFFCCC4BE), Color(0xFFA6988D), Color(0xFFE8E1DB))
    val light = NyanimeSatinColors(Color.White, Color(0xFFC4BDB5), Color(0xFF95897D), Color(0xFF38342F))
    val active = NyanimeSatinColors(Color(0xFFFFF8ED), Color(0xFFFFE7C9), Color(0xFFFFD4A6), Color(0xFFFFF8EC))
}
