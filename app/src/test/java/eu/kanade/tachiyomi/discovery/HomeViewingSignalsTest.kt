package eu.kanade.tachiyomi.discovery

import eu.kanade.tachiyomi.data.discovery.HomeViewingSignals
import eu.kanade.tachiyomi.data.discovery.LocalHomeItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode

class HomeViewingSignalsTest {
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    @Test
    fun `a recent interruption takes priority over an opened preview and an older interruption`() {
        val shortPreview = watched(id = 1, ageInDays = 0, progressMs = 2_000)
        val older = watched(id = 2, ageInDays = 8, progressMs = 500_000)
        val recent = watched(id = 3, ageInDays = 3, progressMs = 500_000)
        val entries = listOf(shortPreview, older, recent)

        assertFalse(HomeViewingSignals.fromHistory(entries.take(2), now, true).resumeFirst)
        val signals = HomeViewingSignals.fromHistory(entries, now, true)
        assertTrue(signals.resumeFirst)
        assertEquals(listOf(recent, shortPreview, older), signals.rankResume(entries))
    }

    @Test
    fun `recent favourites and completed episodes outweigh brief or stale interest`() {
        val signals = HomeViewingSignals.fromHistory(
            listOf(
                watched(1, 0, 0, " Fantasy ", favourite = true),
                watched(2, 0, 0, "Mystery", completed = true),
                watched(3, 0, 2_000, "Comedy"),
                watched(4, 45, 600_000, "Action", favourite = true),
            ),
            now,
            personalized = true,
        )
        val catalog = listOf("Comedy", "fantasy", "Action", "MYSTERY")

        assertEquals(listOf("fantasy", "MYSTERY", "Comedy", "Action"), signals.rankFeatured(catalog, ::listOf))
    }

    @Test
    fun `cold start and incognito keep the source order`() {
        val titles = listOf("Action", "Fantasy")
        val history = listOf(watched(1, 0, 500_000, "Fantasy", favourite = true))

        val coldStart = HomeViewingSignals.fromHistory(emptyList(), now, personalized = true)
        val incognito = HomeViewingSignals.fromHistory(history, now, personalized = false)

        assertFalse(incognito.resumeFirst)
        assertEquals(titles, coldStart.rankFeatured(titles, ::listOf))
        assertEquals(titles, incognito.rankFeatured(titles, ::listOf))
    }

    private fun watched(
        id: Long,
        ageInDays: Int,
        progressMs: Long,
        genre: String = "Fantasy",
        favourite: Boolean = false,
        completed: Boolean = false,
    ) = LocalHomeItem(
        anime = Anime.create().copy(id = id, favorite = favourite, genre = listOf(genre)),
        episode = Episode.create().copy(id = id, lastSecondSeen = progressMs, totalSeconds = 1_200_000L),
        lastWatchedAt = now - ageInDays * day,
        previousEpisodeCompleted = completed,
    )
}
