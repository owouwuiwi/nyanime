package eu.kanade.presentation.discovery

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.tachiyomi.ui.home.HomeScreen
import kotlinx.coroutines.flow.first

internal class HomeWeekNavigation {
    data class Position(val page: String, val index: Int, val offset: Int)

    private var position by mutableStateOf<Position?>(null)

    fun capture(page: String, index: Int, offset: Int) {
        position = Position(page, index, offset)
    }

    fun returnTo(page: String, visible: Boolean): Position? = position?.takeIf { visible && it.page == page }

    fun restored(target: Position) {
        if (position == target) position = null
    }
}

internal val LocalHomeWeekNavigation = staticCompositionLocalOf<HomeWeekNavigation?> { null }

@Composable
internal fun rememberWeekPosition(page: String, list: LazyListState, active: Boolean): () -> Unit {
    val navigation = LocalHomeWeekNavigation.current
    val navigator = LocalNavigator.current
    val visible = active && navigator?.lastItem == HomeScreen && !LocalHomeWeek.current.isEmpty
    val target = navigation?.returnTo(page, visible)
    LaunchedEffect(navigation, list, target) {
        if (target != null) {
            snapshotFlow { list.layoutInfo.totalItemsCount }.first { it > 0 }
            withFrameNanos { }
            val finalIndex = list.layoutInfo.totalItemsCount.minus(1).coerceAtLeast(0)
            list.requestScrollToItem(target.index.coerceAtMost(finalIndex), target.offset)
            navigation.restored(target)
        }
    }
    return remember(navigation, page, list) {
        { navigation?.capture(page, list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset) }
    }
}
