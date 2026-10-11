package eu.kanade.tachiyomi.discovery

import eu.kanade.presentation.discovery.HomeCategories
import eu.kanade.tachiyomi.data.discovery.MangaHomeCategories
import eu.kanade.tachiyomi.ui.discovery.DiscoveryHomeAvailability
import eu.kanade.tachiyomi.ui.discovery.DiscoveryTab
import eu.kanade.tachiyomi.ui.discovery.SupplementalHomeTitles
import eu.kanade.tachiyomi.ui.discovery.SupplementalHomes
import eu.kanade.tachiyomi.ui.discovery.homeNavigationState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.discovery.SourceHomeListing
import tachiyomi.domain.discovery.SourceHomeSource

class HomeNavigationStateTest {
    private val source = SourceHomeSource(15, "v1", emptyList(), emptyList(), key = "a", homeId = "a", title = "A")
    private val titles = SupplementalHomeTitles("Updates", "Live", "Books")
    private val features = SupplementalHomes(loading = false)
    private val video = DiscoveryHomeAvailability.from(
        SourceHomeListing(false, listOf(source, source.copy(key = "b", homeId = "b", title = "B"))),
    )
    private val reading = SourceHomeListing(
        false,
        listOf(source.copy(id = 7, homeId = "pages", title = "Pages")),
    )

    @Test
    fun reopeningNeverShowsAPartialMenuOrNavigatesAwayFromTheSavedCategory() {
        for (pending in 1..7) {
            val state = homeNavigationState(
                video.copy(loading = pending and 1 != 0),
                reading.copy(loading = pending and 2 != 0),
                features.copy(loading = pending and 4 != 0, hasNews = true),
                titles,
                "",
            )
            assertTrue(state.loading)
            assertTrue(state.homes.isEmpty())
            assertTrue(state.choices.isEmpty())
            assertTrue(state.categoryBranding.isEmpty())
            assertEquals("b", state.select("b").id)
            assertNull(state.select("b").sourceHomeId)
            assertNull(state.select(MangaHomeCategories.key("pages")).mangaHomeId)
            assertFalse(state.select(DiscoveryTab.NEWS_CATEGORY).news)
        }
        val ready = homeNavigationState(video, reading, features, titles, "")
        val selection = ready.select("b")
        assertFalse(ready.loading)
        assertEquals(listOf("A", "B", "Pages"), selection.navigation.choices.map { it.title })
        assertEquals("b", selection.id)
        assertEquals(selection.id, selection.sourceHomeId)
    }

    @Test
    fun removingTheSourceActuallyDropsItsChoicesAndUsesTheRemainingPage() {
        val noVideo = DiscoveryHomeAvailability(loading = false)
        val state = homeNavigationState(noVideo, reading, features, titles, "")
        val selection = state.select("b")
        assertEquals(MangaHomeCategories.key("pages"), state.choices.single().id)
        assertEquals(state.choices.single().id, selection.id)
        assertEquals("pages", selection.mangaHomeId)
        assertNull(selection.sourceHomeId)
        val empty = homeNavigationState(noVideo, SourceHomeListing(false), features, titles, "")
        assertFalse(empty.loading)
        assertTrue(empty.choices.isEmpty())
        assertNull(empty.select(selection.id).id)
    }

    @Test
    fun nativeFallbackDoesNotAccidentallyDisplayAPrimaryExtensionUnderADifferentChip() {
        val primary = DiscoveryHomeAvailability.from(
            SourceHomeListing(false, listOf(source.copy(primary = true)), nativeFallback = true),
        )
        val state = homeNavigationState(primary, reading, features, titles, "")
        val native = state.select(null)
        assertTrue(native.navigation.choices.any { it.id == null })
        assertNull(native.id)
        assertNull(native.sourceHomeId)
        assertEquals("a", state.select("a").sourceHomeId)
    }

    @Test
    fun localeAndOrderChangesKeepTheSelectedSupplementalPageAndCurrentTitles() {
        val active = features.copy(hasTv = true, hasNovels = true)
        val first = homeNavigationState(video, reading, active, titles, "")
        val tv = first.choices.single { it.id == DiscoveryTab.TV_CATEGORY }
        val order = HomeCategories.moveFirst("", tv)
        val next = homeNavigationState(video, reading, active, titles.copy(tv = "Diretta"), order)
        assertEquals("Diretta", next.choices.first().title)
        val selection = next.select(tv.id)
        assertTrue(selection.tv)
        assertNull(selection.sourceHomeId)
        assertTrue(next.select(next.choices.single { it.title == "Books" }.id).novel)
        assertFalse(next.select(DiscoveryTab.NEWS_CATEGORY).news)
    }
}
