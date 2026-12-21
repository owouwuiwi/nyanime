// Modified by the Nyanime contributors for the Nyanime home and navigation.
package eu.kanade.tachiyomi.ui.home

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import androidx.core.view.WindowCompat
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.discovery.DiscoveryHeaderHost
import eu.kanade.presentation.discovery.HomeCinemaTheme
import eu.kanade.presentation.discovery.HomeContinuityState
import eu.kanade.presentation.discovery.LocalDiscoveryHeaderHost
import eu.kanade.presentation.discovery.LocalHomeContentActive
import eu.kanade.presentation.discovery.LocalHomeContinuity
import eu.kanade.presentation.discovery.LocalHomeFixedHeader
import eu.kanade.presentation.discovery.LocalHomeLogoInset
import eu.kanade.presentation.discovery.LocalRetainedHomeContent
import eu.kanade.presentation.discovery.SourceHomeWordmark
import eu.kanade.presentation.discovery.cinemaBackground
import eu.kanade.presentation.motion.ModernMotion
import eu.kanade.presentation.motion.blockInactiveContent
import eu.kanade.presentation.motion.modernMotionEnabled
import eu.kanade.presentation.motion.posterForeground
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.LocalTabNavigator
import eu.kanade.presentation.navigation.TabNavigator
import eu.kanade.presentation.navigation.TabOptions
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.navigation.rememberScreenModel
import eu.kanade.presentation.privacy.baseActivity
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.theme.LocalLiquidGlass
import eu.kanade.presentation.theme.LocalNyanimeStyle
import eu.kanade.presentation.theme.MangaSectionTheme
import eu.kanade.presentation.util.Screen
import eu.kanade.presentation.util.isTabletUi
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.extensionstore.ExtensionStoreRepository
import eu.kanade.tachiyomi.data.extensionstore.StoreCatalogue
import eu.kanade.tachiyomi.ui.browse.BrowseTab
import eu.kanade.tachiyomi.ui.cast.CastMiniController
import eu.kanade.tachiyomi.ui.discovery.DiscoveryTab
import eu.kanade.tachiyomi.ui.download.DownloadsTab
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import eu.kanade.tachiyomi.ui.history.HistoriesTab
import eu.kanade.tachiyomi.ui.library.LibrariesTab
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryTab
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryTab
import eu.kanade.tachiyomi.ui.more.MoreTab
import eu.kanade.tachiyomi.ui.more.ReadyAppUpdateSurface
import eu.kanade.tachiyomi.ui.releases.ReleasesTab
import eu.kanade.tachiyomi.ui.search.LocalUnifiedSearch
import eu.kanade.tachiyomi.ui.search.UnifiedSearchBar
import eu.kanade.tachiyomi.ui.search.UnifiedSearchGenreBar
import eu.kanade.tachiyomi.ui.search.UnifiedSearchPanel
import eu.kanade.tachiyomi.ui.search.UnifiedSearchScreenModel
import eu.kanade.tachiyomi.ui.search.UnifiedSearchTab
import eu.kanade.tachiyomi.ui.search.UnifiedSearchUpgradeDialog
import eu.kanade.tachiyomi.ui.search.UnifiedSearchUpgradeNotice
import eu.kanade.tachiyomi.ui.updates.UpdatesTab
import eu.kanade.tachiyomi.util.system.DeviceUtil
import it.lorelore.nyanime.navigation.FlatNavigationItems
import it.lorelore.nyanime.navigation.FlatNavigationSurface
import it.lorelore.nyanime.navigation.FloatingNavigationItem
import it.lorelore.nyanime.navigation.FloatingNavigationItems
import it.lorelore.nyanime.navigation.FloatingNavigationLayout
import it.lorelore.nyanime.navigation.FloatingNavigationSurface
import it.lorelore.nyanime.notifications.LocalNotificationAccess
import it.lorelore.nyanime.notifications.NotificationAccessEdgeGlow
import it.lorelore.nyanime.notifications.NotificationAccessWarningButton
import it.lorelore.nyanime.notifications.rememberNotificationAccess
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import soup.compose.material.motion.animation.materialFadeThroughIn
import soup.compose.material.motion.animation.materialFadeThroughOut
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.NavigationBar
import tachiyomi.presentation.core.components.material.NavigationRail
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy

val LocalFloatingNavigationInset = compositionLocalOf { 0.dp }
internal val LocalSearchFooterInset = compositionLocalOf<(() -> Dp)?> { null }

internal val LocalSelectHomeTab =
    compositionLocalOf<(eu.kanade.presentation.util.Tab) -> Unit> { {} }
private val LocalCloseUnifiedSearch = compositionLocalOf<() -> Unit> { {} }

object HomeScreen : Screen() {

    private val librarySearchEvent = Channel<String>()
    private val openTabEvent = Channel<Tab>()
    private val showBottomNavEvent = Channel<Boolean>()

    private const val TAB_FADE_DURATION = 200
    private const val TAB_NAVIGATOR_KEY = "HomeTabs"

    private val uiPreferences: UiPreferences by injectLazy()

