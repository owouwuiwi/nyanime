package eu.kanade.domain.track

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.chapter.model.ChapterUpdate
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeGroup
import tachiyomi.domain.items.episode.model.EpisodeUpdate

class StandardTrackerProgressTest {
    @Test
    fun `tracker progress can advance and never reduce local tracking progress`() {
        assertEquals(12.0, keepFurthestProgress(12.0, 5.0))
        assertEquals(12.0, keepFurthestProgress(5.0, 12.0))
        assertEquals(4.0, keepFurthestProgress(Double.NaN, 4.0))
        assertTrue(validImportedProgress(4.0, total = 0))
        assertTrue(validImportedProgress(4.0, total = 4))
        for (progress in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, 5.0)) {
            assertFalse(validImportedProgress(progress, total = 4))
        }
    }

    @Test
    fun `chapter import changes only unread numbered chapters in range`() {
        val chapters = listOf(
            Chapter.create().copy(id = 1, chapterNumber = 0.0),
            Chapter.create().copy(id = 2, chapterNumber = 1.0, read = true),
            Chapter.create().copy(id = 3, chapterNumber = 2.5, bookmark = true, lastPageRead = 8),
            Chapter.create().copy(id = 4, chapterNumber = 3.0),
            Chapter.create().copy(id = 5, chapterNumber = Double.NaN),
        )

        assertEquals(listOf(ChapterUpdate(id = 3, read = true)), importedChapterUpdates(chapters, 2.5))
        assertTrue(importedChapterUpdates(chapters, 0.0).isEmpty())
    }

    @Test
    fun `episode import preserves resume progress and ignores already seen episodes`() {
        val episodes = listOf(
            Episode.create().copy(id = 1, episodeNumber = 1.0, seen = true),
            Episode.create().copy(id = 2, episodeNumber = 2.0, lastSecondSeen = 42_000, bookmark = true),
            Episode.create().copy(id = 3, episodeNumber = 3.0),
        )
        assertEquals(listOf(EpisodeUpdate(id = 2, seen = true)), importedEpisodeUpdates(episodes, 2.0))
    }

    @Test
    fun `overlapping episode numbers from different groups have no automatic match`() {
        val first = Episode.create().copy(id = 1, episodeNumber = 1.0)
        val groupA = EpisodeGroup("group-a", "First group", 0)
        val groupB = EpisodeGroup("group-b", "Second group", 1)
        val episodeA = first.copy(memo = groupA.attachTo(first.memo))
        val episodeB = first.copy(id = 2, memo = groupB.attachTo(first.memo))
        assertTrue(importedEpisodeUpdates(listOf(episodeA, episodeB), 1.0).isEmpty())
        assertTrue(importedEpisodeUpdates(listOf(first, episodeB), 1.0).isEmpty())
        assertEquals(
            listOf(EpisodeUpdate(id = 1, seen = true), EpisodeUpdate(id = 2, seen = true)),
            importedEpisodeUpdates(listOf(episodeA, episodeA.copy(id = 2)), 1.0),
        )
    }
}
