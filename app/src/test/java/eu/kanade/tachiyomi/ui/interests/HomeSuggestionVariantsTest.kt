package eu.kanade.tachiyomi.ui.interests

import eu.kanade.tachiyomi.data.discovery.MangaHomeItem
import eu.kanade.tachiyomi.data.interests.HomeRecommender
import eu.kanade.tachiyomi.data.interests.InterestChoice
import eu.kanade.tachiyomi.data.interests.InterestEntry
import eu.kanade.tachiyomi.data.interests.InterestKey
import eu.kanade.tachiyomi.data.interests.InterestMedia
import eu.kanade.tachiyomi.data.interests.InterestPreferences
import eu.kanade.tachiyomi.data.interests.InterestProfile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.discovery.SourceHomeChoice
import tachiyomi.domain.discovery.SourceHomePresentation
import tachiyomi.domain.discovery.homePresentation
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga

class HomeSuggestionVariantsTest {
    private val video = InterestMedia.VIDEO
    private val reading = InterestMedia.MANGA
    private val primary = Anime.create().copy(
        id = 1,
        source = 10,
        title = "First",
        url = "/a",
        genre = listOf("Drama"),
    )
    private val other = primary.copy(id = 2, source = 20, title = "Other", url = "/b")
    private val first = MangaHomeItem(Manga.create().copy(id = 1, source = 10, genre = listOf("Drama")))
    private val second = first.manga.copy(id = 2, source = 20)
    private val vetoed = List(16) { "Drama" } + "  mYsTeRy  "

    private fun recommender(
        media: InterestMedia,
        privateSource: Long? = null,
        excludedSource: Long? = null,
        known: Set<InterestEntry> = emptySet(),
    ): HomeRecommender {
        val controls = InterestPreferences(enabled = true)
            .choose(requireNotNull(InterestKey.genre(media, "Drama")), InterestChoice.MORE)
            .choose(requireNotNull(InterestKey.genre(media, "Mystery")), InterestChoice.EXCLUDE)
        val settings = if (excludedSource == null) {
            controls
        } else {
            controls.choose(InterestKey.source(media, excludedSource), InterestChoice.EXCLUDE)
        }
        val profile = InterestProfile.build(emptyList(), settings, 100).copy(known = known)
        return HomeRecommender(profile) { _, source, genres -> source != privateSource && "adult" !in genres }
    }

    private fun merged(): Anime {
        val presentation = SourceHomePresentation(
            id = "event",
            choices = listOf(primary, other).map { SourceHomeChoice(it.id, it.source, it.title) },
        )
        return primary.copy(memo = presentation.attachTo(primary.memo))
    }

    @Test
    fun explicitExclusionsApplyToEveryGenreAndOnlyToTheChosenMedium() {
        val ranker = recommender(video)
        assertFalse(ranker.allows(video, primary.source, vetoed))
        assertTrue(ranker.allows(reading, primary.source, vetoed))
        val result = ranker.videoSuggestions(sequenceOf(primary.copy(genre = vetoed))) { it.id }
        assertTrue(result.isEmpty())
    }

    @Test
    fun aSeasonOfAKnownSeriesIsNotAnotherDiscovery() {
        val known = InterestEntry(video, primary.source, primary.id)
        val ranker = recommender(video, known = setOf(known))
        val season = primary.copy(id = 33L, parentId = primary.id)
        assertTrue(ranker.videoSuggestions(sequenceOf(season)) { it.id }.isEmpty())
    }

