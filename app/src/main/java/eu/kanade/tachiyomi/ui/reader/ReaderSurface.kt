package eu.kanade.tachiyomi.ui.reader

import android.os.Build
import android.view.Window
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.insets.ColorProtection
import eu.kanade.tachiyomi.databinding.ReaderActivityBinding
import eu.kanade.tachiyomi.ui.base.activity.prefersDarkSystemIcons

/** A page can reach the edge of the display even when it contrasts with the reader background. */
internal enum class ReaderSurface(val background: Color) {
    WHITE(Color.White),
    BLACK(Color.Black),
    GRAY(Color(0xFF202125)),
    ;

    val protection = background.copy(alpha = 0.85f)
    val darkIcons = background.prefersDarkSystemIcons()

    companion object {
        fun forTheme(theme: Int, night: Boolean) = when (theme) {
            0 -> WHITE
            2 -> GRAY
            3 -> if (night) GRAY else WHITE
            else -> BLACK
        }
    }
}

@Suppress("DEPRECATION")
internal fun ReaderActivityBinding.applyReaderSurface(
    surface: ReaderSurface,
    window: Window,
    controller: WindowInsetsControllerCompat,
) {
    readerContainer.setBackgroundColor(surface.background.toArgb())
    val color = surface.protection.toArgb()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        // AndroidX follows visible system insets, including a side navigation bar in landscape.
        // The protections disappear in immersive mode, leaving the full page untouched.
        root.setProtections(
            listOf(
                ColorProtection(WindowInsetsCompat.Side.TOP, color),
                ColorProtection(WindowInsetsCompat.Side.BOTTOM, color),
                ColorProtection(WindowInsetsCompat.Side.LEFT, color),
                ColorProtection(WindowInsetsCompat.Side.RIGHT, color),
            ),
        )
        window.isNavigationBarContrastEnforced = false
    } else {
        window.statusBarColor = color
        window.navigationBarColor = color
    }
    controller.isAppearanceLightStatusBars = surface.darkIcons
    controller.isAppearanceLightNavigationBars = surface.darkIcons
}
