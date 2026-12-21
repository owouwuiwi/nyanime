package eu.kanade.tachiyomi.ui.search

import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.domain.entries.manga.model.toDomainManga
import eu.kanade.domain.source.anime.interactor.GetAnimeIncognitoState
import eu.kanade.domain.source.manga.interactor.GetMangaIncognitoState
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.discovery.HomeCategories
import eu.kanade.presentation.navigation.StateScreenModel
import eu.kanade.presentation.navigation.screenModelScope
import eu.kanade.presentation.util.ioCoroutineScope
import eu.kanade.tachiyomi.data.discovery.DiscoverySourceService
import eu.kanade.tachiyomi.data.discovery.ExtensionHomeRegistry
import eu.kanade.tachiyomi.data.discovery.ExtensionHomeServices
import eu.kanade.tachiyomi.data.discovery.MangaHomeCategories
import eu.kanade.tachiyomi.data.discovery.MangaHomeItem
import eu.kanade.tachiyomi.data.discovery.MangaHomePresentation
import eu.kanade.tachiyomi.data.discovery.MangaHomeRegistry
import eu.kanade.tachiyomi.data.discovery.MangaHomeService
import eu.kanade.tachiyomi.data.search.SearchCandidateScope
import eu.kanade.tachiyomi.data.search.SmartTitleSearch
import eu.kanade.tachiyomi.data.track.SourceTrackingHints
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.ui.browse.SourceSearchRunner
import eu.kanade.tachiyomi.ui.discovery.DiscoveryTab
import it.lorelore.nyanime.novel.source.NovelSearchPager
import it.lorelore.nyanime.novel.source.NovelSources
import it.lorelore.nyanime.presentation.main.HomeCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nyanime.extension.internal.layerFilters
import nyanime.extension.internal.layerSearch
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.search.ExtensionSearchAdapter
import tachiyomi.domain.search.SearchAssistance
import tachiyomi.domain.search.SearchMatchKind
import tachiyomi.domain.search.SearchMedium
import tachiyomi.domain.search.SearchPage
import tachiyomi.domain.search.SearchRequestBudget
import tachiyomi.domain.search.SearchResultRanker
import tachiyomi.domain.search.SearchSession
import tachiyomi.domain.search.mergeSearchAliases
import tachiyomi.domain.search.runtimeSearchTitle
import tachiyomi.domain.search.searchAliases
import tachiyomi.domain.search.searchTitle
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import java.io.IOException

data class UnifiedSearchProgress(
    val loading: Boolean = false,
    val nextPage: Int = 1,
    val more: Boolean = false,
    val error: String? = null,
)

data class UnifiedSearchState(
    val open: Boolean = false,
    val initializing: Boolean = true,
    val input: String = "",
    val query: String = "",
    val category: String? = null,
    val categories: List<HomeCategory> = emptyList(),
    val routes: List<UnifiedSearchRoute> = emptyList(),
    val extensions: List<UnifiedSearchExtension> = emptyList(),
    val selectedExtensions: Set<String> = emptySet(),
    val genres: List<UnifiedSearchGenre> = emptyList(),
    val selectedGenres: Set<String> = emptySet(),
    val resultSet: UnifiedSearchResultSet = UnifiedSearchResultSet.Empty,
    val includeOtherResults: Boolean = false,
    val progress: Map<String, UnifiedSearchProgress> = emptyMap(),
    val assistance: Map<SearchMedium, SearchAssistance> = emptyMap(),
    val exact: Boolean = false,
    val offline: Boolean = false,
    val removedFilters: Int = 0,
    val scrollRevision: Int = 0,
    val preparing: Boolean = false,
    val panel: UnifiedSearchPanel? = null,
) {
    val exploring
        get() = query.isBlank() && selectedGenres.isEmpty()

    val cards
        get() = resultSet.cards

    internal val includeOthers
        get() = includeOtherResults || query.isBlank()

    val results
        get() = resultSet.results(includeOthers)

    val broadResultsVisible
        get() =
            query.isNotBlank() &&
                cards.any { it.relevance.kind == SearchMatchKind.OTHER } &&
                !results.narrowed

    val loading
        get() = (open && (initializing || preparing)) || progress.values.any { it.loading }

    val more
        get() = !exploring && progress.values.any { it.more && it.error == null }

    val failures
        get() = progress.values.count { it.error != null }

    val extensionRoutes
        get() = if (selectedExtensions.isEmpty()) routes else routes.filter { it.extension in selectedExtensions }

    val scopedRoutes
        get() = extensionRoutes.filter { category == null || it.category == category }

    val selected
        get() = genres.filter { it.key in selectedGenres }

    val eligible
        get() = scopedRoutes.filter { UnifiedSearchFilters.request(it, selected) != null }
}

enum class UnifiedSearchPanel {
    CATEGORIES,
    FILTERS,
    EXTENSIONS,
    ASSISTANCE,
    SETTINGS,
}

private data class ExploreVisibility(
    val incognito: Boolean,
    val privateAnimePackages: Set<String>,
    val privateMangaPackages: Set<String>,
    val hideAnimeFavorites: Boolean,
    val hideMangaFavorites: Boolean,
    val showAdult: Boolean,
) {
    fun allowsSource(medium: SearchMedium, packageName: String, adult: Boolean): Boolean {
        val privatePackages = when (medium) {
            SearchMedium.VIDEO -> privateAnimePackages
            SearchMedium.MANGA -> privateMangaPackages
            SearchMedium.NOVEL -> emptySet()
        }
        return packageName !in privatePackages && (!adult || showAdult)
    }

    fun allows(entry: UnifiedSearchEntry) = when (entry.medium) {
        SearchMedium.VIDEO -> !hideAnimeFavorites || entry.anime?.favorite != true
        SearchMedium.MANGA -> !hideMangaFavorites || entry.manga?.favorite != true
        SearchMedium.NOVEL -> true
    }
}

