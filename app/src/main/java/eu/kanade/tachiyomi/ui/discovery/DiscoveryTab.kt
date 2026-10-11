package eu.kanade.tachiyomi.ui.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.discovery.CatalogRow
import eu.kanade.presentation.discovery.ContinueWatchingRow
import eu.kanade.presentation.discovery.DiscoveryHomeHeader
import eu.kanade.presentation.discovery.EditorialHomeHeroSkeleton
import eu.kanade.presentation.discovery.FeaturedCarousel
import eu.kanade.presentation.discovery.HomeCategories
import eu.kanade.presentation.discovery.HomeCategoryTransition
import eu.kanade.presentation.discovery.HomeCinemaTheme
import eu.kanade.presentation.discovery.HomeContinuityHeader
import eu.kanade.presentation.discovery.HomeHeroSkeleton
import eu.kanade.presentation.discovery.HomeHistoryActions
import eu.kanade.presentation.discovery.HomeLoadingSkeleton
import eu.kanade.presentation.discovery.HomeLoadingTransition
import eu.kanade.presentation.discovery.HomePosterRowSkeleton
import eu.kanade.presentation.discovery.LoadNotice
import eu.kanade.presentation.discovery.LocalAnimeRow
import eu.kanade.presentation.discovery.LocalHomeContentInset
import eu.kanade.presentation.discovery.LocalHomeContinuity
import eu.kanade.presentation.discovery.LocalHomeFixedHeader
import eu.kanade.presentation.discovery.LocalHomeLogoInset
import eu.kanade.presentation.discovery.LocalHomeWeek
import eu.kanade.presentation.discovery.LocalSourceHomeArtworkMotion
import eu.kanade.presentation.discovery.PosterCard
import eu.kanade.presentation.discovery.SectionHeader
import eu.kanade.presentation.discovery.awaitingContent
import eu.kanade.presentation.discovery.displayTitle
import eu.kanade.presentation.discovery.homeContinuitySource
import eu.kanade.presentation.discovery.homeWeekItem
import eu.kanade.presentation.discovery.rememberHomeWeek
import eu.kanade.presentation.discovery.rememberWeekPosition
import eu.kanade.presentation.discovery.settledEmpty
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.Navigator
import eu.kanade.presentation.navigation.TabOptions
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.navigation.rememberScreenModel
import eu.kanade.presentation.theme.LocalNyanimeStyle
import eu.kanade.presentation.theme.NyanimeHeader
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.discovery.ContinueWatchingRefresher
import eu.kanade.tachiyomi.data.discovery.MangaHomeCategories
import eu.kanade.tachiyomi.ui.browse.anime.source.browse.BrowseAnimeSourceScreen
import eu.kanade.tachiyomi.ui.discovery.manga.MangaHomeTabContent
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.history.HistoriesTab
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.ui.updates.AcknowledgeUpdateNoticeWhenVisible
import eu.kanade.tachiyomi.ui.updates.UpdatesTab
import eu.kanade.tachiyomi.ui.updates.dismissLibraryUpdate
import eu.kanade.tachiyomi.ui.updates.hasNewLibraryUpdateNotice
import eu.kanade.tachiyomi.ui.updates.markLibraryUpdateNoticesSeen
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import tachiyomi.domain.discovery.CatalogAnime
import tachiyomi.domain.discovery.CatalogFailureReason
import tachiyomi.domain.discovery.CatalogFeed
import tachiyomi.domain.discovery.SectionState
import tachiyomi.domain.entries.anime.model.asAnimeCover
import tachiyomi.domain.source.anime.interactor.GetRemoteAnime
import tachiyomi.presentation.core.components.material.PullRefresh
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

data object DiscoveryTab : Tab {
    const val MANGA_CATEGORY = MangaHomeCategories.DEFAULT_CATEGORY
    const val NEWS_CATEGORY = "nyanime:news"
    const val TV_CATEGORY = "nyanime:tv"
    val newsSelected = kotlinx.coroutines.flow.MutableStateFlow(false)
    private val reselectRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val updateRequests = MutableSharedFlow<String>(extraBufferCapacity = 1)

    internal fun revealUpdates(pageKey: String) {
        updateRequests.tryEmit(pageKey)
    }

