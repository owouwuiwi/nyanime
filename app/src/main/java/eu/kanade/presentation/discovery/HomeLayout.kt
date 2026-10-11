package eu.kanade.presentation.discovery

import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.LocalCinemaGlass

/** Only two anchors keep long detail panels reachable with large system text. */
@Composable
internal fun rememberExpandedHomeSheetState() = rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
)

/** Real cards and their loading placeholders must share the same layout policy. */
internal object HomeLayout {
    fun stackHeroActions(width: Dp, fontScale: Float, sourceAction: Boolean): Boolean {
        val primaryWidth = 128.dp * fontScale.coerceAtLeast(1f)
        val secondaryWidth = if (sourceAction) 112.dp else 56.dp
        return width < primaryWidth + secondaryWidth
    }

    fun heroHeight(width: Dp, fontScale: Float = 1f): Dp {
        val base = if (width < 600.dp) (width * 0.94f).coerceIn(360.dp, 430.dp) else 400.dp
        return base + (72 * (fontScale - 1f).coerceIn(0f, 1f)).dp
    }

    fun posterWidth(fontScale: Float): Dp = (132 * fontScale.coerceIn(1f, 1.5f)).dp

    fun cinemaPosterWidth(viewport: Dp, fontScale: Float): Dp {
        // Leave part of a fourth cover visible to signal horizontal scrolling on a phone.
        val base = ((viewport - 46.dp) / 3.14f).coerceIn(100.dp, 140.dp)
        return (base * fontScale.coerceIn(1f, 1.55f)).coerceAtMost((viewport - 32.dp).coerceAtLeast(1.dp))
    }

    @Composable
    fun currentPosterWidth(): Dp {
        val scale = LocalDensity.current.fontScale
        return if (LocalCinemaGlass.current) {
            cinemaPosterWidth(LocalConfiguration.current.screenWidthDp.dp, scale)
        } else {
            posterWidth(scale)
        }
    }

    // One update uses the available line. With more, leave a glimpse of the next cover.
    fun updateWidth(viewport: Dp, count: Int, fontScale: Float): Dp {
        val available = (viewport - 32.dp).coerceAtLeast(1.dp)
        val maxWidth = 388.dp * fontScale.coerceIn(1f, 1.25f)
        if (count <= 1) return available.coerceAtMost(maxWidth)
        val peek = if (fontScale <= 1.2f && available >= 320.dp) 44.dp else 0.dp
        return (available - peek).coerceAtMost(maxWidth)
    }

    fun resumeWidth(fontScale: Float, viewport: Dp): Dp = (228 * fontScale.coerceIn(1f, 1.4f)).dp
        .coerceAtMost((viewport - 32.dp).coerceAtLeast(160.dp))
}