internal fun publicExploreEntries(
    cached: List<UnifiedSearchEntry>,
    sources: Set<Pair<SearchMedium, Long>>,
    category: String?,
    visible: (UnifiedSearchEntry) -> Boolean,
): List<UnifiedSearchEntry> = cached.asSequence()
    .filter { (it.medium to it.source) in sources && (category == null || it.category == category) && visible(it) }
    .map { it.restrictTargets(sources) }
    .toList()

internal data class SearchPaneState(
    val searchRevision: Int,
    val removedFilters: Int,
    val panel: UnifiedSearchPanel?,
)

internal data class SearchFilterState(
    val genres: List<UnifiedSearchGenre>,
    val selectedGenres: Set<String>,
    val extensionCount: Int,
    val extensionName: String?,
)

internal fun UnifiedSearchState.paneState() = SearchPaneState(scrollRevision, removedFilters, panel)

internal fun UnifiedSearchState.filterState() = SearchFilterState(
    genres,
    selectedGenres,
    selectedExtensions.size,
    selectedExtensions.singleOrNull()?.let { key -> extensions.firstOrNull { it.key == key }?.name },
)

/** One presentation session, distinct media engines and one shared external allowance. */
class UnifiedSearchScreenModel : StateScreenModel<UnifiedSearchState>(UnifiedSearchState()) {
    internal val searchInput = state.map { it.input }.distinctUntilChanged()
    internal val searchPane = state.map { it.paneState() }.distinctUntilChanged()
    internal val searchFilters = state.map { it.filterState() }.distinctUntilChanged()

    internal val renderedResults = state.map(UnifiedSearchState::presentResults)
        .stateIn(
            screenModelScope,
            SharingStarted.WhileSubscribed(replayExpirationMillis = 0),
            SearchResultsPresentation(),
        )

    private val videoRegistry: ExtensionHomeRegistry = Injekt.get()
    private val mangaRegistry: MangaHomeRegistry = Injekt.get()
    private val videoHomes: ExtensionHomeServices = Injekt.get()
    private val mangaHomes: MangaHomeService = Injekt.get()
    private val videos: AnimeSourceManager = Injekt.get()
    private val mangas: MangaSourceManager = Injekt.get()
    private val visibility: DiscoverySourceService = Injekt.get()
    private val animeExtensions: AnimeExtensionManager = Injekt.get()
    private val mangaExtensions: MangaExtensionManager = Injekt.get()
    private val preferences: SourcePreferences = Injekt.get()
    private val uiPreferences: UiPreferences = Injekt.get()
    private val base: BasePreferences = Injekt.get()
    private val videoPrivacy: GetAnimeIncognitoState = Injekt.get()
    private val mangaPrivacy: GetMangaIncognitoState = Injekt.get()
    private val toVideo: NetworkToLocalAnime = Injekt.get()
    private val toManga: NetworkToLocalManga = Injekt.get()
    private val engine: SmartTitleSearch by injectLazy()
    private val novels: NovelSources = Injekt.get()
    private val novelPagers = java.util.concurrent.ConcurrentHashMap<String, NovelSearchPager>()
    private val sharedRequests = kotlinx.coroutines.sync.Semaphore(5)
    private val tv: eu.kanade.tachiyomi.data.tv.TvServices = Injekt.get()
    private val tvSearch =
        eu.kanade.tachiyomi.data.tv.TvSearchSession(tv.repository, sharedRequests)
    private val tvJobs = mutableMapOf<String, Job>()
    private val tvCursors = mutableMapOf<Long, String>()
    private val runner =
        SourceSearchRunner<String>(
            ioCoroutineScope,
            concurrency = 5,
            sharedRequests = sharedRequests,
        )
    private var debounce: Job? = null
    private var logicalQuery: String? = null
    private var logicalQueryPrivate = false
    private var restorePending = false
    private var budget = SearchRequestBudget(3)
    private val sessions = mutableMapOf<Pair<SearchMedium, Boolean>, SearchSession>()
    private var sessionScopes = emptyMap<SearchMedium, SearchCandidateScope>()
    private val assistanceJobs = mutableListOf<Job>()
    private val received = linkedMapOf<String, List<UnifiedSearchEntry>>()
    private val ranker = SearchResultRanker()
    private var ranking: Job? = null
    private var genresByCategory: Map<String?, List<UnifiedSearchGenre>> = emptyMap()
    private var revision = 0
    private var preparation: Job? = null
    private var preparedRequests: SearchRequests? = null
    private var initialFocusPending = false
    private var routesJob: Job? = null

    private fun cancelRequests(): Int {
        revision++
        preparation?.cancel()
        preparation = null
        preparedRequests = null
        debounce?.cancel()
        debounce = null
        ranking?.cancel()
        ranking = null
        runner.reset()
        novelPagers.clear()
        tvJobs.values.forEach { it.cancel() }
        tvJobs.clear()
        assistanceJobs.forEach { it.cancel() }
        assistanceJobs.clear()
        return revision
    }

    override fun onDispose() {
        routesJob?.cancel()
        cancelRequests()
        super.onDispose()
    }

