// Modified for Nyanime.
package eu.kanade.tachiyomi.ui.more

import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import eu.kanade.presentation.navigation.ScreenModel
import eu.kanade.presentation.navigation.rememberScreenModel
import eu.kanade.presentation.navigation.screenModelScope
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.Navigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.navigation.LocalTabNavigator
import eu.kanade.presentation.navigation.TabOptions
import eu.kanade.core.preference.asState
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.discovery.LocalHomeContentActive
import eu.kanade.presentation.more.MoreActions
import eu.kanade.presentation.more.MoreScreen
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import eu.kanade.tachiyomi.ui.category.CategoriesTab
import eu.kanade.tachiyomi.ui.download.DownloadsTab
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.ui.setting.PlayerSettingsScreen
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import eu.kanade.tachiyomi.ui.stats.StatsTab
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

data object MoreTab : Tab {

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_more_enter)
            return TabOptions(
                index = 4u,
                title = stringResource(MR.strings.label_more),
                icon = rememberAnimatedVectorPainter(image, isSelected),
            )
        }

    override suspend fun onReselect(navigator: Navigator) {
        navigator.push(SettingsScreen())
    }

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val screenModel = rememberScreenModel { MoreScreenModel() }
        val navStyle = currentNavigationStyle()
        val incognito = screenModel.incognitoMode
        val homeForeground = navigator.lastItem == HomeScreen
        val visible = LocalHomeContentActive.current && homeForeground
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val activity by screenModel.activity.collectAsState()
        LaunchedEffect(screenModel, homeForeground, incognito, lifecycle) {
            if (incognito) screenModel.hideRecentActivity()
            if (homeForeground && !incognito) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    screenModel.refreshRecentActivity()
                }
            }
        }
        val actions = remember(navigator) {
            MoreActions(
                openEntry = { item ->
                    when (item) {
                        is MoreRecentActivity.Anime -> navigator.push(AnimeScreen(item.history.animeId))
                        is MoreRecentActivity.Manga -> navigator.push(MangaScreen(item.history.mangaId))
                    }
                },
                openTab = { navigator.push(it) },
                openDownloads = { navigator.push(DownloadsTab) },
                openCategories = { navigator.push(CategoriesTab) },
                openStats = { navigator.push(StatsTab) },
                openDataAndStorage = { navigator.push(SettingsScreen(SettingsScreen.Destination.DataAndStorage)) },
                openPlayerSettings = { navigator.push(PlayerSettingsScreen(mainSettings = false)) },
                openSettings = { navigator.push(SettingsScreen()) },
                openAbout = { navigator.push(SettingsScreen(SettingsScreen.Destination.About)) },
            )
        }
        MoreScreen(
            recentActivity = { if (incognito) null else activity },
            downloadQueue = {
                if (visible) screenModel.downloadQueueState.collectAsState().value else screenModel.downloadQueueState.value
            },
            downloadedOnly = screenModel.downloadedOnly,
            onDownloadedOnlyChange = { screenModel.downloadedOnly = it },
            incognitoMode = incognito,
            onIncognitoModeChange = { screenModel.incognitoMode = it },
            navStyle = navStyle,
            actions = actions,
        )
    }
}

private class MoreScreenModel(
    private val downloadManager: MangaDownloadManager = Injekt.get(),
    private val animeDownloadManager: AnimeDownloadManager = Injekt.get(),
    preferences: BasePreferences = Injekt.get(),
) : ScreenModel() {

    var downloadedOnly by preferences.downloadedOnly().asState(screenModelScope)
    var incognitoMode by preferences.incognitoMode().asState(screenModelScope)

    private val loadRecentActivity = MoreActivityReader()

    val activity = MutableStateFlow<MoreRecentActivity?>(null)

    suspend fun refreshRecentActivity() {
        activity.value = loadRecentActivity()
    }

    fun hideRecentActivity() {
        activity.value = null
    }

    val downloadQueueState = combine(
        queueSummary(
            downloadManager.queueState.map { it.size },
            downloadManager.isDownloaderRunning,
            downloadManager.queueScheduled,
            downloadManager.manuallyPaused,
        ),
        queueSummary(
            animeDownloadManager.queueState.map { it.size },
            animeDownloadManager.isDownloaderRunning,
            animeDownloadManager.queueScheduled,
            animeDownloadManager.manuallyPaused,
        ),
    ) { manga, anime ->
        DownloadQueueState(manga.pending + anime.pending, maxOf(manga.phase, anime.phase))
    }.stateIn(screenModelScope, SharingStarted.WhileSubscribed(5000), DownloadQueueState())
}

private fun queueSummary(
    count: Flow<Int>,
    running: Flow<Boolean>,
    scheduled: Flow<Boolean>,
    paused: Flow<Boolean>,
): Flow<DownloadQueueState> = combine(count, running, scheduled, paused) { pending, active, armed, suspended ->
    val phase = when {
        pending == 0 -> DownloadQueueState.Phase.Idle
        suspended -> DownloadQueueState.Phase.Paused
        active -> DownloadQueueState.Phase.Downloading
        armed -> DownloadQueueState.Phase.Waiting
        else -> DownloadQueueState.Phase.Queued
    }
    DownloadQueueState(pending, phase)
}

data class DownloadQueueState(val pending: Int = 0, val phase: Phase = Phase.Idle) {
    enum class Phase { Idle, Paused, Queued, Waiting, Downloading }
}
