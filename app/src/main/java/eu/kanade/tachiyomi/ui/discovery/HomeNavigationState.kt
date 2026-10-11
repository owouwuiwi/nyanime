package eu.kanade.tachiyomi.ui.discovery

import eu.kanade.presentation.discovery.HomeCategories
import eu.kanade.tachiyomi.data.discovery.MangaHomeCategories
import it.lorelore.nyanime.novel.ui.NovelHome
import it.lorelore.nyanime.presentation.main.HomeCategory
import tachiyomi.domain.discovery.HomeSourceBrandMark
import tachiyomi.domain.discovery.SourceHomeGroup
import tachiyomi.domain.discovery.SourceHomeListing
import tachiyomi.domain.discovery.singleExtensionHomeBrand

internal data class SupplementalHomeTitles(val news: String, val tv: String, val novel: String)

internal data class SupplementalHomes(
    val hasNews: Boolean = false,
    val hasTv: Boolean = false,
    val hasNovels: Boolean = false,
    val loading: Boolean = true,
)

/** A single snapshot for the persistent header and the page below it. */
internal data class HomeNavigationState(
    val homes: List<SourceHomeGroup> = emptyList(),
    val choices: List<HomeCategory> = emptyList(),
    val categoryBranding: Map<String?, HomeSourceBrandMark> = emptyMap(),
    val supplemental: SupplementalHomes = SupplementalHomes(),
    val nativeFallback: Boolean = false,
    val loading: Boolean = true,
) {
    fun select(requested: String?): HomeSelection {
        // A null ID is a valid native choice. Do not silently substitute a primary extension.
        val choice = choices.firstOrNull { it.id == requested } ?: choices.firstOrNull()
        return HomeSelection(this, if (loading) requested else choice?.id)
    }
}

internal data class HomeSelection(val navigation: HomeNavigationState, val id: String?) {
    val mangaHomeId = if (navigation.loading) null else MangaHomeCategories.homeId(id)
    val news = navigation.supplemental.hasNews && id == DiscoveryTab.NEWS_CATEGORY
    val tv = navigation.supplemental.hasTv && id == DiscoveryTab.TV_CATEGORY
    val novel = navigation.supplemental.hasNovels && id == NovelHome.CATEGORY
    val sourceHomeId = id?.takeIf { !navigation.loading && mangaHomeId == null && !news && !tv && !novel }
}

/** Registry readiness is local. No network request or catalogue page participates in this barrier. */
internal fun homeNavigationState(
    anime: DiscoveryHomeAvailability,
    manga: SourceHomeListing,
    features: SupplementalHomes,
    titles: SupplementalHomeTitles,
    order: String,
): HomeNavigationState {
    if (anime.loading || manga.loading || features.loading) return HomeNavigationState()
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
    return HomeNavigationState(
        homes = homes,
        choices = HomeCategories.choices(homes, order, anime.nativeFallback),
        categoryBranding = branding,
        supplemental = features,
        nativeFallback = anime.nativeFallback,
        loading = false,
    )
}
