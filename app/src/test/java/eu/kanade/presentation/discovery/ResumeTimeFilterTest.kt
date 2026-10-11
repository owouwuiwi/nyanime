package eu.kanade.presentation.discovery

import eu.kanade.tachiyomi.data.discovery.LocalHomeItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode

class ResumeTimeFilterTest {
    private fun item(id: Long, duration: Long, position: Long = 0L) = LocalHomeItem(
        anime = Anime.create().copy(id = id),
        episode = Episode.create().copy(animeId = id, totalSeconds = duration, lastSecondSeen = position),
    )

    @Test
    fun `a millisecond past the budget requires the next minute`() {
        val exact = item(1, 1_500_000, 1_200_000)
        val over = item(2, 1_500_001, 1_200_000)
        assertEquals(5L, exact.remainingVideoMinutes)
        assertEquals(6L, over.remainingVideoMinutes)
        assertEquals(listOf(exact), resumeTimeFilter(listOf(over, exact), 5).visible)
        assertEquals(1L, over.copy(forcedStartPositionMs = 1_500_000).remainingVideoMinutes)
    }

    @Test
    fun `unknown completed or inconsistent episodes have no time estimate`() {
        assertNull(item(1, 0).remainingVideoMinutes)
        assertNull(item(2, 6_000, -1).remainingVideoMinutes)
        assertNull(item(3, 6_000, 6_000).remainingVideoMinutes)
        assertNull(item(4, 6_000, 7_000).remainingVideoMinutes)
        val started = item(5, 6_000, 2_000)
        assertNull(started.copy(episode = started.episode.copy(seen = true)).remainingVideoMinutes)
    }

    @Test
    fun `only distinct useful limits appear and filtering preserves history order`() {
        val unknown = item(1, 0)
        val longer = item(2, 1_200_000)
        val shorter = item(3, 60_000)
        val entries = listOf(longer, unknown, shorter)
        val filter = resumeTimeFilter(entries, 20)
        assertEquals(listOf(5, 20), filter.limits)
        assertEquals(listOf(longer, shorter), filter.visible)
        assertSame(entries, resumeTimeFilter(entries, null).visible)
        assertTrue(resumeTimeFilter(listOf(unknown), null).limits.isEmpty())
        assertTrue(resumeTimeFilter(listOf(shorter, item(4, 120_000)), null).limits.isEmpty())
    }

    @Test
    fun `refresh keeps an equivalent selected limit but never strands the user on an empty row`() {
        val entries = listOf(item(1, 60_000), item(2, 3_900_000))
        assertEquals(listOf(10), resumeTimeFilter(entries, 10).limits)
        val remaining = entries.drop(1)
        val filter = resumeTimeFilter(remaining, 10)
        assertNull(filter.selected)
        assertSame(remaining, filter.visible)
        assertNull(resumeTimeFilter(emptyList(), 10).selected)
    }
}
