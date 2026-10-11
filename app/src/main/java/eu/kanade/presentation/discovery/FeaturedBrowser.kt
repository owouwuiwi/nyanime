package eu.kanade.presentation.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import eu.kanade.tachiyomi.R
import kotlinx.coroutines.launch

/** A bounded list of real titles. Changing orientation or refreshing the feed preserves the selected work. */
@Composable
internal fun FeaturedBrowser(
    keys: List<String>,
    initial: Int,
    motion: Boolean,
    onSelection: (Int) -> Unit,
    onClose: () -> Unit,
    content: @Composable (Int) -> Unit,
) {
    val pager = rememberPagerState(initialPage = initial) { keys.size }
    val scope = rememberCoroutineScope()
    val select by rememberUpdatedState(onSelection)
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { select(it) }
    }
    fun step(offset: Int) {
        val page = pager.currentPage + offset
        if (page !in keys.indices || pager.isScrollInProgress) return
        scope.launch {
            if (motion) pager.animateScrollToPage(page) else pager.scrollToPage(page)
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            VerticalPager(
                state = pager,
                key = { keys[it] },
                userScrollEnabled = keys.size > 1,
                modifier = Modifier.fillMaxSize(),
            ) { page -> content(page) }
            FeaturedStatusBar()
            Row(
                Modifier.fillMaxWidth().safeDrawingPadding().padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (keys.size > 1) {
                    val arrowColors = IconButtonDefaults.iconButtonColors(
                        contentColor = Color.White,
                        disabledContentColor = Color.White.copy(alpha = .38f),
                    )
                    Row(
                        Modifier.background(Color.Black.copy(alpha = .56f), CircleShape),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton({ step(-1) }, enabled = pager.currentPage > 0, colors = arrowColors) {
                            Icon(Icons.Outlined.KeyboardArrowUp, stringResource(R.string.home_previous_featured))
                        }
                        Text(
                            stringResource(R.string.home_featured_count, pager.currentPage + 1, keys.size),
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                        )
                        IconButton({ step(1) }, enabled = pager.currentPage < keys.lastIndex, colors = arrowColors) {
                            Icon(Icons.Outlined.KeyboardArrowDown, stringResource(R.string.home_next_featured))
                        }
                    }
                } else {
                    Box(Modifier.weight(1f))
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.background(Color.Black.copy(alpha = .56f), CircleShape),
                ) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.home_close_featured), tint = Color.White)
                }
            }
        }
    }
}

/** This dialog owns a separate window. Its full-bleed artwork can be lighter than the underlying Home. */
@Composable
private fun FeaturedStatusBar() {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window
    if (window != null) {
        SideEffect {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }
    }
    Box(
        Modifier.fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = .72f),
                    .62f to Color.Black.copy(alpha = .60f),
                    1f to Color.Transparent,
                ),
            )
            .statusBarsPadding().height(28.dp),
    )
}

internal val FeaturedIndicatorHeight = 22.dp

/** Window the markers so long feeds never push the active item outside the viewport. */
@Composable
internal fun FeaturedPosition(count: Int, selected: Int, modifier: Modifier = Modifier) {
    val visible = minOf(count, 7)
    val inactive = MaterialTheme.colorScheme.onSurface.copy(alpha = .40f)
    val start = (selected - visible / 2).coerceIn(0, count - visible)
    Row(
        modifier.height(FeaturedIndicatorHeight),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(visible) { offset ->
            val index = start + offset
            val active = index == selected
            val more = (offset == 0 && start > 0) || (offset == visible - 1 && index < count - 1)
            val diameter = if (more) 3.dp else 5.dp
            Box(
                Modifier.width(if (active) 16.dp else diameter).height(diameter)
                    .background(if (active) HomeCinemaRed else inactive, CircleShape),
            )
        }
    }
}