    // Home owns this model before the first search. Keep the route index alive across
    // title navigation, and release it when Search actually closes.
    private fun observeRoutes() = screenModelScope.launch {
        merge(
            videoRegistry.observe().map { Unit },
            animeExtensions.installedExtensionsFlow.map { Unit },
            tv.registry.state.map { Unit },
            tv.initialized.map { Unit },
            tv.personal.changes.map { Unit },
            mangaRegistry.observe().map { Unit },
            mangaExtensions.installedExtensionsFlow.map { Unit },
            novels.observe().map { Unit },
            uiPreferences.homeCategoryOrder().changes().map { Unit },
            base.downloadedOnly().changes().map { Unit },
            // Native fallback sources can change visibility without changing any Home listing.
            preferences.disabledAnimeSources().changes().map { Unit },
            preferences.disabledMangaSources().changes().map { Unit },
            preferences.enabledLanguages().changes().map { Unit },
            preferences.showNsfwSource().changes().map { Unit },
            uiPreferences.showMangaInOtherLanguages().changes().map { Unit },
            preferences.pinnedAnimeSources().changes().map { Unit },
            preferences.pinnedMangaSources().changes().map { Unit },
        ).conflate().collectLatest { rebuildRoutes() }
    }

    init {
        screenModelScope.launch {
            merge(
                preferences.tolerantSearch().changes().map { Unit },
                preferences.onlineSearchAssistance().changes().map { Unit },
                base.incognitoMode().changes().map { Unit },
                preferences.incognitoAnimeExtensions().changes().map { Unit },
                preferences.incognitoMangaExtensions().changes().map { Unit },
            )
                .collectLatest {
                    sessions.clear()
                    refreshCommittedSearch()
                }
        }
        screenModelScope.launch {
            UnifiedSearchExploreCache.snapshots.collect {
                if (state.value.exploring) showExplore(refreshLive = false)
            }
        }
        screenModelScope.launch {
            merge(
                preferences.hideInAnimeLibraryItems().changes().map { Unit },
                preferences.hideInMangaLibraryItems().changes().map { Unit },
            )
                .collect {
                    if (state.value.exploring) showExplore(refreshLive = false) else publishCards()
                }
        }
    }

    private fun isMangaEnabled(source: CatalogueSource): Boolean {
        if (source.id.toString() in preferences.disabledMangaSources().get()) return false
        if (source.lang == "it") {
            if (source.lang !in preferences.enabledLanguages().get()) return false
        } else if (!uiPreferences.showMangaInOtherLanguages().get()) {
            return false
        }
        return preferences.showNsfwSource().get() ||
            mangaExtensions.installedExtensionsFlow.value.none { extension ->
                extension.isNsfw && extension.sources.any { it.id == source.id }
            }
    }

