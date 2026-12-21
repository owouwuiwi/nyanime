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

    @Test
    fun `resume only targets an actual interruption of the selected local entry`() {
        val recent = watched(1, 0, 170_000)
        val older = watched(1, 2, 90_000)
        val nearCredits = watched(2, 1, 1_190_000)
        val wrongSource = watched(3, 0, 65_000).let { it.copy(episode = it.episode.copy(animeId = 1)) }
        val entries = listOf(recent, older, nearCredits, wrongSource)
        val signals = HomeViewingSignals.fromHistory(entries, now, true)

        assertEquals(recent, signals.resumeFor(1))
        assertEquals(null, signals.resumeFor(2))
        assertEquals(null, signals.resumeFor(3))
        assertEquals(null, HomeViewingSignals.fromHistory(entries, now, false).resumeFor(1))
    }

    @Test
    fun `cached duplicates can resume the same entry but never another edition or season`() {
        val item = watched(4, 0, 170_000).let { it.copy(anime = it.anime.copy(source = 17, url = "/series")) }
        val older = item.copy(
            anime = item.anime.copy(id = 6),
            episode = item.episode.copy(id = 7, animeId = 6),
            lastWatchedAt = now - day,
        )
        val signals = HomeViewingSignals.fromHistory(
            listOf(item, older),
            now,
            true,
            canResume = { it.id != 10L },
        )
        val card = item.anime.copy(id = 3)
        assertEquals(item, signals.resumeFor(card, card.id))
        assertEquals(null, signals.resumeFor(card.copy(source = 18), card.id))
        assertEquals(null, signals.resumeFor(card.copy(parentId = 70), card.id))
        assertEquals(null, signals.resumeFor(card.copy(url = "/series-other"), card.id))
        assertEquals(null, signals.resumeFor(card.copy(id = 10), 10))
        assertEquals(null, signals.resumeFor(card, 99))
        assertEquals(older, signals.resumeFor(card, 6))
    }

    @Test
    fun `resetting suggestions or muting a genre never starts the wrong episode`() {
        val item = watched(1, 0, 170_000)
        val items = listOf(item)
        val reset = HomeViewingSignals.fromHistory(items, now, true, personalizedAfter = now)
        val muted = HomeViewingSignals.fromHistory(items, now, true, eligibleLabels = { false }, canResume = { true })
        val disabled = HomeViewingSignals.fromHistory(
            items,
            now,
            false,
            genreWeights = mapOf("fantasy" to 12.0),
            canResume = { true },
        )
        val original = listOf("Drama", "Fantasy")
        for (signals in listOf(reset, muted, disabled)) {
            assertFalse(signals.resumeFirst)
            assertEquals(item, signals.resumeFor(1))
            assertEquals(original, signals.rankFeatured(original, ::listOf))
        }
        val hidden = HomeViewingSignals.fromHistory(items, now, false, canResume = { false })
        assertEquals(null, hidden.resumeFor(1))
    }

    @Test
    fun `adjacent repeats can yield to similar interest without dropping titles or repeatedly parsing genres`() {
        val history = listOf(watched(1, 0, 50_000, "Fantasy"), watched(2, 1, 50_000, "Drama"))
        val signals = HomeViewingSignals.fromHistory(history, now, true)
        val items = listOf("Fantasy A", "Fantasy B", "Drama A", "Fantasy C", "Comedy A")
        var count = 0
        val ranked = signals.rankFeatured(items) {
            count++
            listOf(it.substringBefore(' '))
        }

        assertEquals(items.size, count)
        assertEquals(listOf("Fantasy A", "Drama A", "Fantasy B", "Fantasy C", "Comedy A"), ranked)
        assertEquals(items, signals.rankFeatured(items) { emptyList() })
    }

    @Test
    fun `a private or muted candidate can neither be promoted nor displace an editorial item`() {
        val history = listOf(watched(1, 0, 170_000))
        val signals = HomeViewingSignals.fromHistory(
            history,
            now,
            true,
            genreWeights = mapOf("fantasy" to 3.0),
            allowed = { it.id != 1L },
            eligibleLabels = { "Muted" !in it },
        )
        val plain = watched(2, 0, 0, "Comedy").anime
        val blocked = history.single().anime
        val muted = plain.copy(id = 3, genre = listOf("Fantasy", "Muted"))
        val allowed = blocked.copy(id = 4)

        assertFalse(signals.resumeFirst)
        assertEquals(null, signals.resumeFor(1))
        assertEquals(listOf(plain, blocked, muted), signals.rankSourceFeatured(listOf(plain, blocked, muted)))
        assertEquals(
            listOf(allowed, blocked, muted, plain),
            signals.rankSourceFeatured(listOf(plain, blocked, muted, allowed)),
        )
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
        episode = Episode.create().copy(id = id, animeId = id, lastSecondSeen = progressMs, totalSeconds = 1_200_000L),
        lastWatchedAt = now - ageInDays * day,
        previousEpisodeCompleted = completed,
    )
}
