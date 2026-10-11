package eu.kanade.tachiyomi.ui.discovery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.navigation.rememberScreenModel
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.discovery.LocalHomeItem
import eu.kanade.tachiyomi.data.discovery.MangaHomeCategories
import eu.kanade.tachiyomi.ui.discovery.manga.MangaHomeScreenModel
import eu.kanade.tachiyomi.ui.discovery.manga.archiveDestination
import eu.kanade.tachiyomi.ui.discovery.manga.canBrowse
import eu.kanade.tachiyomi.ui.updates.hasNewLibraryUpdateNotice
import eu.kanade.tachiyomi.ui.updates.inboxKey
import eu.kanade.tachiyomi.ui.updates.markLibraryUpdateNoticesSeen
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import tachiyomi.domain.discovery.CatalogFeed
import tachiyomi.domain.discovery.SourceHomeGroup
import tachiyomi.domain.discovery.SourceHomeGroupAccess
import tachiyomi.domain.discovery.SourceHomeRequest
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Page identity changes independently of the single, persistent Home header. */
internal sealed interface DiscoveryHomePage {
    val key: String

    data object Initializing : DiscoveryHomePage {
        override val key = "initializing"
    }

    data object Empty : DiscoveryHomePage {
        override val key = "empty"
    }

    data object Novel : DiscoveryHomePage {
        override val key = "novel"
    }

    data class Catalog(val model: DiscoveryScreenModel) : DiscoveryHomePage {
        override val key = "catalog"
    }

    data class Source(val homeKey: String, val model: SourceHomeScreenModel) : DiscoveryHomePage {
        override val key = "source:$homeKey"
    }

    data class Manga(
        val model: MangaHomeScreenModel,
        val homeId: String = MangaHomeCategories.DEFAULT_HOME,
    ) : DiscoveryHomePage {
        override val key = "manga:$homeId"
    }

    data class Tv(val model: eu.kanade.tachiyomi.ui.tv.TvHomeModel) : DiscoveryHomePage {
        override val key = "tv"
    }

    data class News(val model: eu.kanade.tachiyomi.ui.news.NewsScreenModel) : DiscoveryHomePage {
        override val key = "news"
    }
}

@Composable
internal fun DiscoveryTab.rememberHomePage(
    homeKey: String?,
    manga: Boolean,
    initializing: Boolean,
    news: Boolean = false,
    mangaHomeId: String = MangaHomeCategories.DEFAULT_HOME,
    tv: Boolean = false,
    empty: Boolean = false,
    novel: Boolean = false,
): DiscoveryHomePage =
    when {
        empty -> DiscoveryHomePage.Empty
        novel -> DiscoveryHomePage.Novel
        tv ->
            DiscoveryHomePage.Tv(
                rememberScreenModel(tag = "live-tv") {
                    val services = Injekt.get<eu.kanade.tachiyomi.data.tv.TvServices>()
                    eu.kanade.tachiyomi.ui.tv.TvHomeModel(
                        services.repository,
                        services.adultContent,
                    )
                },
            )
        news ->
            DiscoveryHomePage.News(
                requireNotNull(eu.kanade.tachiyomi.ui.news.LocalNewsModel.current),
            )
        manga ->
            DiscoveryHomePage.Manga(
                rememberScreenModel(tag = "reading:$mangaHomeId") {
                    MangaHomeScreenModel(mangaHomeId)
                },
                mangaHomeId,
            )
        initializing -> DiscoveryHomePage.Initializing
        homeKey != null ->
            DiscoveryHomePage.Source(
                homeKey,
                rememberScreenModel(tag = homeKey) {
                    SourceHomeScreenModel(homeKey)
                },
            )
        else -> DiscoveryHomePage.Catalog(rememberScreenModel { DiscoveryScreenModel() })
    }

internal data class DiscoveryHeaderState(
    val onSearch: (() -> Unit)? = null,
    val onRefresh: () -> Unit = {},
    val onUpdates: (() -> Unit)? = null,
    val hasUpdates: Boolean = false,
    val artworkRefreshKey: Int = 0,
)

