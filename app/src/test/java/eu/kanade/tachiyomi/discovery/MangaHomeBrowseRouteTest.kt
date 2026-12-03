package eu.kanade.tachiyomi.discovery

import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.ui.browse.manga.source.browse.BrowseMangaSourceScreen
import eu.kanade.tachiyomi.ui.discovery.manga.MangaHomeBrowseSourcesScreen
import eu.kanade.tachiyomi.ui.discovery.manga.MangaHomeSearchScreen
import eu.kanade.tachiyomi.ui.discovery.manga.MangaHomeState
import eu.kanade.tachiyomi.ui.discovery.manga.archiveDestination
import eu.kanade.tachiyomi.ui.discovery.manga.availableMangaHomeProvider
import eu.kanade.tachiyomi.ui.discovery.manga.filterArchiveProviders
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.discovery.SourceHomeFilter
import tachiyomi.domain.discovery.SourceHomeSection
import tachiyomi.domain.discovery.SourceHomeSource

class MangaHomeBrowseRouteTest {
    @Test
    fun individualSourceNeverInheritsAnotherSourcesHero() {
        val latestOnly = SourceHomeSource(
            id = 4L,
            revision = "1",
            sections = listOf(SourceHomeSection("latest", "Latest", emptyMap(), "updates")),
            categories = emptyList(),
        )
        val trendingOnly = latestOnly.copy(
            id = 5L,
            key = "5",
            sections = listOf(SourceHomeSection("trending", "Trending", emptyMap(), "chapters")),
        )
        val state = MangaHomeState(homes = listOf(latestOnly, trendingOnly), selected = latestOnly)

        assertTrue(state.hasFeaturedFeed)
        assertFalse(state.copy(mixed = false).hasFeaturedFeed)
        assertFalse(state.copy(offline = true).hasFeaturedFeed)
    }

    @Test
    fun sourceChoiceIsScopedAndClearedOnlyWhenTheSourceIsConfirmedGone() {
        val preferences = UiPreferences(InMemoryPreferenceStore())
        val manga = preferences.selectedMangaHomeProvider("manga")
        val source = SourceHomeSource(id = 7L, revision = "1", sections = emptyList(), categories = emptyList())
        manga.set(source.key)

        assertNotEquals(manga.key(), preferences.selectedMangaHomeProvider("webtoon").key())
        assertNotEquals(manga.key(), preferences.selectedVideoHomeProvider("manga").key())
        assertNull(manga.availableMangaHomeProvider(emptyList(), loading = true))
        assertEquals(source.key, manga.get())
        assertEquals(source, manga.availableMangaHomeProvider(listOf(source), loading = false))
        assertNull(manga.availableMangaHomeProvider(emptyList(), loading = false))
        assertEquals("", manga.get())
    }

    @Test
    fun sourceWithoutHomeCanBeBrowsedButNeverInDownloadedOnlyMode() {
        val state = MangaHomeState(initializing = false, hasBrowseSources = true)

        assertEquals(MangaHomeBrowseSourcesScreen, state.archiveDestination("manga"))
        assertNull(state.copy(offline = true).archiveDestination("manga"))
        assertNull(state.copy(hasBrowseSources = false).archiveDestination("manga"))
    }

    @Test
    fun mixedHomeSearchesCapableProvidersWhileOneProviderReceivesItsOwnCategoryFilter() {
        val filters = mapOf("genre" to "Adventure")
        val source = SourceHomeSource(
            id = 42L,
            revision = "1",
            sections = emptyList(),
            categories = listOf(SourceHomeSection("adventure", "Adventure", filters)),
            search = SourceHomeSection("search", "Archive", emptyMap()),
        )
        val state = MangaHomeState(
            initializing = false,
            homes = listOf(source),
            selected = source,
            hasBrowseSources = true,
        )

        assertEquals(BrowseMangaSourceScreen(42L, "", filters), state.archiveDestination("manga", "Avventura"))
        val mixed = state.copy(homes = listOf(source, source.copy(id = 43L, key = "43")))
        assertInstanceOf(MangaHomeSearchScreen::class.java, mixed.archiveDestination("manga", "Avventura"))
        val selected = mixed.copy(mixed = false)
        assertEquals(BrowseMangaSourceScreen(42L, "", filters), selected.archiveDestination("manga", "Avventura"))
        assertNull(selected.archiveDestination("manga", "Romantico"))
    }

    @Test
    fun allActiveProvidersWithDeclaredFiltersCanOpenTheirNativeArchive() {
        val bare = SourceHomeSource(42, "1", emptyList(), emptyList())
        val filtered = bare.copy(
            id = 43,
            key = "43",
            browseFilters = listOf(SourceHomeFilter("Type", SourceHomeFilter.Kind.MULTIPLE, listOf("Graphic novel"))),
        )
        val state = MangaHomeState(initializing = false, homes = listOf(bare, filtered), selected = bare)

        assertEquals(listOf(filtered), state.filterArchiveProviders)
        assertEquals(emptyList<SourceHomeSource>(), state.copy(mixed = false).filterArchiveProviders)
        assertEquals(emptyList<SourceHomeSource>(), state.copy(offline = true).filterArchiveProviders)
    }
}