    private suspend fun rebuildRoutes() {
        val (videoListing, mangaListing) =
            withContext(Dispatchers.IO) {
                videoRegistry.current() to mangaRegistry.current()
            }
        val videoSources = videos.getAll().filter(visibility::isEnabled)
        val mangaSources = mangas.getCatalogueSources().filter(::isMangaEnabled)
        val videoRoutes =
            videoListing.homes
                .filter { it.search != null }
                .map { home ->
                    UnifiedSearchRoute(
                        "video:${home.key}",
                        SearchMedium.VIDEO,
                        home.id,
                        home.sourceName,
                        home.language,
                        home.homeId,
                        home.title,
                        home,
                    )
                } +
                videoSources
                    .filter { source ->
                        videoListing.homes.none {
                            it.id == source.id && it.search != null
                        }
                    }
                    .map { source ->
                        UnifiedSearchRoute(
                            "video:${source.id}",
                            SearchMedium.VIDEO,
                            source.id,
                            source.name,
                            source.lang,
                            DEFAULT_VIDEO,
                            "",
                        )
                    }
        val mangaRoutes =
            mangaListing.homes
                .filter { it.search != null }
                .map { home ->
                    UnifiedSearchRoute(
                        "manga:${home.key}",
                        SearchMedium.MANGA,
                        home.id,
                        home.sourceName,
                        home.language,
                        MangaHomeCategories.key(home.homeId),
                        home.title,
                        home,
                    )
                } +
                mangaSources
                    .filter { source ->
                        mangaListing.homes.none {
                            it.id == source.id && it.search != null
                        }
                    }
                    .map { source ->
                        UnifiedSearchRoute(
                            "manga:${source.id}",
                            SearchMedium.MANGA,
                            source.id,
                            source.name,
                            source.lang,
                            DiscoveryTab.MANGA_CATEGORY,
                            "",
                        )
                    }
        val tvRoutes =
            tv.registry.state.value.values.map { registration ->
                val source = registration.source
                UnifiedSearchRoute(
                    "tv:${source.id}",
                    SearchMedium.VIDEO,
                    source.id,
                    source.name,
                    source.language,
                    DiscoveryTab.TV_CATEGORY,
                    "TV",
                    tv = true,
                )
            }
        val novelListing = novels.observe().value
        val novelTitle =
            Injekt.get<android.app.Application>()
                .getString(eu.kanade.tachiyomi.R.string.novel_library)
        val novelRoutes =
            novelListing.sources.map { registration ->
                val source = registration.source
                UnifiedSearchRoute(
                    "novel:${source.id}:${registration.revision}",
                    SearchMedium.NOVEL,
                    source.id,
                    source.name,
                    source.lang,
                    it.lorelore.nyanime.novel.ui.NovelHome.CATEGORY,
                    novelTitle,
                    revision = registration.revision,
                )
            }
        val choices =
            HomeCategories.choices(
                videoListing.groups +
                    MangaHomeCategories.groups(mangaListing) +
                    (
                        if (novelRoutes.isEmpty()) {
                            emptyList()
                        } else {
                            listOf(
                                tachiyomi.domain.discovery.SourceHomeGroup(
                                    it.lorelore.nyanime.novel.ui.NovelHome.CATEGORY,
                                    novelTitle,
                                    emptyList(),
                                ),
                            )
                        }
                        ) +
                    (
                        if (tvRoutes.isNotEmpty()) {
                            listOf(
                                tachiyomi.domain.discovery.SourceHomeGroup(
                                    DiscoveryTab.TV_CATEGORY,
                                    "TV",
                                    emptyList(),
                                ),
                            )
                        } else {
                            emptyList()
                        }
                        ),
                uiPreferences.homeCategoryOrder().get(),
                nativeFallback = videoListing.nativeFallback,
            )
                .map { if (it.id == null) it.copy(id = DEFAULT_VIDEO) else it }
        val visibleVideoIds = videoSources.map { it.id }.toSet()
        val visibleMangaIds = mangaSources.map { it.id }.toSet()
        val extensionsBySource = buildMap {
            for (extension in animeExtensions.installedExtensionsFlow.value) {
                val option = UnifiedSearchExtension("video:${extension.pkgName}", extension.name, SearchMedium.VIDEO)
                extension.sources.filter {
                    it.id in visibleVideoIds
                }.forEach { put(SearchMedium.VIDEO to it.id, option) }
            }
            for (extension in mangaExtensions.installedExtensionsFlow.value) {
                val option = UnifiedSearchExtension("manga:${extension.pkgName}", extension.name, SearchMedium.MANGA)
                extension.sources.filter {
                    it.id in visibleMangaIds
                }.forEach { put(SearchMedium.MANGA to it.id, option) }
            }
        }
        val discoveredRoutes =
            (videoRoutes + mangaRoutes + tvRoutes + novelRoutes).map { route ->
                val extension = extensionsBySource[route.medium to route.source]?.takeUnless { route.tv }
                route.copy(extension = extension?.key)
            }.sortedBy { route ->
                val pinned =
                    when (route.medium) {
                        SearchMedium.VIDEO -> preferences.pinnedAnimeSources().get()
                        SearchMedium.MANGA -> preferences.pinnedMangaSources().get()
                        SearchMedium.NOVEL -> emptySet()
                    }
                if (route.source.toString() in pinned) 0 else 1
            }
        val previousRoutes = state.value.routes
        val routes = previousRoutes.takeIf { it == discoveredRoutes } ?: discoveredRoutes
        if (routes !== previousRoutes) {
            genresByCategory = withContext(Dispatchers.Default) {
                buildMap {
                    put(null, UnifiedSearchFilters.genres(routes))
                    routes.groupBy(UnifiedSearchRoute::category).forEach { (category, group) ->
                        put(category, UnifiedSearchFilters.genres(group))
                    }
                }
            }
        }
        val initializing =
            videoListing.loading ||
                mangaListing.loading ||
                !tv.initialized.value ||
                !novelListing.initialized
        val extensions = extensionsBySource.values.distinctBy(UnifiedSearchExtension::key)
            .sortedWith(compareBy<UnifiedSearchExtension> { it.medium }.thenBy { it.name.lowercase() })
        val selectedExtensions = if (initializing) {
            state.value.selectedExtensions
        } else {
            state.value.selectedExtensions.intersect(extensions.map(UnifiedSearchExtension::key).toSet())
        }
        val selection =
            UnifiedSearchSelection.resolve(
                state.value.category,
                state.value.selectedGenres,
                choices.map { it.id }.toSet(),
                routes,
                initializing,
                ::genresForCategory,
            )
        val changed =
            routes != state.value.routes ||
                state.value.offline != base.downloadedOnly().get() ||
                state.value.initializing != initializing ||
                state.value.category != selection.category ||
                state.value.selectedExtensions != selectedExtensions ||
                state.value.selectedGenres != selection.selected
        val scopeLost = !initializing &&
            state.value.lostSearchScope(
                selection.category,
                selectedExtensions,
                selection.selected,
            )
        mutableState.update {
            it.copy(
                initializing = initializing,
                routes = routes,
                extensions = extensions,
                selectedExtensions = selectedExtensions,
                categories = choices,
                category = selection.category,
                genres = selection.genres,
                selectedGenres = selection.selected,
                offline = base.downloadedOnly().get(),
                removedFilters =
                it.removedFilters + (it.selectedGenres.size - selection.selected.size),
            )
        }
        if (scopeLost) {
            cancelRequests()
            sessions.clear()
            received.clear()
            mutableState.update {
                it.copy(
                    query = "",
                    resultSet = UnifiedSearchResultSet.Empty,
                    progress = emptyMap(),
                    assistance = emptyMap(),
                    preparing = false,
                    panel = null,
                    scrollRevision = it.scrollRevision + 1,
                )
            }
        } else if (changed) {
            if (routes !== previousRoutes) sessions.clear()
            refreshCommittedSearch()
        } else if (state.value.exploring) {
            showExplore()
        }
    }

    private fun refreshCommittedSearch() {
        val current = state.value
        if (!current.open) return
        if (restorePending) {
            if (current.initializing) return
            val restored = if (preferences.rememberUnifiedSearch().get() && !base.incognitoMode().get()) {
                current.restoreRememberedSearch(
                    preferences.lastUnifiedSearchQuery().get(),
                    preferences.lastUnifiedSearchCategory().get(),
                    preferences.lastUnifiedSearchGenres().get(),
                    ::genresForCategory,
                    ::isPrivate,
                )
            } else {
                null
            }
            submit(restored ?: current)
            return
        }
        if (current.input.trim() == current.query) {
            submit(current)
            return
        }
        // Editing already cancelled the prior requests. A registry or privacy change must
        // discard stale results without submitting unfinished text or bypassing the debounce.
        ranking?.cancel()
        received.clear()
        mutableState.update { it.copy(resultSet = UnifiedSearchResultSet.Empty, progress = emptyMap()) }
    }

