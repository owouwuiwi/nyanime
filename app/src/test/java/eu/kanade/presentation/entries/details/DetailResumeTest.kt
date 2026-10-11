package eu.kanade.presentation.entries.details

import aniyomi.domain.anime.SeasonAnime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.history.manga.model.MangaHistory
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.episode.model.Episode
import java.util.Date

class DetailResumeTest {
    private fun season(id: Long, total: Long, seen: Long, last: Long = 0) =
        SeasonAnime(Anime.create().copy(id = id), total, seen, 0, 0, 0, 0, last)

    @Test
    fun `native seasons prefer the most recently started and include an uncached successor`() {
        val seasons = listOf(season(10, 4, 4, 200), season(11, 0, 0), season(12, 4, 0))
        assertEquals(11L, DetailResume.season(seasons.reversed(), true)?.id)
        assertEquals(12L, DetailResume.season(seasons.dropLast(1) + season(12, 4, 2, 100), false)?.id)
        assertEquals(10L, DetailResume.season(listOf(season(11, 2, 2), seasons.first()), true)?.id)
        assertNull(DetailResume.season(emptyList(), false))
    }

    @Test
    fun `an eligible episode selected after the credits wins over unfinished progress`() {
        val partial = Episode.create().copy(id = 9, episodeNumber = 1.5, lastSecondSeen = 45_000)
        val next = partial.copy(id = 10, lastSecondSeen = 0)
        val shown = listOf(next, partial)
        assertEquals(next, DetailResume.episode(shown, true, next.id))
        assertEquals(partial, DetailResume.episode(shown, true, 999))
        assertEquals(partial, DetailResume.episode(shown, true, null))
        assertEquals(9L, DetailResume.episode(shown.map { it.copy(seen = true) }, true, null)?.id)
        assertNull(DetailResume.episode(emptyList(), true, 10))
    }

    @Test
    fun `resuming after a read chapter skips earlier gaps and follows the selected group`() {
        val chapters = listOf(
            Chapter.create().copy(id = 1),
            Chapter.create().copy(id = 2, read = true, chapterNumber = 2.5),
            Chapter.create().copy(id = 3, chapterNumber = 2.5),
        )
        val history = listOf(
            MangaHistory(1, 2, Date(50), 0),
            MangaHistory(2, 1, null, 0),
            MangaHistory(3, 5, Date(100), 0),
        )
        val latest = DetailResume.latestVisibleChapter(history, chapters.map { it.id }.toSet())
        assertEquals(2L, latest)
        assertEquals(3L, DetailResume.chapter(chapters, false, latest)?.id)
        assertEquals(3L, DetailResume.chapter(chapters.reversed(), true, latest)?.id)
    }

    @Test
    fun `an unfinished page works without history and rereading starts at the beginning`() {
        val chapters = listOf(
            Chapter.create().copy(id = 1),
            Chapter.create().copy(id = 2, lastPageRead = 7),
        )
        assertEquals(2L, DetailResume.chapter(chapters, false, null)?.id)
        assertEquals(1L, DetailResume.chapter(chapters, false, 1)?.id)
        assertEquals(1L, DetailResume.chapter(chapters.reversed().map { it.copy(read = true) }, true, null)?.id)
        assertNull(DetailResume.chapter(emptyList(), false, null))
    }
}
