package eu.kanade.presentation.util

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.NavStyle
import eu.kanade.presentation.motion.ModernMotion
import eu.kanade.presentation.motion.POSTER_TRANSITION_MILLIS
import eu.kanade.presentation.motion.PosterNavigationEntry
import eu.kanade.presentation.motion.PosterNavigationState
import eu.kanade.presentation.navigation.Navigator
import eu.kanade.presentation.navigation.Screen as DestinationScreen
import eu.kanade.presentation.navigation.ScreenModel
import eu.kanade.presentation.navigation.ScreenRoute
import eu.kanade.presentation.navigation.TabOptions
import eu.kanade.presentation.navigation.screenModelScope
import eu.kanade.presentation.navigation.uniqueScreenKey
import eu.kanade.presentation.theme.LocalNyanimeStyle
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.plus
import mihon.core.navigation.NavigatorDisplay
import soup.compose.material.motion.animation.materialSharedAxisX
import soup.compose.material.motion.animation.rememberSlideDistance
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

val LocalBackPress: ProvidableCompositionLocal<(() -> Unit)?> = staticCompositionLocalOf { null }

interface Tab : DestinationScreen {
    val options: TabOptions
        @Composable get

    suspend fun onReselect(navigator: Navigator) {}

    @Composable
    fun currentNavigationStyle(): NavStyle = Injekt.get<UiPreferences>().navStyle().collectAsState().value
}

abstract class Screen : DestinationScreen {
    override val key: String = uniqueScreenKey
}

val ScreenModel.ioCoroutineScope: CoroutineScope
    get() = screenModelScope + Dispatchers.IO

interface AssistContentScreen {
    fun onProvideAssistUrl(): String?
}

@Composable
fun DefaultNavigatorScreenTransition(navigator: Navigator, modifier: Modifier = Modifier) {
    val slide = rememberSlideDistance()
    ScreenTransition(
        navigator = navigator,
        transition = { materialSharedAxisX(forward = true, slideDistance = slide) },
        popTransition = { materialSharedAxisX(forward = false, slideDistance = slide) },
        modifier = modifier,
    )
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ScreenTransition(
    navigator: Navigator,
    transition: AnimatedContentTransitionScope<Scene<NavKey>>.() -> ContentTransform,
    modifier: Modifier = Modifier,
    popTransition: AnimatedContentTransitionScope<Scene<NavKey>>.() -> ContentTransform = transition,
) {
    val modern = LocalNyanimeStyle.current
    val reduceMotion = Injekt.get<PlayerPreferences>().reduceMotion().collectAsState().value
    val postersEnabled = modern && !reduceMotion
    val currentPostersEnabled = rememberUpdatedState(postersEnabled)
    val state = remember { PosterNavigationState<Painter>() }
    val decorators = listOf(
        rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
        rememberViewModelStoreNavEntryDecorator<NavKey>(),
    )
    val active = {
        navigator.previousScreen?.let { previous -> state.between(navigator.lastItem.key, previous.key) }
    }
    fun AnimatedContentTransitionScope<Scene<NavKey>>.navigationSpec(fallback: () -> ContentTransform) =
        when {
            postersEnabled && active() != null -> ModernMotion.transform(true, POSTER_TRANSITION_MILLIS).using(null)
            modern -> ModernMotion.transform(!reduceMotion).using(null)
            else -> fallback()
        }
    SharedTransitionLayout(modifier) {
        val shared = this
        NavigatorDisplay(
            navigator = navigator.core,
            entryDecorators = decorators,
            transitionSpec = { navigationSpec { transition() } },
            popTransitionSpec = { navigationSpec { popTransition() } },
            predictivePopTransitionSpec = { navigationSpec { popTransition() } },
            onBack = { navigator.pop() },
            entryProvider = { key ->
                val route = key as ScreenRoute
                NavEntry<NavKey>(route, contentKey = route.instance) {
                    PosterNavigationEntry(navigator, route.screen, state, shared, currentPostersEnabled.value) {
                        route.screen.Content()
                    }
                }
            },
        )
    }
}