    fun open() {
        if (state.value.open) return
        initialFocusPending = true
        logicalQuery = null
        logicalQueryPrivate = false
        restorePending = preferences.rememberUnifiedSearch().get() && !base.incognitoMode().get()
        mutableState.update { it.copy(open = true) }
        routesJob = observeRoutes()
    }

    internal fun takeInitialFocus(): Boolean {
        val request = initialFocusPending
        initialFocusPending = false
        return request
    }

    fun close() {
        if (!state.value.open) return
        routesJob?.cancel()
        routesJob = null
        cancelRequests()
        logicalQuery = null
        sessions.clear()
        sessionScopes = emptyMap()
        received.clear()
        tvCursors.clear()
        genresByCategory = emptyMap()
        initialFocusPending = false
        restorePending = false
        if (
            preferences.rememberUnifiedSearch().get() &&
            !base.incognitoMode().get() &&
            !logicalQueryPrivate &&
            state.value.canRememberQuery(::isPrivate)
        ) {
            preferences.lastUnifiedSearchQuery().set(state.value.query)
            preferences.lastUnifiedSearchCategory().set(state.value.category.orEmpty())
            preferences.lastUnifiedSearchGenres().set(state.value.selectedGenres)
        } else {
            preferences.lastUnifiedSearchQuery().delete()
            preferences.lastUnifiedSearchCategory().delete()
            preferences.lastUnifiedSearchGenres().delete()
        }
        mutableState.update {
            UnifiedSearchState(scrollRevision = it.scrollRevision, removedFilters = it.removedFilters)
        }
    }

    fun edit(value: String) {
        val input = value.take(256)
        val current = state.value
        if (!current.open || input == current.input) return
        restorePending = false
        if (input.trim() == current.input.trim()) {
            mutableState.update { it.copy(input = input) }
            return
        }
        cancelRequests()
        mutableState.update {
            it.copy(input = input, preparing = false, progress = emptyMap(), assistance = emptyMap())
        }
        if (preferences.liveUnifiedSearch().get()) {
            debounce = screenModelScope.launch {
                delay(350)
                submit()
            }
        }
    }

    fun selectCategory(category: String?) {
        val valid = category?.takeIf { key -> state.value.categories.any { it.id == key } }
        if (valid == state.value.category && state.value.input.trim() == state.value.query) return
        val genres = genresForCategory(valid)
        val kept = state.value.selectedGenres.intersect(genres.map { it.key }.toSet())
        mutableState.update {
            it.copy(
                category = valid,
                genres = genres,
                selectedGenres = kept,
                removedFilters = it.removedFilters + (it.selectedGenres.size - kept.size),
            )
        }
        submit()
    }

    fun toggleGenre(key: String) {
        if (state.value.genres.none { it.key == key }) return
        mutableState.update {
            it.copy(
                selectedGenres =
                if (key in it.selectedGenres) {
                    it.selectedGenres - key
                } else {
                    it.selectedGenres + key
                },
            )
        }
        submit()
    }

    private fun genresForCategory(category: String?) = genresByCategory[category].orEmpty()

    fun clearGenres() {
        mutableState.update { it.copy(selectedGenres = emptySet()) }
        submit()
    }

    /** A filter sheet submits a single request set, even after several selections. */
    internal fun applyFilters(genres: Set<String>, extensions: Set<String>) {
        val current = state.value
        if (
            !current.open ||
            genres.any { key -> current.genres.none { it.key == key } } ||
            extensions.any { key -> current.extensions.none { it.key == key } }
        ) {
            return
        }
        if (
            genres == current.selectedGenres &&
            extensions == current.selectedExtensions &&
            current.input.trim() == current.query
        ) {
            showPanel(null)
            return
        }
        submit(current.copy(selectedGenres = genres, selectedExtensions = extensions, panel = null))
    }

    fun clearExtensions() {
        if (state.value.selectedExtensions.isEmpty()) return
        mutableState.update { it.copy(selectedExtensions = emptySet()) }
        submit()
    }

    fun showPanel(panel: UnifiedSearchPanel?) {
        mutableState.update { it.copy(panel = panel) }
    }

    fun toggleExact() {
        mutableState.update { it.copy(exact = !it.exact) }
        submit()
    }

    fun useSuggestion(value: String) {
        mutableState.update { it.copy(input = value, exact = false) }
        submit()
    }

    fun showOtherResults() {
        mutableState.update { it.copy(includeOtherResults = true) }
    }

    /** A late confident answer must not remove broad results the user has started reading. */
    fun preserveBroadResults() {
        if (state.value.broadResultsVisible) {
            showOtherResults()
        }
    }

    internal fun onResultsViewportChanged(nearEnd: Boolean, reading: Boolean) {
        if (reading) preserveBroadResults()
        if (nearEnd && !state.value.results.narrowed) loadMore()
    }

    fun submit() = submit(state.value)

