package eu.kanade.tachiyomi.ui.home

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

@Composable
internal fun searchContentPadding(horizontal: Dp, top: Dp = 0.dp): PaddingValues {
    val footer = LocalSearchFooterInset.current
    val fallback = LocalFloatingNavigationInset.current
    return remember(horizontal, top, footer, fallback) {
        object : PaddingValues {
            override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = horizontal
            override fun calculateTopPadding(): Dp = top
            override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = horizontal

            // The lazy layout reads the animated inset during measure.
            override fun calculateBottomPadding(): Dp = (footer?.invoke() ?: fallback) + 24.dp
        }
    }
}
