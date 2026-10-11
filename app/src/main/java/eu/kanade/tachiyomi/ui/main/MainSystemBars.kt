package eu.kanade.tachiyomi.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

internal val LocalMainSystemBars = staticCompositionLocalOf<MainSystemBars?> { null }

/** A destination describes its surface. MainNavigation alone updates the activity window. */
@Composable
internal fun SystemBarSurface(color: Color, overlay: Boolean = false) {
    val bars = LocalMainSystemBars.current ?: return
    DisposableEffect(bars, color, overlay) {
        val release = bars.attach(color, overlay)
        onDispose { release() }
    }
}

@Stable
internal class MainSystemBars {
    // A player page can cover a destination without removing it from the composition.
    // Retain the current destination even if it changes while the player is open.
    private val destination = Layer()
    private val foreground = Layer()

    fun attach(color: Color, overlay: Boolean = false): () -> Unit =
        (if (overlay) foreground else destination).attach(color)

    private class Layer {
        private class Surface(val color: Color)

        private var active by mutableStateOf<Surface?>(null)
        val color: Color? get() = active?.color

        fun attach(color: Color): () -> Unit {
            val surface = Surface(color)
            active = surface
            return {
                // An outgoing screen may finish its transition after the new surface has appeared.
                if (active === surface) active = null
            }
        }
    }

    fun colors(
        themeSurface: Color,
        banner: Color?,
        navigationScrim: Color?,
        introVisible: Boolean,
    ): Colors {
        if (introVisible) return Colors(themeSurface, themeSurface)
        foreground.color?.let { return Colors(it, it) }
        val surface = destination.color ?: themeSurface
        return Colors(status = banner ?: surface, navigation = navigationScrim ?: surface)
    }

    data class Colors(val status: Color, val navigation: Color)
}
