package eu.kanade.presentation.discovery

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.theme.LocalDarkTheme

/** One owner per category. A departing carousel cannot clear the incoming artwork. */
internal class FeaturedBackdrop {
    var current by mutableStateOf<State<Painter?>?>(null)
        private set

    fun visible(artwork: State<Painter?>, visible: Boolean) {
        if (visible) {
            current = artwork
        } else if (current === artwork) {
            current = null
        }
    }
}

internal val LocalFeaturedBackdrop = compositionLocalOf<FeaturedBackdrop?> { null }

@Composable
internal fun Modifier.featuredBackdrop(artwork: State<Painter?>): Modifier {
    val host = LocalFeaturedBackdrop.current ?: return this
    DisposableEffect(host, artwork) {
        onDispose { host.visible(artwork, false) }
    }
    val update = remember(host, artwork) {
        { visible: Boolean -> host.visible(artwork, visible) }
    }
    return onVisibilityChanged(minFractionVisible = .2f, callback = update)
}

/**
 * Always below the entire scrolling page, including any earlier resume and updates rows.
 * Blur a tiny layer before scaling it up. No second request or bitmap readback.
 */
@Composable
internal fun HeroBackdrop(
    host: FeaturedBackdrop,
    motion: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!LocalCinemaGlass.current ||
        !LocalHomeContentActive.current ||
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        !LocalView.current.isHardwareAccelerated
    ) {
        return
    }
    val painter = host.current?.value
    val background = MaterialTheme.colorScheme.background
    val dark = LocalDarkTheme.current
    val shade = remember(background, dark) {
        Brush.verticalGradient(
            0f to background,
            .17f to background.copy(alpha = if (dark) .45f else .74f),
            .4f to background.copy(alpha = if (dark) .63f else .80f),
            .82f to background,
        )
    }
    BoxWithConstraints(modifier.clipToBounds()) {
        val sample = 24.dp
        val horizontal = maxWidth / sample
        val vertical = maxHeight / sample
        val preview = Modifier.size(sample)
            .graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = horizontal
                scaleY = vertical
            }
            .graphicsLayer {
                renderEffect = BlurEffect(12.dp.toPx(), 12.dp.toPx(), TileMode.Clamp)
            }
        if (motion) {
            Crossfade(
                targetState = painter,
                modifier = Modifier.fillMaxSize(),
                animationSpec = tween(320),
                label = "featuredTone",
            ) { cover ->
                if (cover != null) {
                    Box(Modifier.fillMaxSize()) { Image(cover, null, preview, contentScale = ContentScale.Crop) }
                }
            }
        } else if (painter != null) {
            Image(painter, null, preview, contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(shade))
    }
}