    private fun submit(snapshot: UnifiedSearchState) {
        if (!snapshot.open) return
        restorePending = false
        val ticket = cancelRequests()
        val query = snapshot.input.trim()
        if (logicalQuery != query) {
            logicalQuery = query
            logicalQueryPrivate = false
            budget = SearchRequestBudget(3)
            sessions.clear()
        }
        // A privacy or filter change must not send a previously private query to optional assistance.
        logicalQueryPrivate = logicalQueryPrivate || base.incognitoMode().get()
        received.clear()
        val current = snapshot.copy(
            query = query,
            preparing = !snapshot.initializing &&
                !snapshot.offline &&
                (query.isNotBlank() || snapshot.selectedGenres.isNotEmpty()),
            resultSet = UnifiedSearchResultSet.Empty,
            includeOtherResults = false,
            progress = emptyMap(),
            assistance = emptyMap(),
            scrollRevision = snapshot.scrollRevision + 1,
        )
        mutableState.value = current
        if (current.exploring || current.offline) {
            showExplore()
            return
        }
        if (current.initializing) return
        val previouslyPrivate = logicalQueryPrivate
        preparation = screenModelScope.launch {
            val requests = withContext(Dispatchers.Default) {
                SearchRequests.prepare(current, previouslyPrivate, ::isPrivate)
            }
            if (ticket != revision || !state.value.open) return@launch
            logicalQueryPrivate = requests.privateQuery
            preparedRequests = requests
            startSearch(current, requests, ticket)
        }
    }

    private fun startSearch(current: UnifiedSearchState, requests: SearchRequests, assistanceTicket: Int) {
        val query = current.query
        val eligible = requests.routes
        if (sessionScopes != requests.scopes) {
            sessions.clear()
            sessionScopes = requests.scopes
        }
        requests.scopes.forEach { (medium, scope) ->
            val session = sessions.getOrPut(medium to current.exact) {
                engine.scopedSession(query, current.exact, budget, scope)
            }
            assistanceJobs += screenModelScope.launch {
                session.assistance.collect { assistance ->
                    if (
                        assistanceTicket == revision &&
                        state.value.query == query &&
                        state.value.exact == current.exact
                    ) {
                        mutableState.update {
                            it.copy(assistance = it.assistance + (medium to assistance))
                        }
                    }
                }
            }
        }
        mutableState.update {
            it.copy(
                preparing = false,
                progress =
                eligible.associate { route ->
                    route.key to UnifiedSearchProgress(loading = true)
                },
            )
        }
        eligible.filterNot { it.tv }.forEach { fetch(it, 1, current, requests) }
        tvCursors.clear()
        fetchTv(current, eligible.filter { it.tv }, append = false)
    }

    fun loadMore() = continueSearch(retry = false)

    fun retryFailures() = continueSearch(retry = true)

    private fun continueSearch(retry: Boolean) {
        val current = state.value
        val requests = preparedRequests
        val routes = current.followUpRoutes(requests?.routes, retry)
        if (routes.isEmpty()) return
        val keys = routes.mapTo(hashSetOf(), UnifiedSearchRoute::key)
        mutableState.update { state ->
            state.copy(
                progress = state.progress.mapValues { (key, progress) ->
                    if (key in keys) progress.copy(loading = true, error = null) else progress
                },
            )
        }
        fetchTv(current, routes.filter(UnifiedSearchRoute::tv), append = true)
        if (requests != null) {
            routes.filterNot(UnifiedSearchRoute::tv).forEach { route ->
                fetch(route, current.progress.getValue(route.key).nextPage, current, requests)
            }
        }
    }

    private fun fetchTv(
        snapshot: UnifiedSearchState,
        routes: List<UnifiedSearchRoute>,
        append: Boolean,
    ) {
        if (!snapshot.open || snapshot.offline || routes.isEmpty()) return
        val ticket = revision
        val requests = routes.associate { route ->
            val selection =
                tv.personal.read().sources[route.source.toString()]
                    ?: eu.kanade.tachiyomi.data.tv.TvSelection(
                        tv.registry.state.value[route.source]?.source?.capabilities?.initialCountry,
                    )
            route.source to
                nyanime.tv.api.TvCatalogueRequest(
                    selection.country,
                    selection.language,
                    selection.category,
                    cursor = if (append) tvCursors[route.source] else null,
                )
        }
        val key = routes.joinToString { it.key }
        tvJobs.remove(key)?.cancel()
        tvJobs[key] = screenModelScope.launch {
            tvSearch.search(snapshot.query, requests, tv.adultContent.value).collect { pages ->
                if (ticket != revision || !state.value.open) return@collect
                pages.forEach { (id, page) ->
                    val route = routes.firstOrNull { it.source == id } ?: return@forEach
                    val previous = if (append) received[route.key].orEmpty() else emptyList()
                    received[route.key] =
                        (previous + page.channels.map(UnifiedSearchEntry::live)).distinctBy {
                            it.key
                        }
                    val cursor = page.nextCursor?.takeIf { it != requests[id]?.cursor }
                    if (!page.error) {
                        if (cursor == null) tvCursors.remove(id) else tvCursors[id] = cursor
                    }
                    mutableState.update {
                        it.copy(
                            progress =
                            it.progress +
                                (
                                    route.key to
                                        UnifiedSearchProgress(
                                            loading = page.loading,
                                            more = cursor != null,
                                            error = if (page.error) "TV" else null,
                                        )
                                    ),
                        )
                    }
                }
                if (state.value.exploring) {
                    showExplore(refreshLive = false)
                } else {
                    publishCards()
                }
            }
        }
    }

    private fun isPrivate(medium: SearchMedium, source: Long) =
        when (medium) {
            SearchMedium.VIDEO -> videoPrivacy.await(source)
            SearchMedium.MANGA -> mangaPrivacy.await(source)
            SearchMedium.NOVEL -> base.incognitoMode().get()
        }

    private fun exploreVisibility() = ExploreVisibility(
        incognito = base.incognitoMode().get(),
        privateAnimePackages = preferences.incognitoAnimeExtensions().get(),
        privateMangaPackages = preferences.incognitoMangaExtensions().get(),
        hideAnimeFavorites = preferences.hideInAnimeLibraryItems().get(),
        hideMangaFavorites = preferences.hideInMangaLibraryItems().get(),
        showAdult = preferences.showNsfwSource().get(),
    )