    @Test
    fun incompleteDuplicatesCannotConcealAnExclusionOrAFavorite() {
        val videos = recommender(video)
        val manga = recommender(reading)
        for (tags in listOf(vetoed, listOf("adult"))) {
            val excluded = primary.copy(genre = tags)
            assertTrue(videos.videoSuggestions(sequenceOf(primary, excluded)) { it.id }.isEmpty())
            val duplicate = first.copy(manga = first.manga.copy(genre = tags))
            assertTrue(manga.mangaSuggestions(sequenceOf(duplicate, first)).isEmpty())
        }
        val saved = first.copy(manga = first.manga.copy(favorite = true))
        assertTrue(manga.mangaSuggestions(sequenceOf(first, saved)).isEmpty())
        val alternate = first.copy(sourceVariants = listOf(MangaHomeItem(second).variant()))
        val blocked = MangaHomeItem(second.copy(favorite = true))
        assertTrue(manga.mangaSuggestions(sequenceOf(alternate, blocked)).isEmpty())
        assertTrue(videos.videoSuggestions(sequenceOf(primary, primary.copy(favorite = true))) { it.id }.isEmpty())
    }

    @Test
    fun anIneligibleOrKnownVideoEditionBlocksTheWholeMergedSuggestion() {
        val card = merged()
        val seen = InterestEntry(video, other.source, other.id)
        for (ranker in listOf(
            recommender(video, privateSource = other.source),
            recommender(video, excludedSource = other.source),
            recommender(video, known = setOf(seen)),
        )) {
            assertTrue(ranker.videoSuggestions(sequenceOf(card)) { primary.id }.isEmpty())
        }
        val ranker = recommender(video)
        val disallowed = listOf(
            other.copy(favorite = true),
            other.copy(genre = vetoed),
            other.copy(genre = listOf("adult")),
        )
        for (edition in disallowed) {
            assertTrue(ranker.videoSuggestions(sequenceOf(card, edition)) { primary.id }.isEmpty())
        }
    }

    @Test
    fun scoreThePreferredEditionAtTheOriginalPositionWithoutMutatingTheEditorialCard() {
        val card = merged()
        val next = primary.copy(id = 3, url = "/c")
        val ranker = recommender(video)
        val result = ranker.videoSuggestions(sequenceOf(card, next, other)) { other.id }
        assertEquals(listOf(other.id, next.id), result.map { it.item.id })
        assertEquals(other.title, result.first().item.title)
        assertEquals(2, card.homePresentation?.choices?.size)
        val same = ranker.videoSuggestions(sequenceOf(card)) { primary.id }.single().item
        assertEquals("event", same.homePresentation?.id)
        assertTrue(same.homePresentation?.choices?.isEmpty() == true)
        assertEquals(2, card.homePresentation?.choices?.size)
        assertTrue(ranker.videoSuggestions(sequenceOf(card)) { other.id }.isEmpty())
        val unrelated = other.copy(genre = listOf("History"))
        assertTrue(ranker.videoSuggestions(sequenceOf(card, unrelated)) { other.id }.isEmpty())
    }

    @Test
    fun mangaChecksEveryVersionIncludingItsOwnTagsAndLibraryState() {
        fun merged(edition: Manga) = first.copy(sourceVariants = listOf(MangaHomeItem(edition).variant()))
        val ranker = recommender(reading)
        assertEquals(first.manga, ranker.mangaSuggestions(sequenceOf(merged(second))).single().item.manga)
        for (edition in listOf(second.copy(favorite = true), second.copy(genre = vetoed))) {
            assertTrue(ranker.mangaSuggestions(sequenceOf(merged(edition))).isEmpty())
        }
        val read = InterestEntry(reading, second.source, second.id)
        for (restricted in listOf(
            recommender(reading, privateSource = second.source),
            recommender(reading, excludedSource = second.source),
            recommender(reading, known = setOf(read)),
        )) {
            assertTrue(restricted.mangaSuggestions(sequenceOf(merged(second))).isEmpty())
        }
    }

    @Test
    fun rejectedEditionsCannotCauseTheShelfToScanBeyondItsBudget() {
        val blocked = merged()
        val feed = sequence {
            repeat(HomeRecommender.MAX_CANDIDATES) { yield(blocked) }
            error("Read past the visible snapshot")
        }
        assertTrue(recommender(video, privateSource = other.source).videoSuggestions(feed) { it.id }.isEmpty())
    }
}
