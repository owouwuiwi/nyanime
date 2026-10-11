package eu.kanade.tachiyomi.data.interests

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HomeInterestsTest {
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L
    private val video = InterestMedia.VIDEO
    private val manga = InterestMedia.MANGA
    private val drama = requireNotNull(InterestKey.genre(video, "Drama"))
    private val saved = InterestSignal(video, 1, 21, listOf(" Drama ", "drama"), now - day, now - 1, true)
    private val read = InterestSignal(manga, 1, 21, listOf("Drama", "History"), null, now - 2, false)
    private val default = InterestPreferences(enabled = true)

    @Test
    fun sameMinuteProgressIsCoalescedUnlessItCrossesAResetBoundary() {
        val before = listOf(saved.copy(engagedAt = 61_000L))
        val reset = listOf(saved.copy(engagedAt = 62_000L))
        val after = listOf(saved.copy(engagedAt = 65_000L))
        val cutoffs = listOf(62_000L)
        assertTrue(equivalentSignals(before, after, emptyList()))
        assertTrue(equivalentSignals(before, reset, cutoffs))
        assertFalse(equivalentSignals(reset, after, cutoffs))
        assertFalse(equivalentSignals(after, before, cutoffs))
        assertFalse(equivalentSignals(after, listOf(saved.copy(engagedAt = 120_000L)), emptyList()))
    }

    @Test
    fun `one work cannot flood the profile and identical local IDs in different media are independent`() {
        val profile = InterestProfile.build(List(35) { saved } + read, default, now)
        assertEquals(2, profile.known.size)
        val genre = profile.topics.getValue(drama)
        assertEquals(1, genre.works)
        assertEquals(1, genre.engaged)
        assertEquals(1, genre.favorites)
        assertEquals("Drama", genre.label)
        val other = profile.topics.getValue(requireNotNull(InterestKey.genre(manga, "DRAMA")))
        assertEquals(0, other.favorites)
        assertTrue(other.strength < genre.strength)
    }

    @Test
    fun `only effective recent evidence counts and bad labels cannot become controls`() {
        val old = saved.copy(entryId = 2, genres = listOf("Romance"), engagedAt = now - day * 90, favoriteAt = null)
        val fresh = old.copy(entryId = 3, genres = listOf("Mystery"), engagedAt = now)
        val invalid = old.copy(entryId = 4, genres = listOf("", " ", "two\nlines", "x".repeat(65)), engagedAt = now)
        val future = old.copy(entryId = 5, genres = listOf("News"), engagedAt = now + 1)
        val empty = old.copy(entryId = 6, genres = listOf("Sports"), engagedAt = null)
        val profile = InterestProfile.build(listOf(old, fresh, invalid, future, empty), default, now)
        val genres = profile.topics.values.filter { it.key.kind == InterestKind.GENRE }
        assertEquals(2, genres.size)
        assertTrue(genres.single { it.label == "Mystery" }.strength > genres.single { it.label == "Romance" }.strength)
    }

    @Test
    fun `reset does not rebuild from existing favorites history or manual overrides`() {
        val prefs = default.choose(
            drama,
            InterestChoice.MORE,
        ).choose(InterestKey.source(manga, 21), InterestChoice.LESS)
        val cleared = prefs.clear(now)
        assertTrue(cleared.rules.isEmpty())
        assertEquals(InterestProfile.Empty, InterestProfile.build(listOf(saved, read), cleared, now + 1))
        val next = InterestProfile.build(listOf(saved.copy(engagedAt = now + 1)), cleared, now + 2)
        assertEquals(0, next.topics.getValue(drama).favorites)
        assertEquals(1, next.topics.getValue(drama).engaged)
        assertEquals(InterestChoice.AUTO, next.topics.getValue(drama).choice)
    }

    @Test
    fun `forget affects one medium and one topic until the next interaction`() {
        val rules = default.choose(drama, InterestChoice.EXCLUDE).forget(drama, now)
        val profile = InterestProfile.build(listOf(saved, read), rules, now + day)
        assertFalse(drama in profile.topics)
        assertTrue(InterestKey.source(video, 21) in profile.topics)
        assertTrue(requireNotNull(InterestKey.genre(manga, "Drama")) in profile.topics)
        val later = InterestProfile.build(listOf(saved.copy(favoriteAt = now + 10)), rules, now + day)
        assertEquals(InterestChoice.AUTO, later.topics.getValue(drama).choice)
    }

    @Test
    fun `turning recommendations off prevents retrospective training on the disabled period`() {
        val settings = default.choose(drama, InterestChoice.MORE).setEnabled(false, now - day * 5)
        assertEquals(InterestProfile.Empty, InterestProfile.build(listOf(saved), settings, now))
        val profile = InterestProfile.build(listOf(saved, read), settings.setEnabled(true, now), now + 1)
        assertEquals(setOf(drama), profile.topics.keys)
        assertEquals(0, profile.topics.getValue(drama).works)
        assertEquals(InterestChoice.MORE, profile.topics.getValue(drama).choice)
    }

    @Test
    fun `persistent format contains only controls and cutoff boundaries`() {
        val settings = default.choose(drama, InterestChoice.MORE).forget(InterestKey.source(video, 45), now)
        val text = Json.encodeToString(InterestPreferences.serializer(), settings)
        val restored = Json.decodeFromString<InterestPreferences>(text)
        assertEquals(settings, restored)
        assertFalse(listOf("title", "url", "entryId", "favoriteAt", "engagedAt", "completed").any(text::contains))
        assertEquals(1, restored.choose(drama, InterestChoice.AUTO).rules.size)
    }

    private data class Candidate(
        val id: Long,
        val genres: List<String>,
        val source: Long = 21,
        val inLibrary: Boolean = false,
    )

    private fun rank(
        candidates: List<Candidate>,
        rules: InterestPreferences = default,
        signals: List<InterestSignal> = listOf(saved, read),
        eligible: (InterestMedia, Long, List<String>) -> Boolean = { _, _, _ -> true },
    ): List<Suggestion<Candidate>> {
        val recommender = HomeRecommender(InterestProfile.build(signals, rules, now), eligible)
        return recommender.suggest(
            media = video,
            candidates = candidates.asSequence(),
            entry = { InterestEntry(video, it.source, it.id) },
            genres = Candidate::genres,
            saved = Candidate::inLibrary,
            key = { "${it.source}:${it.id}" },
        )
    }

    @Test
    fun `private saved watched duplicate and unrelated entries are not suggested`() {
        val matching = Candidate(5, listOf("DRAMA"))
        val items = listOf(
            Candidate(1, listOf("Drama")),
            Candidate(3, listOf("Drama"), inLibrary = true),
            Candidate(4, listOf("Drama"), source = 78),
            matching,
            matching,
            Candidate(6, listOf("Unrelated")),
            Candidate(7, emptyList()),
            Candidate(8, listOf("History")),
        )
        val ranked = rank(items) { _, source, _ -> source != 78L }
        assertEquals(listOf(matching), ranked.map { it.item })
        assertEquals(drama, ranked.single().reason.key)
        assertTrue(rank(items, default.setEnabled(false, now)).isEmpty())
    }

    @Test
    fun `source-only suggestions require independent works or an explicit preference`() {
        val titles = listOf(Candidate(5, emptyList()))
        val key = InterestKey.source(video, 21)
        assertTrue(rank(titles).isEmpty())
        assertEquals(key, rank(titles, default.choose(key, InterestChoice.MORE)).single().reason.key)
        val other = saved.copy(entryId = 2, genres = emptyList())
        assertEquals(key, rank(titles, signals = listOf(saved, other)).single().reason.key)
        assertTrue(rank(titles, default.choose(key, InterestChoice.EXCLUDE), listOf(saved, other)).isEmpty())
    }

    @Test
    fun `explicit exclusions win even if another tag strongly matches`() {
        val title = Candidate(7, listOf("Mystery", "Drama"))
        val prefs = default.choose(requireNotNull(InterestKey.genre(video, "Mystery")), InterestChoice.EXCLUDE)
        assertTrue(rank(listOf(title), prefs).isEmpty())
        assertTrue(rank(listOf(title), default.choose(InterestKey.source(video, 21), InterestChoice.EXCLUDE)).isEmpty())
    }

    @Test
    fun `equal evidence alternates topics and sources while preserving the original order of ties`() {
        val items = listOf(
            Candidate(7, listOf("Drama")),
            Candidate(8, listOf("Drama")),
            Candidate(9, listOf("Fantasy"), source = 29),
        )
        val signals = listOf(saved, saved.copy(entryId = 3, sourceId = 29, genres = listOf("Fantasy")))
        val original = items.toList()
        val ranked = rank(items, signals = signals)
        assertEquals(listOf(7L, 9L, 8L), ranked.map { it.item.id })
        assertEquals(9L, rank(items, default.choose(drama, InterestChoice.LESS), signals).first().item.id)
        assertEquals(original, items)
    }

    @Test
    fun `empty profile cannot produce pretend personalized rows`() {
        val many = (10L..70L).map { Candidate(it, listOf("Drama")) }
        assertTrue(rank(many, signals = emptyList()).isEmpty())
        assertEquals(12, rank(many).size)
    }
}