    override suspend fun onReselect(navigator: Navigator) {
        reselectRequests.emit(Unit)
    }

    override val options: TabOptions
        @Composable get() = TabOptions(5u, "Home", rememberVectorPainter(Icons.Outlined.Home))

    @Composable
    override fun Content() {
        val classicHomeLayout = remember { Injekt.get<UiPreferences>().classicHomeLayout() }
        val classicHome by classicHomeLayout.changes().collectAsState(initial = classicHomeLayout.get())
        val cinema = LocalNyanimeStyle.current && !classicHome
        HomeCinemaTheme(cinema) { DiscoveryContent(classicHome, cinema) }
    }

    @Composable
    private fun DiscoveryContent(classicHome: Boolean, cinema: Boolean) {
        val model = rememberScreenModel { DiscoveryHomeScreenModel() }
        var selected by
            rememberSaveable(
                stateSaver =
                Saver<String?, Any>(
                    save = { it.orEmpty() },
                    restore = DiscoveryHomeAvailability::restoreSelection,
                ),
            ) {
                mutableStateOf(model.restoreCategory())
            }
        val news = requireNotNull(eu.kanade.tachiyomi.ui.news.LocalNewsModel.current)
        val titles = SupplementalHomeTitles(
            news = androidx.compose.ui.res.stringResource(eu.kanade.tachiyomi.R.string.news_title),
            tv = androidx.compose.ui.res.stringResource(eu.kanade.tachiyomi.R.string.tv_title),
            novel = androidx.compose.ui.res.stringResource(eu.kanade.tachiyomi.R.string.novel_library),
        )
        val navigation = remember(model, news.repository, titles) {
            model.navigation(news.repository.registry.state, titles)
        }.collectAsState().value
        val requested = selected
        val selection = remember(navigation, requested) { navigation.select(requested) }
        val headerSelection by rememberUpdatedState(selection)
        LaunchedEffect(requested, selection.id, navigation.loading) {
            if (!navigation.loading && requested != selection.id && selected == requested) selected = selection.id
        }
        LaunchedEffect(selection.news) { newsSelected.value = selection.news }
        val selectCategory: (String?) -> Unit = { id ->
            selected = id
            model.rememberCategory(id)
        }
        val cycleCategory = { selectCategory(HomeCategories.next(selection.id, navigation.choices)) }
        val savedState = rememberSaveableStateHolder()
        val page =
            rememberHomePage(
                homeKey = selection.sourceHomeId,
                manga = selection.mangaHomeId != null,
                initializing = navigation.loading,
                news = selection.news,
                mangaHomeId = selection.mangaHomeId ?: MangaHomeCategories.DEFAULT_HOME,
                tv = selection.tv,
                empty = !navigation.loading && navigation.choices.isEmpty(),
                novel = selection.novel,
            )
        val header = page.headerState(navigation.homes)
        val week = rememberHomeWeek(
            page is DiscoveryHomePage.Catalog || page is DiscoveryHomePage.Source || page is DiscoveryHomePage.Manga,
        )
        val navigator = LocalNavigator.currentOrThrow
        val continuousHeader = LocalHomeFixedHeader.current
        val glassContinuity = LocalHomeContinuity.current
        Scaffold(
            containerColor =
            if (continuousHeader && !cinema) Color.Transparent else MaterialTheme.colorScheme.background,
            contentWindowInsets =
            if (continuousHeader) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets,
            topBar = {
                val controls: @Composable () -> Unit = {
                    // Read the selection in the persistent controls' own composition.
                    val current = headerSelection
                    val menu = current.navigation
                    DiscoveryHomeHeader(
                        selectedHome = current.id,
                        homes = menu.homes,
                        onSelect = selectCategory,
                        onBack =
                        if (navigator.lastItem == DiscoveryTab) ({ navigator.pop() }) else null,
                        onSearch = header.onSearch,
                        onRefresh = header.onRefresh,
                        onUpdates = header.onUpdates,
                        hasUpdates = header.hasUpdates,
                        artworkRefreshKey = header.artworkRefreshKey,
                        categoryChoices = menu.choices,
                        categoryBranding = if (eu.kanade.presentation.discovery.sourceHomeLogoEnabled()) {
                            menu.categoryBranding
                        } else {
                            emptyMap()
                        },
                        onPrioritizeCategory = model::prioritizeCategory,
                        nativeFallback = menu.nativeFallback,
                    )
                }
                when {
                    glassContinuity != null -> HomeContinuityHeader(
                        glassContinuity,
                        LocalHomeLogoInset.current,
                        cinema,
                        controls,
                    )
                    continuousHeader -> NyanimeHeader(
                        topInset = LocalHomeLogoInset.current,
                        sharedTransitionOverlay = true,
                        content = controls,
                    )
                    else -> controls()
                }
            },
        ) { padding ->
            val topInset = if (continuousHeader) padding.calculateTopPadding() else 0.dp
            val bodyPadding =
                if (continuousHeader) {
                    PaddingValues(bottom = padding.calculateBottomPadding())
                } else {
                    padding
                }
            CompositionLocalProvider(
                LocalHomeContentInset provides topInset,
                LocalHomeWeek provides week,
            ) {
                val pageBackdrop = if (glassContinuity !=
                    null
                ) {
                    Modifier.homeContinuitySource(glassContinuity)
                } else {
                    Modifier
                }
                HomeCategoryTransition(
                    page = page,
                    modifier = Modifier.fillMaxSize().then(pageBackdrop).padding(bodyPadding),
                ) { displayed, active ->
                    savedState.SaveableStateProvider(displayed.key) {
                        when (displayed) {
                            DiscoveryHomePage.Novel ->
                                it.lorelore.nyanime.novel.ui.NovelHomeContent(
                                    active = active,
                                    onCycleCategory = cycleCategory,
                                )
                            is DiscoveryHomePage.Tv -> {
                                val context = LocalContext.current
                                Box(Modifier.padding(top = LocalHomeContentInset.current)) {
                                    eu.kanade.tachiyomi.ui.tv.TvHomeContent(
                                        displayed.model,
                                        active,
                                        onPlay = {
                                            eu.kanade.tachiyomi.ui.tv.TvActions.play(context, it)
                                        },
                                        onShare = {
                                            eu.kanade.tachiyomi.ui.tv.TvActions.share(context, it)
                                        },
                                        onRoom = {
                                            eu.kanade.tachiyomi.ui.tv.TvActions.room(context, it)
                                        },
                                    )
                                }
                            }
                            is DiscoveryHomePage.News ->
                                Box(Modifier.padding(top = LocalHomeContentInset.current)) {
                                    eu.kanade.tachiyomi.ui.news.NewsContent(displayed.model, active)
                                }
                            DiscoveryHomePage.Initializing -> HomeLoadingSkeleton()
                            DiscoveryHomePage.Empty ->
                                eu.kanade.presentation.discovery.HomeEmptyContent(
                                    onDownloads = { navigator.push(eu.kanade.tachiyomi.ui.download.DownloadsTab) },
                                ) {
                                    navigator.push(eu.kanade.tachiyomi.ui.browse.BrowseTab)
                                }
                            is DiscoveryHomePage.Manga ->
                                MangaHomeTabContent(
                                    page = displayed,
                                    active = active,
                                    onCycleCategory = cycleCategory,
                                )
                            is DiscoveryHomePage.Source ->
                                SourceHomeContent(
                                    page = displayed,
                                    active = active,
                                    onCycleCategory = cycleCategory,
                                    classicHome = classicHome,
                                )
                            is DiscoveryHomePage.Catalog ->
                                CompositionLocalProvider(LocalSourceHomeArtworkMotion provides false) {
                                    AnimeContent(displayed, active, cycleCategory, classicHome)
                                }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun AnimeContent(
        page: DiscoveryHomePage.Catalog,
        active: Boolean,
        onCycleCategory: () -> Unit,
        classicHome: Boolean,
    ) {
        val model = page.model
        val editorial = LocalNyanimeStyle.current && !classicHome
        val state by model.state.collectAsState()
        val week = LocalHomeWeek.current
        val continueWatchingRefresher = remember { Injekt.get<ContinueWatchingRefresher>() }
        val scope = rememberCoroutineScope()
        LifecycleStartEffect(active, state.offline, state.sources.isNotEmpty()) {
            val refreshJob =
                if (active && !state.offline && state.sources.isNotEmpty()) {
                    scope.launch { continueWatchingRefresher.refresh() }
                } else {
                    null
                }
            onStopOrDispose { refreshJob?.cancel() }
        }
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val dismissedUpdates = remember { Injekt.get<UiPreferences>().dismissedLibraryUpdates() }
        val seenNotices = remember { Injekt.get<UiPreferences>().lastSeenAnimeUpdateNotice() }
        val lastSeenAt by seenNotices.changes().collectAsState(initial = seenNotices.get())
        val autoAcknowledge = remember { Injekt.get<UiPreferences>().autoAcknowledgeHomeUpdates() }
        val acknowledgeOnScroll by
            autoAcknowledge.changes().collectAsState(initial = autoAcknowledge.get())
        val updateKeys = state.updates.data.orEmpty().mapNotNull { it.updateKey }.toSet()
        val hasNewUpdates = hasNewLibraryUpdateNotice(updateKeys, lastSeenAt)
        val listState = rememberLazyListState()
        val rememberWeek = rememberWeekPosition(page.key, listState, active)
        val viewing = rememberHomeViewingSignals(state.resume.data, editorial && active)
        KeepDiscoveryStartVisible(listState, viewing.resumeFirst)
        HandleHomeReselect(listState, onCycleCategory, active)
        HandleHomeUpdateRequest(listState, page.key, 2, active)
        AcknowledgeUpdateNoticeWhenVisible(
            listState,
            "updates",
            updateKeys,
            active && hasNewUpdates && acknowledgeOnScroll,
            seenNotices,
            LocalHomeContentInset.current,
        )
        val openUpdatesScreen: () -> Unit = {
            markLibraryUpdateNoticesSeen(seenNotices, updateKeys)
            navigator.push(UpdatesTab)
        }
        val library = rememberFeaturedLibraryActions(active)
        val openCatalog: (CatalogAnime) -> Unit = {
            navigator.push(CatalogDetailScreen(it.id.value, it.id.provider))
        }
        var sourceMenu by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(active) { if (!active) sourceMenu = false }
        val selected = state.sources.firstOrNull { it.id == state.selectedSource }
        Box(Modifier.fillMaxSize()) {
            PullRefresh(
                refreshing =
                state.catalog.values.any { it.loading } ||
                    state.popular.loading ||
                    state.latest.loading,
                enabled = !state.offline,
                onRefresh = model::refresh,
                indicatorOnGestureOnly = true,
                indicatorPadding = PaddingValues(top = LocalHomeContentInset.current),
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    state = listState,
                    contentPadding =
                    PaddingValues(
                        top = LocalHomeContentInset.current,
                        bottom =
                        24.dp +
                            eu.kanade.tachiyomi.ui.home.LocalFloatingNavigationInset
                                .current,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    for (lead in discoveryLeadOrder(viewing.resumeFirst)) {
                        when (lead) {
                            DiscoveryLead.FEATURED -> {
                                item(key = "hero") {
                                    val featured = state.catalog[CatalogFeed.TRENDING] ?: SectionState()
                                    val items = featured.data?.items.orEmpty()
                                    val ordered =
                                        remember(viewing, items) { viewing.rankFeatured(items, CatalogAnime::genres) }
                                    HomeLoadingTransition(
                                        loading = featured.awaitingContent,
                                        placeholder = {
                                            if (editorial) {
                                                EditorialHomeHeroSkeleton()
                                            } else {
                                                HomeHeroSkeleton(withBrowseAction = false)
                                            }
                                        },
                                    ) {
                                        FeaturedCarousel(
                                            ordered,
                                            openCatalog,
                                            eu.kanade.presentation.discovery.featuredCarouselAutoplay(
                                                listState,
                                                "hero",
                                                active,
                                            ),
                                            editorial = editorial,
                                            secondaryAction = { library.catalog(it) },
                                        )
                                    }
                                }
                            }
                            DiscoveryLead.RESUME -> {
                                item(key = "resume") {
                                    if (editorial && state.resume.settledEmpty) {
                                        HomeHistoryActions(onHistory = { navigator.push(HistoriesTab) })
                                    } else {
                                        SectionHeader(stringResource(R.string.home_resume_heading)) {
                                            navigator.push(HistoriesTab)
                                        }
                                    }
                                    ContinueWatchingRow(
                                        state.resume.copy(data = state.resume.data?.let(viewing::rankResume)),
                                        { navigator.push(AnimeScreen(it)) },
                                        compactWhenEmpty = editorial,
                                    ) { item ->
                                        scope.launch {
                                            context.playDiscoveryEpisode(
                                                item.episode,
                                                item.forcedStartPositionMs,
                                            )
                                        }
                                    }
                                    if (!editorial && state.resume.data?.isEmpty() == true) {
                                        TextButton(
                                            onClick = {
                                                navigator.push(CatalogListScreen(CatalogFeed.TRENDING))
                                            },
                                        ) {
                                            Text("Scopri cosa guardare")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (state.updates.data?.isNotEmpty() == true) {
                        item(key = "updates") {
                            SectionHeader(stringResource(R.string.home_your_updates), openUpdatesScreen)
                            LocalAnimeRow(
                                state.updates,
                                { item ->
                                    item.updateKey?.let {
                                        dismissLibraryUpdate(dismissedUpdates, it)
                                    }
                                    navigator.push(AnimeScreen(item.anime.id))
                                },
                            ) { item ->
                                item.updateKey?.let { dismissLibraryUpdate(dismissedUpdates, it) }
                                scope.launch { context.playDiscoveryEpisode(item.episode) }
                            }
                        }
                    }
                    homeWeekItem(week, rememberWeek)
                    if (!editorial || state.offline) {
                        item(key = "shortcuts") {
                            if (!editorial) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                ) {
                                    TextButton(onClick = { navigator.push(HistoriesTab) }) {
                                        Text("Cronologia")
                                    }
                                }
                            }
                            if (state.offline) {
                                Text(
                                    "Solo download · catalogo salvato",
                                    Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }
                    }
                    state.catalogueOutage?.let { message ->
                        item(key = "catalogue-outage") {
                            LoadNotice(false, message, false) {
                                state.catalog
                                    .filterValues { it.failureReason == CatalogFailureReason.SERVICE_UNAVAILABLE }
                                    .keys.forEach { model.load(it, true) }
                            }
                        }
                    }
                    if (state.catalog.values.any { it.data?.provider == "kitsu" }) {
                        item(key = "catalogue-fallback") {
                            Text(
                                "Catalogo alternativo Kitsu attivo · nessuna selezione manuale necessaria",
                                Modifier.padding(horizontal = 16.dp),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    items(
                        DiscoveryScreenModel.feeds.filter { feed ->
                            val section = state.catalog[feed]
                            section?.failureReason != CatalogFailureReason.SERVICE_UNAVAILABLE || section.data != null
                        },
                        key = { it.name },
                    ) { feed ->
                        val section = state.catalog[feed] ?: SectionState()
                        Column {
                            SectionHeader(feed.displayTitle()) {
                                navigator.push(CatalogListScreen(feed))
                            }
                            if (feed == CatalogFeed.WEEK) {
                                Text(
                                    "Messa in onda · la disponibilità nelle fonti può variare",
                                    Modifier.padding(horizontal = 16.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            val error =
                                section.error.takeUnless {
                                    section.failureReason ==
                                        CatalogFailureReason.SERVICE_UNAVAILABLE
                                }
                            LoadNotice(
                                section.loading,
                                error,
                                section.stale,
                                showLoadingIndicator = false,
                            ) {
                                model.load(feed, true)
                            }
                            HomeLoadingTransition(
                                loading = section.awaitingContent,
                                placeholder = { HomePosterRowSkeleton() },
                            ) {
                                CatalogRow(
                                    section.data?.items.orEmpty(),
                                    openCatalog,
                                    feed == CatalogFeed.WEEK,
                                )
                            }
                            if (feed == CatalogFeed.WEEK) {
                                section.data?.notice?.let {
                                    Text(it, Modifier.padding(horizontal = 16.dp))
                                }
                            }
                            if (
                                section.data?.items?.isEmpty() == true &&
                                section.data?.notice == null &&
                                !section.loading
                            ) {
                                Text(
                                    "Nessun anime disponibile",
                                    Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }
                    }
                    item(key = "source-picker") {
                        if (selected != null && !state.offline) {
                            SectionHeader(stringResource(R.string.home_editorial_source_archive)) {
                                navigator.push(BrowseAnimeSourceScreen(selected.id, GetRemoteAnime.QUERY_POPULAR))
                            }
                        } else {
                            SectionHeader("Dalle tue fonti")
                        }
                        Column {
                            TextButton(
                                onClick = { sourceMenu = true },
                                enabled = state.sources.isNotEmpty(),
                            ) {
                                val sourceLabel = selected?.let {
                                    "${it.name} (${it.language.uppercase()}) ▾"
                                }
                                Text(sourceLabel ?: "Nessuna fonte abilitata")
                            }
                            if (active) {
                                DropdownMenu(
                                    expanded = sourceMenu,
                                    onDismissRequest = { sourceMenu = false },
                                ) {
                                    state.sources.forEach { source ->
                                        DropdownMenuItem(
                                            text = {
                                                Text("${source.name} (${source.language.uppercase()})")
                                            },
                                            onClick = {
                                                sourceMenu = false
                                                model.selectSource(source.id)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        if (state.sources.isEmpty()) {
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        HomeScreen.openTab(
                                            HomeScreen.Tab.Browse(toExtensions = true, anime = true),
                                        )
                                    }
                                },
                            ) {
                                Text("Configura le estensioni")
                            }
                        }
                    }
                    if (selected != null && !state.offline) {
                        items(
                            if (selected.supportsLatest) listOf(false, true) else listOf(false),
                            key = {
                                "source:$it"
                            },
                        ) { latest ->
                            val section = if (latest) state.latest else state.popular
                            Column {
                                val title = if (latest) "Ultimi aggiornamenti" else "Popolari"
                                SectionHeader("$title · ${selected.name}") {
                                    val query =
                                        if (latest) {
                                            GetRemoteAnime.QUERY_LATEST
                                        } else {
                                            GetRemoteAnime.QUERY_POPULAR
                                        }
                                    navigator.push(BrowseAnimeSourceScreen(selected.id, query))
                                }
                                LoadNotice(
                                    section.loading,
                                    section.error,
                                    section.stale,
                                    showLoadingIndicator = false,
                                ) {
                                    model.loadSource(latest)
                                }
                                HomeLoadingTransition(
                                    loading = section.awaitingContent,
                                    placeholder = { HomePosterRowSkeleton() },
                                ) {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(section.data.orEmpty(), key = { it.id }) { anime ->
                                            PosterCard(
                                                anime.title,
                                                anime.asAnimeCover(),
                                                selected.language.uppercase(),
                                                { navigator.push(AnimeScreen(anime.id, true)) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Text(
                            "Informazioni del catalogo: AniList · alternativa automatica Kitsu",
                            Modifier.padding(horizontal = 16.dp),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }

    @Composable
    internal fun HandleHomeReselect(
        listState: LazyListState,
        onAtTop: () -> Unit,
        active: Boolean = true,
    ) {
        val motion = appMotionEnabled()
        val currentOnAtTop by rememberUpdatedState(onAtTop)
        LaunchedEffect(listState, motion, active) {
            if (!active) return@LaunchedEffect
            var scrollJob: Job? = null
            reselectRequests.collect {
                // A second tap during the return must not cycle after the animation ends.
                if (scrollJob?.isActive == true) return@collect
                if (listState.canScrollBackward) {
                    scrollJob = launch {
                        if (motion) listState.animateScrollToItem(0) else listState.scrollToItem(0)
                    }
                } else {
                    currentOnAtTop()
                }
            }
        }
    }

    @Composable
    internal fun HandleHomeUpdateRequest(
        listState: LazyListState,
        pageKey: String,
        index: Int,
        active: Boolean,
    ) {
        val motion = appMotionEnabled()
        val currentIndex by rememberUpdatedState(index)
        LaunchedEffect(listState, pageKey, active, motion) {
            if (!active) return@LaunchedEffect
            updateRequests.collect { target ->
                if (target == pageKey) {
                    if (motion) {
                        listState.animateScrollToItem(currentIndex)
                    } else {
                        listState.scrollToItem(currentIndex)
                    }
                }
            }
        }
    }
}
