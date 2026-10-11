package eu.kanade.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.painter.Painter
import eu.kanade.presentation.util.Tab

data class TabOptions(val index: UShort, val title: String, val icon: Painter? = null)

val LocalTabNavigator = staticCompositionLocalOf<TabNavigator> { error("Tab navigation is unavailable") }

@Stable
class TabNavigator internal constructor(
    selection: MutableState<Tab>,
    private val stateHolder: SaveableStateHolder,
) {
    var current by selection

    @Composable
    fun saveableState(key: String, screen: Tab, content: @Composable () -> Unit) {
        stateHolder.SaveableStateProvider("$key:${screen.key}", content)
    }
}

@Composable
fun TabNavigator(tab: Tab, key: String, tabs: List<Tab>, content: @Composable (TabNavigator) -> Unit) {
    val stateHolder = rememberSaveableStateHolder()
    val saver = Saver<Tab, String>(
        save = { it.key },
        restore = { savedKey -> tabs.firstOrNull { it.key == savedKey } ?: tab },
    )
    val selection = rememberSaveable(key, stateSaver = saver) { mutableStateOf(tab) }
    val navigator = remember(selection, stateHolder) { TabNavigator(selection, stateHolder) }
    CompositionLocalProvider(LocalTabNavigator provides navigator) {
        content(navigator)
    }
}