    private fun showExplore(refreshLive: Boolean = true) {
        val current = state.value
        if (!current.open || restorePending || current.input.trim() != current.query) return
        if (!current.exploring || current.offline) {
            if (current.offline) {
                ranking?.cancel()
                mutableState.update {
                    it.copy(resultSet = UnifiedSearchResultSet.Empty)
                }
            }
            return
        }
        val ticket = revision
        val policy = exploreVisibility()
        if (policy.incognito) {
            ranking?.cancel()
            mutableState.update { it.copy(resultSet = UnifiedSearchResultSet.Empty, progress = emptyMap()) }
            return
        }
        val installedAnime = animeExtensions.installedExtensionsFlow.value
        val installedManga = mangaExtensions.installedExtensionsFlow.value
        val cached = UnifiedSearchExploreCache.snapshots.value
        val liveRoutes = current.scopedRoutes.filter { it.tv }
        val liveEntries = liveRoutes.flatMap { received[it.key].orEmpty() }
        ranking?.cancel()
        ranking = screenModelScope.launch {
            val resultSet = withContext(Dispatchers.Default) {
                val sources = current.scopedRoutes.asSequence().filterNot(UnifiedSearchRoute::tv)
                    .filter { route ->
                        when (route.medium) {
                            SearchMedium.VIDEO -> installedAnime.firstOrNull { extension ->
                                extension.sources.any { it.id == route.source }
                            }?.let { policy.allowsSource(route.medium, it.pkgName, it.isNsfw) } == true
                            SearchMedium.MANGA -> installedManga.firstOrNull { extension ->
                                extension.sources.any { it.id == route.source }
                            }?.let { policy.allowsSource(route.medium, it.pkgName, it.isNsfw) } == true
                            SearchMedium.NOVEL -> true
                        }
                    }
                    .map { it.medium to it.source }
                    .toSet()
                val public = publicExploreEntries(cached, sources, current.category, policy::allows)
                val live = liveEntries.filter { policy.showAdult || it.tvChannel?.adult != true }
                val cards = UnifiedSearchCards.merge(public + live, if (refreshLive) emptyList() else current.cards)
                UnifiedSearchResultSet.prepare(cards, current.resultSet)
            }
            val latest = state.value
            if (ticket == revision &&
                latest.open &&
                latest.exploring &&
                !latest.offline &&
                !base.downloadedOnly().get() &&
                policy == exploreVisibility() &&
                installedAnime === animeExtensions.installedExtensionsFlow.value &&
                installedManga === mangaExtensions.installedExtensionsFlow.value
            ) {
                mutableState.update { it.copy(resultSet = resultSet) }
            }
        }
        if (refreshLive && liveRoutes.isNotEmpty()) {
            fetchTv(current, liveRoutes, append = false)
        }
    }

    private fun publishCards() {
        val requests = preparedRequests ?: return
        ranking?.cancel()
        val ticket = revision
        val snapshot = state.value
        val routeEntries = received.toMap()
        val hideAnime = preferences.hideInAnimeLibraryItems().get()
        val hideManga = preferences.hideInMangaLibraryItems().get()
        ranking = screenModelScope.launch {
            val resultSet =
                withContext(Dispatchers.Default) {
                    val entries = snapshot.scopedRoutes.flatMap { routeEntries[it.key].orEmpty() }.filter { entry ->
                        when (entry.medium) {
                            SearchMedium.VIDEO -> !hideAnime || entry.anime?.favorite != true
                            SearchMedium.MANGA -> !hideManga || entry.manga?.favorite != true
                            SearchMedium.NOVEL -> true
                        }
                    }
                    val filtered = entries.mapNotNull(requests::restrictToScope)
                    val cards = UnifiedSearchCards.ranked(
                        snapshot.query,
                        UnifiedSearchCards.merge(filtered, snapshot.cards),
                        filtered,
                        ranker,
                    )
                    UnifiedSearchResultSet.prepare(cards, snapshot.resultSet)
                }
            if (ticket == revision && state.value.open && !state.value.exploring) {
                mutableState.update { it.copy(resultSet = resultSet) }
            }
        }
    }

    private fun fetch(
        route: UnifiedSearchRoute,
        page: Int,
        snapshot: UnifiedSearchState,
        requests: SearchRequests,
    ) {
        val ticket = revision
        val session = sessions.getValue(route.medium to snapshot.exact)
        runner.submit(
            route.key,
            fetch = {
                val adapter = adapter(route, requests)
                if (snapshot.query.isBlank()) {
                    adapter.fetch(page, "")
                } else {
                    session.search(adapter, page)
                }
            },
        ) { result ->
            screenModelScope.launch {
                if (ticket != revision || !state.value.open) return@launch
                val progress = state.value.progress[route.key] ?: return@launch
                result.fold(
                    onSuccess = { response ->
                        val previous = if (page == 1) emptyList() else received[route.key].orEmpty()
                        received[route.key] = previous + response.items
                        publishCards()
                        mutableState.update {
                            it.copy(
                                progress =
                                it.progress +
                                    (
                                        route.key to
                                            UnifiedSearchProgress(
                                                nextPage = page + 1,
                                                more = response.hasNextPage,
                                            )
                                        ),
                            )
                        }
                    },
                    onFailure = { error ->
                        mutableState.update {
                            it.copy(
                                progress =
                                it.progress +
                                    (
                                        route.key to
                                            progress.copy(
                                                loading = false,
                                                error = error.message ?: error.javaClass.simpleName,
                                            )
                                        ),
                            )
                        }
                    },
                )
            }
        }
    }

