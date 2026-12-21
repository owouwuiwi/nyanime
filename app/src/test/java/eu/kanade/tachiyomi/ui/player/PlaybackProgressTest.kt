package eu.kanade.tachiyomi.ui.player

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode

class PlaybackProgressTest {
    @Test
    fun `missing or invalid reports cannot reset progress`() {
        assertNull(PlaybackProgress.update(1, false, null, 90_000, .85f))
        assertNull(PlaybackProgress.update(1, false, -1, 90_000, .85f))
        assertNull(PlaybackProgress.update(1, false, 1_000, null, .85f))
        assertNull(PlaybackProgress.update(1, false, 1_000, 0, .85f))
        assertEquals(0L, PlaybackProgress.update(1, false, 0, 90_000, .85f)?.lastSecondSeen)
        assertEquals(1_000L, PlaybackProgress.milliseconds(1_000))
        assertEquals(1_000L, PlaybackProgress.milliseconds(1_000L))
        assertNull(PlaybackProgress.milliseconds("1000"))
    }

    @Test
    fun `a completion without a reported duration marks the first viewing without inventing timestamps`() {
        val noDuration = PlaybackProgress.update(1, false, null, null, .85f, completed = true)
        assertTrue(noDuration?.seen == true)
        assertNull(noDuration?.lastSecondSeen)
        assertNull(noDuration?.totalSeconds)
        val known = PlaybackProgress.update(1, false, 0, 0, .85f, completed = true, knownDuration = 150_000)
        assertEquals(150_000L, known?.lastSecondSeen)
        val measured = PlaybackProgress.update(1, false, 0, 180_000, .85f, completed = true, knownDuration = 150_000)
        assertEquals(180_000L, measured?.totalSeconds)
        assertEquals(180_000L, measured?.lastSecondSeen)
    }

    @Test
    fun `progress preserves bookmarks and filler overrides and never downgrades a completed replay`() {
        val before = PlaybackProgress.update(11, false, 84_999, 100_000, .85f)
        assertFalse(before?.seen == true)
        val at = PlaybackProgress.update(11, false, 85_000, 100_000, .85f, localOnly = true)
        assertTrue(at?.seen == true)
        assertTrue(at?.localOnly == true)
        assertNull(at?.bookmark)
        assertNull(at?.fillermark)
        assertTrue(PlaybackProgress.update(11, true, 1_000, 100_000, .85f)?.seen == true)
    }

    @Test
    fun `alphabetical deletion uses stable IDs and never touches an unseen or missing episode`() {
        val title = Anime.create().copy(episodeFlags = Anime.EPISODE_SORTING_ALPHABET)
        val first = Episode.create().copy(id = 3, name = "Alpha", seen = true)
        val next = Episode.create().copy(id = 1, name = "Bravo", seen = true)
        val list = listOf(next, first)
        assertEquals(first, PlaybackProgress.deletionCandidate(title, list, next.id, 1))
        assertEquals(next, PlaybackProgress.deletionCandidate(title, list, next.id, 0))
        assertNull(PlaybackProgress.deletionCandidate(title, list, next.id, -1))
        assertNull(PlaybackProgress.deletionCandidate(title, list, 42, 0))
        assertNull(PlaybackProgress.deletionCandidate(title, listOf(first.copy(seen = false), next), next.id, 1))
    }

    @Test
    fun `late work cannot overwrite a backward seek and different episode saves are independent`() = runBlocking {
        val writes = PlaybackWrites()
        val before = writes.next()
        val afterSeek = writes.next()
        val positions = mutableListOf<Long>()
        writes.apply(10, afterSeek) { positions.add(10_000) }
        writes.apply(10, before) { positions.add(150_000) }
        writes.apply(20, before) { positions.add(42_000) }
        assertEquals(listOf(10_000L, 42_000L), positions)
    }
}
