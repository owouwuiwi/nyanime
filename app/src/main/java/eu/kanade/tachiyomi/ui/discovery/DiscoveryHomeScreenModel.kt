package eu.kanade.tachiyomi.ui.discovery

import android.app.Application
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.discovery.HomeCategories
import eu.kanade.presentation.navigation.StateScreenModel
import eu.kanade.presentation.navigation.screenModelScope
import eu.kanade.tachiyomi.data.discovery.ExtensionHomeRegistry
import eu.kanade.tachiyomi.data.discovery.MangaHomeRegistry
import eu.kanade.tachiyomi.data.discovery.MangaHomeCategories
import eu.kanade.tachiyomi.data.tv.TvServices
import eu.kanade.tachiyomi.data.news.NewsExtension
import it.lorelore.nyanime.novel.source.NovelSources
import it.lorelore.nyanime.novel.ui.NovelHome
import it.lorelore.nyanime.presentation.main.HomeCategory
import it.lorelore.nyanime.novel.NovelStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tachiyomi.domain.discovery.SourceHomeGroup
import tachiyomi.domain.discovery.HomeSourceBrandMark
import tachiyomi.domain.discovery.SourceHomeListing
import tachiyomi.domain.discovery.singleExtensionHomeBrand
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

internal data class SupplementalHomeTitles(val news: String, val tv: String, val novel: String)

internal data class HomeNavigationState(
    val availability: DiscoveryHomeAvailability = DiscoveryHomeAvailability(),
    val homes: List<SourceHomeGroup> = emptyList(),
    val choices: List<HomeCategory> = emptyList(),
    val categoryBranding: Map<String?, HomeSourceBrandMark> = emptyMap(),
    val hasNews: Boolean = false,
    val hasTv: Boolean = false,
    val hasNovels: Boolean = false,
    val loading: Boolean = true,
)

/** Observes installed source capabilities only; it never loads the optional Home or its remote feeds. */
class DiscoveryHomeScreenModel(
    registry: ExtensionHomeRegistry = Injekt.get(),
    mangaRegistry: MangaHomeRegistry = Injekt.get(),
) : StateScreenModel<DiscoveryHomeAvailability>(DiscoveryHomeAvailability()) {
    val mangaListing = mangaRegistry.observe()
        .stateIn(screenModelScope, SharingStarted.Eagerly, SourceHomeListing())
    private val mutableLocalNovels = MutableStateFlow<Boolean?>(null)
    val localNovels = mutableLocalNovels.asStateFlow()

    private val categoryOrder by lazy { Injekt.get<UiPreferences>().homeCategoryOrder() }
    private val selectedCategory by lazy { Injekt.get<UiPreferences>().selectedHomeCategory() }
    private var navigationInputs: Pair<Flow<List<NewsExtension>>, SupplementalHomeTitles>? = null
    private var navigationState: StateFlow<HomeNavigationState>? = null
    private var navigationObserver: kotlinx.coroutines.Job? = null

    internal fun navigation(
        news: Flow<List<NewsExtension>>,
        titles: SupplementalHomeTitles,
    ): StateFlow<HomeNavigationState> {
        val inputs = news to titles
        if (inputs == navigationInputs) navigationState?.let { return it }

        val tv = Injekt.get<TvServices>()
        val novelSources = Injekt.get<NovelSources>()
        val supplemental = combine(
            news.map { entries -> entries.any { it.source != null } }.distinctUntilChanged(),
            tv.registry.state.map { it.isNotEmpty() }.distinctUntilChanged(),
            tv.initialized,
            localNovels,
            novelSources.available(),
        ) { hasNews, hasTv, tvReady, local, remoteNovels ->
            HomeNavigationState(
                hasNews = hasNews,
                hasTv = hasTv,
                hasNovels = local == true || remoteNovels,
                loading = !tvReady || local == null,
            )
        }
        navigationObserver?.cancel()
        val result = MutableStateFlow(navigationState?.value ?: HomeNavigationState())
        navigationInputs = inputs
        val view = result.asStateFlow()
        navigationState = view
        navigationObserver = screenModelScope.launch {
            combine(state, mangaListing, supplemental, categoryOrder.changes()) { anime, manga, features, order ->
                val homes = buildList {
                    addAll(anime.homes)
                    addAll(MangaHomeCategories.groups(manga))
                    if (features.hasNews) add(SourceHomeGroup(DiscoveryTab.NEWS_CATEGORY, titles.news, emptyList()))
                    if (features.hasTv) add(SourceHomeGroup(DiscoveryTab.TV_CATEGORY, titles.tv, emptyList()))
                    if (features.hasNovels) add(SourceHomeGroup(NovelHome.CATEGORY, titles.novel, emptyList()))
                }
                val branding = buildMap<String?, HomeSourceBrandMark> {
                    for (home in homes) {
                        val providers = home.providers.map { it.branding }
                        val browseOnly = if (home.id == MangaHomeCategories.DEFAULT_CATEGORY) {
                            manga.browseSources.map { it.branding }
                        } else {
                            emptyList()
                        }
                        singleExtensionHomeBrand(providers + browseOnly)?.let { put(home.id, it) }
                    }
                    if (anime.nativeFallback) {
                        singleExtensionHomeBrand(anime.browseSources.map { it.branding })?.let { put(null, it) }
                    }
                }
                features.copy(
                    availability = anime,
                    homes = homes,
                    choices = HomeCategories.choices(homes, order, anime.nativeFallback),
                    categoryBranding = branding,
                    loading = anime.loading || manga.loading || features.loading,
                )
            }.flowOn(Dispatchers.Default).collect { result.value = it }
        }
        return view
    }

    internal fun prioritizeCategory(category: HomeCategory) {
        categoryOrder.set(HomeCategories.moveFirst(categoryOrder.get(), category))
    }

    internal fun restoreCategory(): String? = selectedCategory.get().takeIf(String::isNotBlank)

    internal fun rememberCategory(id: String?) {
        if (id == null) selectedCategory.delete() else selectedCategory.set(id)
    }

    init {
        screenModelScope.launch {
            registry.observe()
                .map { DiscoveryHomeAvailability.from(it) }
                .distinctUntilChanged()
                .collect { mutableState.value = it }
        }
        screenModelScope.launch(Dispatchers.IO) {
            val context = Injekt.get<Application>()
            val database = context.getDatabasePath(NovelStore.DATABASE_NAME)
            val store = NovelStore.shared(context)
            val downloadedOnly = Injekt.get<BasePreferences>().downloadedOnly()
            var previousScope: Boolean? = null
            combine(store.changes, downloadedOnly.changes()) { _, localFilesOnly -> localFilesOnly }
                .collectLatest { localFilesOnly ->
                    if (previousScope != localFilesOnly) {
                        previousScope = localFilesOnly
                        mutableLocalNovels.value = null
                    }
                    try {
                        mutableLocalNovels.value = database.isFile &&
                            store.page(size = 1, localFilesOnly = localFilesOnly).total > 0
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        if (mutableLocalNovels.value == null) mutableLocalNovels.value = false
                    }
                }
        }
    }
}