    private fun adapter(
        route: UnifiedSearchRoute,
        requests: SearchRequests,
    ) =
        object : ExtensionSearchAdapter<UnifiedSearchEntry> {
            private val request = requests.byRoute.getValue(route.key)
            override val key = route.key + ":" + requests.controls + ":" + route.home?.revision.orEmpty()

            override fun identity(item: UnifiedSearchEntry) = item.key

            override fun title(item: UnifiedSearchEntry) =
                runtimeSearchTitle(
                    item.source,
                    item.url,
                    item.title,
                    item.medium,
                    item.aliases,
                )

            override suspend fun fetch(page: Int, query: String): SearchPage<UnifiedSearchEntry> {
                val response = fetchSource(page, query)
                if (requests.privateQuery) return response
                val titles = engine.withKnownAliases(response.items.map(::title))
                return response.copy(
                    items =
                    response.items.zip(titles) { entry, known ->
                        entry.copy(aliases = mergeSearchAliases(entry.aliases, known.aliases))
                    },
                )
            }

            private suspend fun fetchSource(
                page: Int,
                query: String,
            ): SearchPage<UnifiedSearchEntry> {
                if (base.downloadedOnly().get() || route !in state.value.routes) {
                    throw IOException("Source unavailable")
                }
                if (route.medium == SearchMedium.NOVEL) {
                    val pager =
                        novelPagers.getOrPut(route.key) {
                            it.lorelore.nyanime.novel.source.NovelSearchPager(novels::resolve)
                        }
                    val response = pager.fetch(route.source, route.revision, query, page)
                    return SearchPage(
                        response.items.map {
                            UnifiedSearchEntry.novel(
                                route.source,
                                it,
                                route.category,
                                route.categoryTitle,
                            )
                        },
                        response.nextCursor != null,
                    )
                }
                if (route.home != null) {
                    if (route.medium == SearchMedium.VIDEO) {
                        val access = videoRegistry.access(route.home.key)
                        val value =
                            videoHomes
                                .forHome(route.home.key)
                                .repository
                                .observe(
                                    access,
                                    request.copy(page = page, query = query),
                                    refresh = true,
                                )
                                .first { !it.loading }
                        value.error?.let { throw IOException(it) }
                        val data = value.data ?: throw IOException("No search response")
                        return SearchPage(
                            data.items.map {
                                UnifiedSearchEntry.video(
                                    it,
                                    route.category,
                                    route.categoryTitle,
                                )
                            },
                            data.hasNextPage,
                        )
                    }
                    val response =
                        mangaHomes.fetch(route.home.key, request.copy(page = page, query = query))
                    return SearchPage(
                        response.items.map {
                            UnifiedSearchEntry.manga(
                                it,
                                route.category,
                                route.categoryTitle,
                            )
                        },
                        response.hasNextPage,
                    )
                }
                if (route.medium == SearchMedium.VIDEO) {
                    val source = videos.get(route.source) ?: throw IOException("Source unavailable")
                    if (!visibility.isEnabled(source)) throw IOException("Source unavailable")
                    val response = source.layerSearch(page, query, source.layerFilters())
                    return SearchPage(
                        response.animes.map { remote ->
                            val local = toVideo.await(remote.toDomainAnime(source.id))
                            val anime =
                                local.copy(
                                    thumbnailUrl =
                                    remote.thumbnail_url?.takeIf(String::isNotBlank)
                                        ?: local.thumbnailUrl,
                                )
                            val hints = SourceTrackingHints.from(remote)
                            val ids = buildMap {
                                hints?.anilistId?.let { put("anilist", it) }
                                hints?.malId?.let { put("myanimelist", it) }
                            }
                            val entry =
                                UnifiedSearchEntry.video(anime, route.category, route.categoryTitle)
                            entry.copy(
                                aliases =
                                mergeSearchAliases(entry.aliases, searchAliases(remote.memo)),
                                catalogIds = entry.catalogIds + ids,
                            )
                        },
                        response.hasNextPage,
                    )
                }
                val source =
                    mangas.get(route.source) as? CatalogueSource
                        ?: throw IOException("Source unavailable")
                if (!isMangaEnabled(source)) throw IOException("Source unavailable")
                val response = source.layerSearch(page, query, source.layerFilters())
                return SearchPage(
                    response.mangas.map { remote ->
                        val hints = SourceTrackingHints.from(remote)
                        val ids = buildMap {
                            hints?.anilistId?.let {
                                put(
                                    "anilist",
                                    it,
                                )
                            }
                            hints?.malId?.let {
                                put(
                                    "myanimelist",
                                    it,
                                )
                            }
                            hints?.mangaUpdatesId?.let {
                                put(
                                    "mangaupdates",
                                    it,
                                )
                            }
                        }
                        val local = toManga.await(remote.toDomainManga(source.id))
                        val manga =
                            local.copy(
                                thumbnailUrl =
                                remote.thumbnail_url?.takeIf(String::isNotBlank)
                                    ?: local.thumbnailUrl,
                            )
                        val item =
                            MangaHomeItem(
                                manga,
                                MangaHomePresentation(catalogIds = ids),
                                remote.title,
                            )
                        UnifiedSearchEntry.manga(
                            item,
                            route.category,
                            route.categoryTitle,
                        )
                            .copy(aliases = remote.searchTitle(source.id).aliases)
                    },
                    response.hasNextPage,
                )
            }
        }

    companion object {
        const val DEFAULT_VIDEO = "nyanime:catalog-video"
    }
}
