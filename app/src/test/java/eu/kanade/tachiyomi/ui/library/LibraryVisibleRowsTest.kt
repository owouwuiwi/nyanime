package eu.kanade.tachiyomi.ui.library

import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryItem
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryScreenModel
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryItem
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryScreenModel
import io.mockk.mockk
import it.lorelore.nyanime.presentation.library.LibraryQuickFilter
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.library.manga.LibraryManga

class LibraryVisibleRowsTest {
    private val category = Category(8, "Category", 0, 0, false)

    private fun anime(id: Long, lastSeen: Long) = AnimeLibraryItem(
        LibraryAnime(Anime.create().copy(id = id, title = "A$id"), category.id, 4, 0, 0, 0, 0, 0, lastSeen),
        sourceManager = mockk(),
    )

    private fun manga(id: Long, news: Int) = MangaLibraryItem(
        LibraryManga(Manga.create().copy(id = id, title = "B$id"), category.id, 4, 1, 0, 0, 0, 200),
        shelfStatus = LibraryShelfStatus(newReleaseCount = news),
        sourceManager = mockk(),
    )

    @Test
    fun animeSelectionAndCategoryCountsUseTheFilteredPage() {
        val active = anime(1, 100)
        val library = AnimeLibraryScreenModel.State(
            library = mapOf(category to listOf(active, anime(2, 0))),
            selection = persistentListOf(active.libraryAnime),
            showAnimeCount = true,
            quickFilter = LibraryQuickFilter.CONTINUE,
        )
        assertEquals(listOf(active), library.getAnimelibItemsByPage(0))
        assertEquals(listOf(active), library.getAnimelibItemsByCategoryId(category.id))
        assertEquals(1, library.getAnimeCountForCategory(category))
        assertEquals(2, library.unsearchedLibrary[category]?.size)
        assertTrue(library.getAnimelibItemsByPage(99).isEmpty())
    }

    @Test
    fun mangaSelectionKeepsReleaseFilterAndCanRecoverAnEmptyPage() {
        val fresh = manga(3, 1)
        val library = MangaLibraryScreenModel.State(
            library = mapOf(category to listOf(manga(4, 0), fresh)),
            selection = persistentListOf(fresh.libraryManga),
            showMangaCount = true,
            quickFilter = LibraryQuickFilter.NEWS,
        )
        assertEquals(listOf(fresh), library.getLibraryItemsByPage(0))
        assertEquals(listOf(fresh), library.getLibraryItemsByCategoryId(category.id))
        assertEquals(1, library.getMangaCountForCategory(category))
        val emptyPage = library.copy(library = mapOf(category to listOf(manga(5, 0))))
        assertTrue(emptyPage.getLibraryItemsByPage(0).isEmpty())
        assertFalse(emptyPage.isLibraryEmpty)
    }

    @Test
    fun combinedContinueOrdersByLastAccessAcrossMediaAndPreservesTies() = runBlocking {
        val entries = listOf(
            UnifiedLibraryEntry.Anime(anime(1, 100)),
            UnifiedLibraryEntry.Anime(anime(2, 300)),
            UnifiedLibraryEntry.Anime(anime(3, 200)),
            UnifiedLibraryEntry.Anime(anime(4, 0)),
            UnifiedLibraryEntry.Manga(manga(5, 1)),
        )
        suspend fun titles(filter: LibraryQuickFilter) =
            prepareAllLibraryEntries(entries.map { it.title to it }, emptyList(), "", filter).map { it.title }
        assertEquals(listOf("A2", "A3", "B5", "A1"), titles(LibraryQuickFilter.CONTINUE))
        assertEquals(entries.map { it.title }, titles(LibraryQuickFilter.ALL))
        assertEquals(listOf("B5"), titles(LibraryQuickFilter.NEWS))
    }
}
