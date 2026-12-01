package eu.kanade.tachiyomi.ui.more

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.AnimeCover
import tachiyomi.domain.entries.manga.model.MangaCover
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.history.manga.model.MangaHistoryWithRelations
import java.util.Date

class MoreActivityReaderTest {
    @Test
    fun `selects the most recent title across both media`() {
        val anime = anime(400)
        val manga = manga(401)

        assertEquals(MoreRecentActivity.Manga(manga), latestMoreActivity(anime, manga))
        assertEquals(MoreRecentActivity.Anime(anime), latestMoreActivity(anime, manga(399)))
        assertEquals(MoreRecentActivity.Anime(anime), latestMoreActivity(anime, manga(400)))
    }

    @Test
    fun `ignores cleared and missing history`() {
        val manga = manga(20)

        assertEquals(MoreRecentActivity.Manga(manga), latestMoreActivity(anime(0), manga))
        assertEquals(MoreRecentActivity.Manga(manga), latestMoreActivity(null, manga))
        assertNull(latestMoreActivity(anime(null), manga(0)))
        assertNull(latestMoreActivity(null, null))
    }

    private fun anime(timestamp: Long?) = AnimeHistoryWithRelations(
        1, 2, 3, "Anime", 1.0, timestamp?.let(::Date), AnimeCover(3, 10, false, null, 0),
    )

    private fun manga(timestamp: Long) = MangaHistoryWithRelations(
        1, 2, 3, "Manga", 1.0, Date(timestamp), 0, MangaCover(3, 10, false, null, 0),
    )
}
