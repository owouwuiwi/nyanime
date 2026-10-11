package eu.kanade.tachiyomi.ui.discovery

import eu.kanade.presentation.discovery.HomeWeekNavigation
import eu.kanade.tachiyomi.data.releases.ReleaseAgendaItem
import eu.kanade.tachiyomi.data.releases.ReleaseAgendaLabel
import eu.kanade.tachiyomi.data.releases.ReleaseMedium
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId

class HomeWeekTest {
    @Test
    fun `upcoming ends at local Monday across the daylight saving change`() {
        val rome = ZoneId.of("Europe/Rome")
        val now = Instant.parse("2026-03-27T18:00:00Z")
        val current = planned("now", "2026-03-27T18:00:00Z")
        val sunday = planned("sunday", "2026-03-29T21:59:59Z")
        val monday = planned("monday", "2026-03-29T22:00:00Z")
        val saturday = planned("saturday", "2026-03-28T15:00:00Z")

        assertEquals(
            listOf(saturday, sunday),
            HomeWeek.from(listOf(monday, sunday, current, saturday), now, rome).upcoming,
        )
    }

    @Test
    fun `catch-up opens the oldest available item for each title and separates media`() {
        val now = Instant.parse("2026-12-30T10:00:00Z")
        val oldest = available("video-old", "2026-12-22T10:00:00Z", ReleaseMedium.ANIME)
        val latest = available("video-new", "2026-12-30T09:30:00Z", ReleaseMedium.ANIME)
        val manga = available("chapter", "2026-12-29T08:30:00Z", ReleaseMedium.MANGA)
        val pending = available("future", "2026-12-31T12:00:00Z", ReleaseMedium.MANGA)
        val pastAnnouncement = planned("past", "2026-12-30T08:00:00Z")

        val week = HomeWeek.from(listOf(pending, latest, manga, pastAnnouncement, oldest), now, ZoneId.of("UTC"))

        assertEquals(listOf(oldest, manga), week.catchUp)
        assertEquals(emptyList<ReleaseAgendaItem>(), week.upcoming)
    }

    @Test
    fun `a weekly link restores its page once after leaving it`() {
        val navigation = HomeWeekNavigation()
        navigation.capture("manga:all", index = 3, offset = 120)
        assertNull(navigation.returnTo("manga:all", visible = false))
        assertNull(navigation.returnTo("anime", visible = true))

        val target = requireNotNull(navigation.returnTo("manga:all", visible = true))
        assertEquals(3, target.index)
        assertEquals(120, target.offset)
        navigation.restored(target)
        assertNull(navigation.returnTo("manga:all", visible = true))
    }

    private fun planned(key: String, instant: String) = ReleaseAgendaItem(
        key,
        entryId = 1,
        title = "Example",
        cover = null,
        at = Instant.parse(instant).toEpochMilli(),
        label = ReleaseAgendaLabel.PlannedChapter(10.0),
        medium = ReleaseMedium.MANGA,
    )

    private fun available(key: String, instant: String, medium: ReleaseMedium) = ReleaseAgendaItem(
        key,
        entryId = 1,
        title = "Example",
        cover = null,
        at = Instant.parse(instant).toEpochMilli(),
        label = ReleaseAgendaLabel.Available(key),
        itemId = key.length.toLong(),
        medium = medium,
    )
}