    @Composable
    override fun Content() {
        remember { uiPreferences.installModernNavigationOnce() }
        val startScreen = uiPreferences.startScreen().get()
        val defaultTab = startScreen.tab
        remember(startScreen) {
            if (startScreen == eu.kanade.domain.ui.model.StartScreen.MANGA) LibrariesTab.showManga()
            if (startScreen == eu.kanade.domain.ui.model.StartScreen.ANIME) LibrariesTab.showAnime()
        }
        val navStyle = eu.kanade.domain.ui.model.NavStyle.DISCOVERY
        val navigator = LocalNavigator.currentOrThrow
        // Home can remain composed behind another destination during a transition.
        val activeHome = navigator.lastItem == HomeScreen
        val unifiedSearch = rememberScreenModel { UnifiedSearchScreenModel() }
        val news = rememberScreenModel { eu.kanade.tachiyomi.ui.news.NewsScreenModel() }
        var newsSearch by rememberSaveable { mutableStateOf(false) }
        val upgradeNotice = remember { UnifiedSearchUpgradeNotice(Injekt.get()) }
        val upgradeNoticeState by upgradeNotice.state.collectAsState()
        val headerHost = remember { DiscoveryHeaderHost() }
        TabNavigator(
            tab = defaultTab,
            key = TAB_NAVIGATOR_KEY,
            tabs = navStyle.visibleTabs + navStyle.overflowTabs,
        ) { tabNavigator ->
            var originTag by rememberSaveable { mutableStateOf(navigationTag(defaultTab)) }
            var discoveryComposed by remember { mutableStateOf(false) }
            val closeUnifiedSearch: () -> Unit = {
                if (newsSearch) news.closeSearch() else unifiedSearch.close()
                tabNavigator.current =
                    (navStyle.visibleTabs + navStyle.overflowTabs).firstOrNull {
                        navigationTag(it) == originTag
                    } ?: defaultTab
            }
            val selectTab: (eu.kanade.presentation.util.Tab) -> Unit = { tab ->
                if (tab == UnifiedSearchTab) {
                    if (tabNavigator.current != UnifiedSearchTab) {
                        originTag = navigationTag(tabNavigator.current)
                        newsSearch =
                            tabNavigator.current == DiscoveryTab && DiscoveryTab.newsSelected.value
                        if (newsSearch) news.openSearch() else unifiedSearch.open()
                    }
                } else if (tabNavigator.current == UnifiedSearchTab) {
                    if (newsSearch) news.closeSearch() else unifiedSearch.close()
                }
                tabNavigator.current = tab
            }
            val searching = tabNavigator.current == UnifiedSearchTab
            val discoverySelected = tabNavigator.current == DiscoveryTab
            val moreSelected = tabNavigator.current == MoreTab
            val notificationAccess by
                rememberNotificationAccess(
                    activeHome && (tabNavigator.current == DiscoveryTab || searching),
                )
            LaunchedEffect(searching) {
                if (searching && newsSearch && !news.state.value.searching) news.openSearch()
                if (searching && !newsSearch && !unifiedSearch.state.value.open) {
                    unifiedSearch.open()
                }
                if (!searching && unifiedSearch.state.value.open) unifiedSearch.close()
            }
            val imeInsets = WindowInsets.ime
            val imeDensity = LocalDensity.current
            val imeVisible by remember(imeInsets, imeDensity) {
                derivedStateOf { imeInsets.getBottom(imeDensity) > 0 }
            }
            BackHandler(enabled = activeHome && searching && !imeVisible, onBack = closeUnifiedSearch)
            if (
                upgradeNoticeState == UnifiedSearchUpgradeNotice.PENDING &&
                !eu.kanade.tachiyomi.ui.main.LocalIntroVisible.current &&
                navigator.lastItem == HomeScreen
            ) {
                UnifiedSearchUpgradeDialog(
                    onDismiss = upgradeNotice::acknowledge,
                    onSearch = {
                        upgradeNotice.acknowledge()
                        selectTab(UnifiedSearchTab)
                    },
                )
            }
            MangaSectionTheme(legacy = false) {
                val modern = LocalNyanimeStyle.current
                val classicHomePreference = remember { uiPreferences.classicHomeLayout() }
                val classicHome by classicHomePreference.collectAsState()
                val cinema = modern && !classicHome
                val cinemaVisible = cinema && discoverySelected
                val appGlass = LocalLiquidGlass.current
                val useGlass = appGlass || cinemaVisible
                val context = LocalContext.current
                val activity = context.baseActivity()
                val view = LocalView.current
                val canRetainTabs = remember(context) { !DeviceUtil.isLowRamDevice(context) }
                val config = activity?.privacyDisplayController?.configuration
                val privacy = config?.collectAsState()?.value
                val sampleBackdrop = canRetainTabs &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    view.isHardwareAccelerated &&
                    privacy?.let { it.enabled || true in it.temporaryOverrides.values } != true
                val glassContinuity = if ((appGlass || cinema) &&
                    sampleBackdrop
                ) {
                    remember { HomeContinuityState() }
                } else {
                    null
                }
                val managesBarContrast = cinemaVisible &&
                    activeHome &&
                    !eu.kanade.tachiyomi.ui.main.LocalIntroVisible.current
                val window = activity?.window
                DisposableEffect(window, managesBarContrast) {
                    if (window == null || !managesBarContrast) return@DisposableEffect onDispose {}
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    val lightStatus = controller.isAppearanceLightStatusBars
                    val lightNavigation = controller.isAppearanceLightNavigationBars
                    controller.isAppearanceLightStatusBars = false
                    controller.isAppearanceLightNavigationBars = false
                    onDispose {
                        controller.isAppearanceLightStatusBars = lightStatus
                        controller.isAppearanceLightNavigationBars = lightNavigation
                    }
                }
                val motion = modernMotionEnabled()
                // Provide usable navigator to content screen
                CompositionLocalProvider(
                    LocalNavigator provides navigator,
                    LocalUnifiedSearch provides unifiedSearch,
                    eu.kanade.tachiyomi.ui.news.LocalNewsModel provides news,
                    eu.kanade.tachiyomi.ui.news.LocalNewsSearch provides newsSearch,
                    LocalDiscoveryHeaderHost provides if (modern) headerHost else null,
                    LocalSelectHomeTab provides selectTab,
                    LocalCloseUnifiedSearch provides closeUnifiedSearch,
                    LocalNotificationAccess provides notificationAccess,
                ) {
                    val bottomNavVisible by
                        produceState(initialValue = true) {
                            showBottomNavEvent.receiveAsFlow().collectLatest { value = it }
                        }
                    val showNavigation =
                        (searching || !isTabletUi()) &&
                            bottomNavVisible &&
                            (
                                tabNavigator.current !in navStyle.overflowTabs ||
                                    tabNavigator.current == BrowseTab
                                )
                    val retainTabContent = modern && showNavigation && canRetainTabs && (activeHome || moreSelected)
                    val contentBackdrop = if (useGlass &&
                        retainTabContent &&
                        sampleBackdrop &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ) {
                        val background = if (cinemaVisible) cinemaBackground else MaterialTheme.colorScheme.background
                        rememberLayerBackdrop {
                            drawRect(background)
                            drawContent()
                        }
                    } else {
                        null
                    }
                    val density = LocalDensity.current
                    val windowWidth = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
                    Box(Modifier.fillMaxSize()) {
                        val compactNavigation = windowWidth - 24.dp < 350.dp || density.fontScale > 1.3f
                        val systemNavigationInset = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
                        val measuredSearchFooter = remember(searching) { mutableStateOf(0.dp) }
                        var auxiliaryFooterHeight by remember { mutableStateOf(0.dp) }
                        var measuredHeader by remember { mutableStateOf(0.dp) }
                        val headerInset =
                            measuredHeader.takeIf { it > 0.dp }
                                ?: with(density) {
                                    WindowInsets.statusBars.getTop(this).toDp() + 54.dp
                                }
                        val showHeader =
                            modern && (tabNavigator.current == DiscoveryTab || searching)
                        var moreComposed by remember { mutableStateOf(false) }
                        var searchComposed by remember { mutableStateOf(false) }
                        // Keep the visited Home viewport; most tabs lead back to it.
                        val retainDiscovery = retainTabContent &&
                            !(searching && newsSearch) &&
                            (discoverySelected || discoveryComposed)
                        val retainMore = retainTabContent && (moreSelected || moreComposed && discoverySelected)
                        val retainSearch = retainTabContent &&
                            !newsSearch &&
                            (searching || searchComposed && discoverySelected)
                        SideEffect {
                            discoveryComposed = retainDiscovery
                            moreComposed = retainMore
                            searchComposed = retainSearch
                        }
                        val floatingInset =
                            if (modern && showNavigation) {
                                FloatingNavigationLayout.itemMinHeight(compactNavigation) +
                                    FloatingNavigationLayout.verticalInset +
                                    systemNavigationInset +
                                    auxiliaryFooterHeight
                            } else {
                                0.dp
                            }
                        val searchFooterInset = remember(measuredSearchFooter, floatingInset) {
                            { measuredSearchFooter.value.takeIf { it > 0.dp } ?: floatingInset }
                        }
                        val phoneDock = modern && showNavigation && !isTabletUi()
                        val dock: @Composable (Modifier) -> Unit = { dockModifier ->
                            HomeCinemaTheme(cinemaVisible) {
                                CompositionLocalProvider(LocalLiquidGlass provides useGlass) {
                                    HomeBottomControls(
                                        showNavigation,
                                        true,
                                        motion,
                                        tabNavigator.current,
                                        navStyle.visibleTabs,
                                        ownsMiniControllers = activeHome,
                                        imeVisible = imeVisible,
                                        backdrop = contentBackdrop,
                                        onAuxiliaryHeightChanged = { height ->
                                            auxiliaryFooterHeight = with(density) { height.toDp() }
                                        },
                                        modifier = dockModifier,
                                    )
                                }
                            }
                        }
                        val body: @Composable (PaddingValues, () -> Dp) -> Unit = { contentPadding, footerInset ->
                            Box(
                                modifier =
                                Modifier.fillMaxSize()
                                    .padding(contentPadding)
                                    .consumeWindowInsets(contentPadding),
                            ) {
                                val showTab: @Composable (
                                    eu.kanade.presentation.util.Tab,
                                    Boolean,
                                    Modifier,
                                ) -> Unit = { tab, active, modifier ->
                                    tabNavigator.saveableState(key = "currentTab", tab) {
                                        val pinned = modern && tab == UnifiedSearchTab
                                        CompositionLocalProvider(
                                            LocalHomeContentActive provides active,
                                            LocalRetainedHomeContent provides retainTabContent,
                                            LocalFloatingNavigationInset provides floatingInset,
                                            LocalSearchFooterInset provides if (pinned) footerInset else null,
                                            LocalHomeFixedHeader provides modern,
                                            LocalHomeContinuity provides glassContinuity,
                                            LocalLiquidGlass provides (appGlass || cinema && tab == DiscoveryTab),
                                            LocalHomeLogoInset provides
                                                if (modern && tab == DiscoveryTab) {
                                                    headerInset
                                                } else {
                                                    0.dp
                                                },
                                        ) {
                                            Box(
                                                modifier.fillMaxSize()
                                                    .blockInactiveContent(active)
                                                    .padding(
                                                        top = if (pinned) headerInset else 0.dp,
                                                    )
                                                    .testTag("content_${navigationTag(tab)}"),
                                            ) {
                                                tab.Content()
                                            }
                                        }
                                    }
                                }
                                val contentModifier = if (contentBackdrop != null) {
                                    Modifier.layerBackdrop(contentBackdrop).graphicsLayer()
                                } else {
                                    Modifier
                                }
                                Box(Modifier.fillMaxSize().then(contentModifier)) {
                                    val unplaced = Modifier.layout { _, constraints ->
                                        layout(constraints.maxWidth, constraints.maxHeight) {}
                                    }
                                    // Retained tabs stay composed with no drawing or hit-testing until visible again.
                                    if (retainDiscovery) {
                                        showTab(
                                            DiscoveryTab,
                                            discoverySelected,
                                            if (discoverySelected) Modifier else unplaced,
                                        )
                                    }
                                    if (retainMore) {
                                        showTab(MoreTab, moreSelected, if (moreSelected) Modifier else unplaced)
                                    }
                                    if (retainSearch) {
                                        showTab(UnifiedSearchTab, searching, if (searching) Modifier else unplaced)
                                    }
                                    when {
                                        retainDiscovery &&
                                            discoverySelected ||
                                            retainMore &&
                                            moreSelected ||
                                            retainSearch &&
                                            searching -> Unit
                                        retainTabContent -> showTab(tabNavigator.current, true, Modifier)
                                        else -> AnimatedContent(
                                            targetState = tabNavigator.current,
                                            transitionSpec = {
                                                if (modern) {
                                                    ModernMotion.transform(motion).using(null)
                                                } else {
                                                    materialFadeThroughIn(
                                                        initialScale = 1f,
                                                        durationMillis = TAB_FADE_DURATION,
                                                    ) togetherWith
                                                        materialFadeThroughOut(durationMillis = TAB_FADE_DURATION)
                                                }
                                            },
                                            label = "tabContent",
                                        ) { tab ->
                                            showTab(tab, tab == tabNavigator.current, Modifier)
                                        }
                                    }
                                }
                                AnimatedVisibility(
                                    visible = showHeader,
                                    enter =
                                    ModernMotion.enter(
                                        if (motion) ModernMotion.PAGE_MILLIS else 0,
                                    ),
                                    exit =
                                    fadeOut(tween(if (motion) ModernMotion.EXIT_MILLIS else 0)),
                                    modifier = Modifier.align(Alignment.TopCenter),
                                ) {
                                    HomeCinemaTheme(cinemaVisible) {
                                        PersistentDiscoveryHeader(
                                            headerHost,
                                            unifiedSearch,
                                            searching,
                                            motion,
                                            Modifier.onSizeChanged {
                                                measuredHeader = with(density) { it.height.toDp() }
                                            },
                                            translucent = cinemaVisible && glassContinuity != null,
                                        )
                                    }
                                }
                            }
                        }
                        val semantics = Modifier.semantics { testTagsAsResourceId = true }
                        if (phoneDock) {
                            HomePhoneDockLayout(
                                modifier = semantics,
                                fallbackInset = floatingInset,
                                dock = { dock(Modifier) },
                            ) { inset ->
                                body(PaddingValues(0.dp), inset)
                            }
                        } else {
                            Scaffold(
                                modifier = semantics,
                                startBar = {
                                    if (isTabletUi()) {
                                        NavigationRail(modifier = Modifier.posterForeground(zIndex = 3f)) {
                                            navStyle.visibleTabs.fastForEach { NavigationRailItem(it) }
                                        }
                                    }
                                },
                                bottomBar = {
                                    if (!modern || !showNavigation) {
                                        HomeBottomControls(
                                            showNavigation,
                                            false,
                                            motion,
                                            tabNavigator.current,
                                            navStyle.visibleTabs,
                                            ownsMiniControllers = activeHome,
                                            imeVisible = imeVisible,
                                        )
                                    }
                                },
                                contentWindowInsets = WindowInsets(0),
                            ) { padding -> body(padding, searchFooterInset) }
                            if (modern && showNavigation) {
                                dock(
                                    Modifier.align(Alignment.BottomCenter).onSizeChanged {
                                        if (searching) measuredSearchFooter.value = with(density) { it.height.toDp() }
                                    },
                                )
                            }
                        }
                        NotificationAccessEdgeGlow(
                            visible =
                            activeHome &&
                                tabNavigator.current == DiscoveryTab &&
                                !cinemaVisible &&
                                notificationAccess.blocked,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                }
            }

            val goToStartScreen = {
                tabNavigator.current = defaultTab
            }
            BackHandler(
                enabled = activeHome &&
                    tabNavigator.current != defaultTab &&
                    tabNavigator.current != UnifiedSearchTab,
                onBack = goToStartScreen,
            )

            LaunchedEffect(Unit) {
                launch {
                    librarySearchEvent.receiveAsFlow().collectLatest {
                        discoveryComposed = false
                        tabNavigator.current = LibrariesTab
                        if (startScreen == eu.kanade.domain.ui.model.StartScreen.MANGA) {
                            LibrariesTab.showManga()
                            MangaLibraryTab.search(it)
                        } else {
                            LibrariesTab.showAnime()
                            AnimeLibraryTab.search(it)
                        }
                    }
                }
                launch {
                    openTabEvent.receiveAsFlow().collectLatest {
                        // A launcher shortcut can switch tabs while a Home dialog is still open.
                        discoveryComposed = false
                        tabNavigator.current =
                            when (it) {
                                is Tab.Home -> eu.kanade.tachiyomi.ui.discovery.DiscoveryTab
                                is Tab.AnimeLib -> LibrariesTab.also { LibrariesTab.showAnime() }
                                is Tab.Library -> LibrariesTab.also { LibrariesTab.showManga() }
                                is Tab.Releases -> ReleasesTab
                                is Tab.Updates -> UpdatesTab
                                is Tab.History -> HistoriesTab
                                is Tab.Browse -> {
                                    if (it.toExtensions) {
                                        if (!it.anime) {
                                            BrowseTab.showExtension()
                                        } else {
                                            BrowseTab.showAnimeExtension()
                                        }
                                    }
                                    BrowseTab
                                }
                                is Tab.More -> MoreTab
                            }

                        if (it is Tab.AnimeLib && it.animeIdToOpen != null) {
                            navigator.push(AnimeScreen(it.animeIdToOpen))
                        }
                        if (it is Tab.Library && it.mangaIdToOpen != null) {
                            navigator.push(MangaScreen(it.mangaIdToOpen))
                        }
                        if (it is Tab.More && it.toDownloads) {
                            navigator.push(DownloadsTab)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun HomePhoneDockLayout(
        modifier: Modifier,
        fallbackInset: Dp,
        dock: @Composable () -> Unit,
        body: @Composable (() -> Dp) -> Unit,
    ) {
        val density = LocalDensity.current
        val dockHeight = remember { mutableIntStateOf(0) }
        val readInset = remember(density, fallbackInset) {
            { with(density) { dockHeight.intValue.toDp() }.takeIf { it > 0.dp } ?: fallbackInset }
        }
        Surface(modifier = modifier, color = MaterialTheme.colorScheme.background) {
            Layout(content = {
                body(readInset)
                dock()
            }) { (page, footer), constraints ->
                val width = constraints.maxWidth
                val height = constraints.maxHeight
                // The page reads the dock height, including the IME inset, during this measure pass.
                val measuredFooter = footer.measure(Constraints(maxWidth = width, maxHeight = height))
                dockHeight.intValue = measuredFooter.height
                val measuredPage = page.measure(Constraints.fixed(width, height))
                layout(width, height) {
                    measuredPage.placeRelative(0, 0)
                    measuredFooter.placeRelative(0, height - measuredFooter.height)
                }
            }
        }
    }

    @Composable
    private fun PersistentDiscoveryHeader(
        host: DiscoveryHeaderHost,
        unifiedSearch: UnifiedSearchScreenModel,
        searching: Boolean,
        motion: Boolean,
        modifier: Modifier = Modifier,
        translucent: Boolean = false,
    ) {
        val state by host.state.collectAsState()
        val cinema = LocalCinemaGlass.current
        Row(
            modifier
                .fillMaxWidth()
                .posterForeground(zIndex = 3f)
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        0f to MaterialTheme.colorScheme.background.copy(alpha = if (translucent) .48f else 1f),
                        0.4f to MaterialTheme.colorScheme.background.copy(alpha = if (translucent) .26f else .80f),
                        1f to MaterialTheme.colorScheme.background.copy(alpha = 0f),
                    ),
                )
                .statusBarsPadding()
                .heightIn(min = 54.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            eu.kanade.tachiyomi.ui.addon.AddonModeGesture(Modifier.weight(1f)) {
                SourceHomeWordmark(state.logo, refreshKey = state.refreshKey)
            }
            AnimatedContent(
                targetState = searching,
                transitionSpec = { ModernMotion.transform(motion).using(null) },
                label = "discoveryHeaderActions",
            ) { search ->
                if (search) {
                    val newsMode = eu.kanade.tachiyomi.ui.news.LocalNewsSearch.current
                    val navigator = LocalNavigator.currentOrThrow
                    IconButton(
                        onClick = {
                            if (newsMode) {
                                navigator.push(eu.kanade.tachiyomi.ui.news.NewsSourcesScreen())
                            } else {
                                unifiedSearch.showPanel(UnifiedSearchPanel.SETTINGS)
                            }
                        },
                    ) {
                        Icon(
                            Icons.Outlined.Tune,
                            stringResource(
                                if (newsMode) {
                                    R.string.news_manage
                                } else {
                                    R.string.unified_search_settings
                                },
                            ),
                        )
                    }
                } else {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        if (state.hasUpdates) {
                            IconButton(onClick = { host.onUpdates?.invoke() }) {
                                Icon(
                                    if (cinema) Icons.Outlined.NotificationsActive else Icons.Outlined.Adjust,
                                    stringResource(R.string.home_updates),
                                )
                            }
                        } else if (cinema) {
                            val navigator = LocalNavigator.currentOrThrow
                            IconButton(onClick = { navigator.push(DownloadsTab) }) {
                                Icon(Icons.Outlined.Download, stringResource(R.string.download_hub_title))
                            }
                        }
                    }
                }
            }
            eu.kanade.tachiyomi.ui.watch.WatchTogetherButton()
            NotificationAccessWarningButton(compact = cinema && !searching)
        }
    }

    @Composable
    private fun HomeBottomControls(
        showNavigation: Boolean,
        modern: Boolean,
        motion: Boolean,
        currentTab: eu.kanade.presentation.util.Tab,
        tabs: List<eu.kanade.presentation.util.Tab>,
        ownsMiniControllers: Boolean,
        imeVisible: Boolean,
        modifier: Modifier = Modifier,
        backdrop: Backdrop? = null,
        onAuxiliaryHeightChanged: ((Int) -> Unit)? = null,
    ) {
        val searching = currentTab == UnifiedSearchTab
        var retainSearchImePadding by remember { mutableStateOf(searching) }
        LaunchedEffect(searching, imeVisible) {
            if (searching || !imeVisible) retainSearchImePadding = searching
        }
        val padForIme = searching || (modern && retainSearchImePadding && imeVisible)
        val unifiedSearch = LocalUnifiedSearch.current
        Column(
            modifier
                .posterForeground(zIndex = 3f)
                .then(if (padForIme) Modifier.imePadding() else Modifier),
        ) {
            Column(
                if (onAuxiliaryHeightChanged == null) {
                    Modifier
                } else {
                    Modifier.onSizeChanged {
                        onAuxiliaryHeightChanged(it.height)
                    }
                },
            ) {
                if (currentTab != MoreTab) ReadyAppUpdateSurface(allowDismiss = true)
                if (ownsMiniControllers) {
                    eu.kanade.tachiyomi.ui.watch.WatchMiniController(includeNavigationInsets = !showNavigation)
                    CastMiniController(includeNavigationInsets = !showNavigation)
                }
            }
            AnimatedVisibility(
                visible = showNavigation,
                enter =
                if (modern) {
                    expandVertically(tween(if (motion) ModernMotion.RESIZE_MILLIS else 0))
                } else {
                    expandVertically()
                },
                exit =
                if (modern) {
                    shrinkVertically(tween(if (motion) ModernMotion.RESIZE_MILLIS else 0))
                } else {
                    shrinkVertically()
                },
            ) {
                if (modern) {
                    Column {
                        AnimatedVisibility(
                            visible = searching,
                            // Keep the search viewport's footer height stable while the filters slide in.
                            modifier = Modifier.clipToBounds(),
                            enter =
                            fadeIn(tween(if (motion) ModernMotion.PAGE_MILLIS else 0)) +
                                slideInVertically(
                                    tween(if (motion) ModernMotion.RESIZE_MILLIS else 0),
                                    initialOffsetY = { it },
                                ),
                            exit =
                            fadeOut(tween(if (motion) ModernMotion.EXIT_MILLIS else 0)) +
                                slideOutVertically(
                                    tween(if (motion) ModernMotion.RESIZE_MILLIS else 0),
                                    targetOffsetY = { it },
                                ),
                        ) {
                            Box(
                                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background),
                            ) {
                                if (eu.kanade.tachiyomi.ui.news.LocalNewsSearch.current) {
                                    eu.kanade.tachiyomi.ui.news.NewsFilterBar(
                                        requireNotNull(
                                            eu.kanade.tachiyomi.ui.news.LocalNewsModel.current,
                                        ),
                                    )
                                } else if (unifiedSearch != null) {
                                    UnifiedSearchGenreBar(unifiedSearch)
                                }
                            }
                        }
                        if (LocalLiquidGlass.current) {
                            FloatingNavigationSurface(backdrop) { compact ->
                                DockTabs(tabs, compact, motion, useGlass = true, refractionEnabled = backdrop != null)
                            }
                        } else {
                            FlatNavigationBar(tabs, searching, motion)
                        }
                    }
                } else {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 0.dp,
                    ) {
                        tabs.fastForEach { NavigationBarItem(it) }
                    }
                }
            }
        }
    }

    @Composable
    private fun FlatNavigationBar(
        tabs: List<eu.kanade.presentation.util.Tab>,
        searching: Boolean,
        motion: Boolean,
    ) {
        val selectTab = LocalSelectHomeTab.current
        FlatNavigationSurface { compact ->
            if (searching) {
                FloatingSearchQuery(compact, onBrowse = { selectTab(BrowseTab) })
            } else {
                DockTabs(tabs, compact, motion, useGlass = false)
            }
        }
    }

    @Composable
    private fun DockTabs(
        tabs: List<eu.kanade.presentation.util.Tab>,
        compact: Boolean,
        motion: Boolean,
        useGlass: Boolean,
        refractionEnabled: Boolean = false,
    ) {
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val selectTab = LocalSelectHomeTab.current
        val current = LocalTabNavigator.current.current
        val selectedTab = if (current == BrowseTab) MoreTab else current
        val selectedIndex = tabs.indexOfFirst { it::class == selectedTab::class }
        val browseTitle = BrowseTab.options.title
        val items = tabs.map { tab ->
            val isSearch = tab == UnifiedSearchTab
            val options = tab.options
            val satinGlyph = if (useGlass) {
                when (tab) {
                    DiscoveryTab -> SatinNavigationGlyph.Home
                    LibrariesTab -> SatinNavigationGlyph.Library
                    UnifiedSearchTab -> SatinNavigationGlyph.Search
                    ReleasesTab -> SatinNavigationGlyph.Releases
                    MoreTab -> SatinNavigationGlyph.More
                    else -> null
                }
            } else {
                null
            }
            FloatingNavigationItem(
                label = options.title,
                testTag = navigationTag(tab),
                onClick = {
                    if (current::class == tab::class) {
                        scope.launch { tab.onReselect(navigator) }
                    } else {
                        selectTab(tab)
                    }
                },
                onLongClick = if (isSearch) ({ selectTab(BrowseTab) }) else null,
                longClickLabel = browseTitle.takeIf { isSearch },
                icon = { highlighted -> NavigationIconItem(tab, options, satinGlyph, highlighted) },
            )
        }
        if (useGlass) {
            FloatingNavigationItems(
                items = items,
                selectedIndex = selectedIndex,
                compact = compact,
                elasticMotion = motion,
                refractionEnabled = refractionEnabled,
                expansionIndex = tabs.indexOf(UnifiedSearchTab).takeIf { it >= 0 } ?: tabs.size / 2,
                expanded = current == UnifiedSearchTab,
                expandedContent = { FloatingSearchQuery(compact, onBrowse = { selectTab(BrowseTab) }) },
            )
        } else {
            FlatNavigationItems(items, selectedIndex, compact, motion)
        }
    }

    @Composable
    private fun FloatingSearchQuery(compact: Boolean, onBrowse: () -> Unit) {
        val close = LocalCloseUnifiedSearch.current
        if (eu.kanade.tachiyomi.ui.news.LocalNewsSearch.current) {
            val newsModel = requireNotNull(eu.kanade.tachiyomi.ui.news.LocalNewsModel.current)
            val newsState by newsModel.state.collectAsState()
            eu.kanade.tachiyomi.ui.search.UnifiedSearchQueryBar(
                newsState.query,
                newsModel::edit,
                newsModel::submit,
                compact,
                close,
                onBrowse,
                stringResource(R.string.news_search_hint),
            )
        } else {
            UnifiedSearchBar(
                requireNotNull(LocalUnifiedSearch.current),
                compact,
                close,
                onBrowse,
            )
        }
    }

    @Composable
    private fun RowScope.NavigationBarItem(tab: eu.kanade.presentation.util.Tab) {
        val tabNavigator = LocalTabNavigator.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val selectTab = LocalSelectHomeTab.current
        val selected = tabNavigator.current::class == tab::class
        val options = tab.options
        NavigationBarItem(
            colors =
            if (LocalNyanimeStyle.current) {
                NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onSurface,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    indicatorColor = Color.Transparent,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                NavigationBarItemDefaults.colors()
            },
            modifier =
            Modifier.semantics { testTagsAsResourceId = true }.testTag(navigationTag(tab)),
            selected = selected,
            onClick = {
                if (!selected) {
                    selectTab(tab)
                } else {
                    scope.launch { tab.onReselect(navigator) }
                }
            },
            icon = { NavigationIconItem(tab, options) },
            label = {
                Text(
                    text = options.title,
                    style =
                    if (LocalNyanimeStyle.current) {
                        MaterialTheme.typography.labelMedium
                    } else {
                        MaterialTheme.typography.labelLarge
                    },
                    maxLines = if (tab == LibrariesTab) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            alwaysShowLabel = true,
        )
    }

    @Composable
    fun NavigationRailItem(tab: eu.kanade.presentation.util.Tab) {
        val tabNavigator = LocalTabNavigator.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val selectTab = LocalSelectHomeTab.current
        val selected = tabNavigator.current::class == tab::class
        val options = tab.options
        NavigationRailItem(
            colors =
            if (LocalNyanimeStyle.current) {
                NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onSurface,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    indicatorColor = Color.Transparent,
                )
            } else {
                NavigationRailItemDefaults.colors()
            },
            modifier =
            Modifier.semantics { testTagsAsResourceId = true }.testTag(navigationTag(tab)),
            selected = selected,
            onClick = {
                if (!selected) {
                    selectTab(tab)
                } else {
                    scope.launch { tab.onReselect(navigator) }
                }
            },
            icon = { NavigationIconItem(tab, options) },
            label = {
                Text(
                    text = options.title,
                    style =
                    if (LocalNyanimeStyle.current) {
                        MaterialTheme.typography.labelMedium
                    } else {
                        MaterialTheme.typography.labelLarge
                    },
                    maxLines = if (tab == LibrariesTab) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            alwaysShowLabel = true,
        )
    }

    @Composable
    private fun NavigationIconItem(
        tab: eu.kanade.presentation.util.Tab,
        options: TabOptions,
        satinGlyph: SatinNavigationGlyph? = null,
        highlighted: Boolean = false,
    ) {
        BadgedBox(
            badge = {
                when {
                    UpdatesTab::class.isInstance(tab) ||
                        (
                            tab == eu.kanade.tachiyomi.ui.discovery.DiscoveryTab &&
                                uiPreferences.navStyle().get() ==
                                eu.kanade.domain.ui.model.NavStyle.DISCOVERY
                            ) -> {
                        val count by
                            produceState(initialValue = 0) {
                                val pref = Injekt.get<LibraryPreferences>()
                                combine(
                                    pref.newAnimeUpdatesCount().changes(),
                                    pref.newMangaUpdatesCount().changes(),
                                ) { countAnime, countManga ->
                                    countAnime + countManga
                                }
                                    .collectLatest {
                                        value = if (pref.newShowUpdatesCount().get()) it else 0
                                    }
                            }
                        if (count > 0) {
                            Badge {
                                val desc =
                                    pluralStringResource(
                                        MR.plurals.notification_chapters_generic,
                                        count = count,
                                        count,
                                    )
                                Text(
                                    text = count.toString(),
                                    modifier = Modifier.semantics { contentDescription = desc },
                                )
                            }
                        }
                    }
                    tab == MoreTab -> {
                        val context = LocalContext.current
                        val repository = remember(context) { ExtensionStoreRepository.get(context) }
                        val count by produceState(initialValue = 0, repository) {
                            repository.entries.collectLatest {
                                value = StoreCatalogue.systemUpdateCount(it)
                            }
                        }
                        ExtensionUpdatesBadge(count)
                    }
                    BrowseTab::class.isInstance(tab) -> {
                        val count by
                            produceState(initialValue = 0) {
                                val pref = Injekt.get<SourcePreferences>()
                                combine(
                                    pref.mangaExtensionUpdatesCount().changes(),
                                    pref.animeExtensionUpdatesCount().changes(),
                                ) { extCount, animeExtCount ->
                                    extCount + animeExtCount
                                }
                                    .collectLatest { value = it }
                            }
                        ExtensionUpdatesBadge(count)
                    }
                }
            },
        ) {
            if (satinGlyph != null) {
                SatinNavigationIcon(satinGlyph, highlighted)
            } else {
                Icon(
                    painter = options.icon!!,
                    contentDescription = null,
                )
            }
        }
    }

    @Composable
    private fun ExtensionUpdatesBadge(count: Int) {
        if (count <= 0) return
        Badge {
            val description = pluralStringResource(MR.plurals.update_check_notification_ext_updates, count, count)
            Text(
                text = count.toString(),
                modifier = Modifier.semantics { contentDescription = description },
            )
        }
    }

    private fun navigationTag(tab: eu.kanade.presentation.util.Tab) =
        when (tab) {
            ReleasesTab -> "releases"
            LibrariesTab -> "libraries"
            AnimeLibraryTab -> "library_anime"
            MangaLibraryTab -> "library_manga"
            UnifiedSearchTab -> "search"
            BrowseTab -> "browse"
            MoreTab -> "more"
            eu.kanade.tachiyomi.ui.discovery.DiscoveryTab -> "discovery"
            else -> "navigation_other"
        }

    suspend fun search(query: String) {
        librarySearchEvent.send(query)
    }

    suspend fun openTab(tab: Tab) {
        openTabEvent.send(tab)
    }

    suspend fun showBottomNav(show: Boolean) {
        showBottomNavEvent.send(show)
    }

    sealed interface Tab {
        data object Home : Tab

        data class AnimeLib(val animeIdToOpen: Long? = null) : Tab

        data class Library(val mangaIdToOpen: Long? = null) : Tab

        data object Releases : Tab

        data object Updates : Tab

        data object History : Tab

        data class Browse(val toExtensions: Boolean = false, val anime: Boolean = false) : Tab

        data class More(val toDownloads: Boolean) : Tab
    }
}