private data class VideoHeaderInput(
    val access: SourceHomeGroupAccess,
    val artworkRefreshKey: Int,
    val updates: List<LocalHomeItem>?,
)

/** Feed, artwork and cooldown events outside the selected projection cannot recompose the toolbar. */
@Composable
private fun <T, R> StateFlow<T>.headerValue(project: (T) -> R): R {
    val input = remember(this, project) { map(project).distinctUntilChanged() }
    val initial = remember(input) { project(value) }
    val result by input.collectAsStateWithLifecycle(initialValue = initial)
    return result
}

/** Derived directly from the selected model; no child registers transient header callbacks. */
@Composable
internal fun DiscoveryHomePage.headerState(homes: List<SourceHomeGroup>): DiscoveryHeaderState {
    val navigator = LocalNavigator.currentOrThrow
    val preference =
        remember(this is DiscoveryHomePage.Manga) {
            val preferences = Injekt.get<UiPreferences>()
            if (this is DiscoveryHomePage.Manga) {
                preferences.lastSeenMangaUpdateNotice()
            } else {
                preferences.lastSeenAnimeUpdateNotice()
            }
        }
    val seenAt by preference.changes().collectAsState(initial = preference.get())
    var updateKeys: Set<String> = emptySet()
    val header =
        when (this) {
            DiscoveryHomePage.Novel ->
                return DiscoveryHeaderState(
                    onRefresh = {
                        it.lorelore.nyanime.novel.ui.NovelHome.refreshRequests.tryEmit(Unit)
                    },
                )
            is DiscoveryHomePage.Tv ->
                return DiscoveryHeaderState(onRefresh = { model.refresh(true) })
            is DiscoveryHomePage.News ->
                return DiscoveryHeaderState(onRefresh = { model.refresh(true) })
            DiscoveryHomePage.Initializing,
            DiscoveryHomePage.Empty,
            -> DiscoveryHeaderState()
            is DiscoveryHomePage.Catalog -> {
                val updates = model.state.headerValue { it.updates.data }
                updateKeys = remember(updates) { updates.orEmpty().mapNotNull { it.updateKey }.toSet() }
                DiscoveryHeaderState(
                    onSearch = { navigator.push(CatalogListScreen(CatalogFeed.SEARCH)) },
                    onRefresh = model::refresh,
                )
            }
            is DiscoveryHomePage.Source -> {
                val state = model.state.headerValue {
                    VideoHeaderInput(it.access, it.artworkRefreshKey, it.updates.data)
                }
                // The registry already validated the category; its actions need not disappear
                // during model startup.
                val group = state.access.group ?: homes.firstOrNull { it.id == homeKey }
                val title = stringResource(R.string.home_search_category, group?.title.orEmpty())
                updateKeys = remember(state.updates) { state.updates.orEmpty().mapNotNull { it.updateKey }.toSet() }
                DiscoveryHeaderState(
                    onSearch =
                    if (!state.access.offline && group?.searchable == true) {
                        {
                            navigator.push(
                                SourceHomeListScreen(
                                    homeKey,
                                    SourceHomeRequest.SEARCH,
                                    title,
                                    providerKey = state.access.selectedProviderKey,
                                ),
                            )
                        }
                    } else {
                        null
                    },
                    onRefresh = model::refresh,
                    artworkRefreshKey = state.artworkRefreshKey,
                )
            }
            is DiscoveryHomePage.Manga -> {
                val (canBrowse, updates) = model.state.headerValue { it.canBrowse to it.updates }
                updateKeys = remember(updates) { updates.map { it.inboxKey() }.toSet() }
                DiscoveryHeaderState(
                    onSearch = if (canBrowse) {
                        { model.state.value.archiveDestination(homeId)?.let(navigator::push) }
                    } else {
                        null
                    },
                    onRefresh = model::refresh,
                )
            }
        }
    return header.copy(
        hasUpdates = hasNewLibraryUpdateNotice(updateKeys, seenAt),
        onUpdates = {
            markLibraryUpdateNoticesSeen(preference, updateKeys)
            DiscoveryTab.revealUpdates(key)
        },
    )
}
