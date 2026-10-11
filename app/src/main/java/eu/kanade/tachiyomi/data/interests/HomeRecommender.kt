package eu.kanade.tachiyomi.data.interests

import kotlin.math.min
import kotlin.math.sqrt

internal data class Suggestion<T>(
    val item: T,
    val reason: Interest,
    val matches: List<Interest>,
)

/**
 * Ranks a bounded snapshot of the current feed. It cannot search, load sections, or call a provider.
 * The order supplied by the source breaks ties. The source's rankings and dates are never rewritten.
 */
internal class HomeRecommender(
    private val profile: InterestProfile,
    private val eligible: (InterestMedia, Long, List<String>) -> Boolean,
) {
    companion object {
        const val MAX_CANDIDATES = 360
    }

    private val exclusions = profile.topics.values.asSequence()
        .filter { it.choice == InterestChoice.EXCLUDE }
        .mapTo(hashSetOf()) { it.key }

    /** The scoring limit applies to positive signals only. An explicit veto always wins. */
    fun allows(media: InterestMedia, sourceId: Long, genres: List<String>): Boolean {
        if (!eligible(media, sourceId, genres)) return false
        if (exclusions.isEmpty()) return true
        if (InterestKey.source(media, sourceId) in exclusions) return false
        return genres.none { genre -> InterestKey.genre(media, genre)?.let(exclusions::contains) == true }
    }

    /** Also check other versions of the same work, even if a different one is presented. */
    fun allowsCandidate(entry: InterestEntry, genres: List<String>, saved: Boolean): Boolean =
        entry.entryId > 0 && !saved && entry !in profile.known && allows(entry.media, entry.sourceId, genres)

    fun <T> suggest(
        media: InterestMedia,
        candidates: Sequence<T>,
        entry: (T) -> InterestEntry,
        genres: (T) -> List<String>,
        saved: (T) -> Boolean,
        key: (T) -> String,
        limit: Int = 12,
    ): List<Suggestion<T>> {
        if (profile.topics.isEmpty() || limit <= 0) return emptyList()
        val distinct = hashSetOf<String>()
        val pool = candidates.take(MAX_CANDIDATES).mapNotNull { item ->
            val identity = entry(item)
            if (identity.media != media) return@mapNotNull null
            val tags = genres(item)
            if (!allowsCandidate(identity, tags, saved(item))) return@mapNotNull null
            val match = score(identity, tags) ?: return@mapNotNull null
            if (!distinct.add(key(item))) return@mapNotNull null
            Candidate(item, identity, match)
        }.toMutableList()

        val result = mutableListOf<Suggestion<T>>()
        val genresSeen = mutableMapOf<InterestKey, Int>()
        val sourcesSeen = mutableMapOf<Long, Int>()
        // Penalize repetition gradually so a sole eligible genre or source can still fill the shelf.
        while (result.size < limit && pool.isNotEmpty()) {
            val winner = pool.indices.maxBy { index ->
                val candidate = pool[index]
                val sharedGenre = genresSeen[candidate.match.reason.key] ?: 0
                val sharedSource = sourcesSeen[candidate.entry.sourceId] ?: 0
                candidate.match.score / (1 + sharedGenre * .55 + sharedSource * .20)
            }
            val best = pool.removeAt(winner)
            val reason = best.match.reason
            result += Suggestion(best.item, reason, best.match.matches)
            genresSeen[reason.key] = (genresSeen[reason.key] ?: 0) + 1
            sourcesSeen[best.entry.sourceId] = (sourcesSeen[best.entry.sourceId] ?: 0) + 1
        }
        return result
    }

    private fun score(entry: InterestEntry, genres: List<String>): Match? {
        val tags = genres.asSequence().take(16).mapNotNull { InterestKey.genre(entry.media, it) }.toSet()
        val source = profile.topics[InterestKey.source(entry.media, entry.sourceId)]
        val matches = tags.mapNotNull { profile.topics[it] }
        val interested = matches.filter { it.choice != InterestChoice.LESS }.sortedByDescending { it.strength }
        val principal = interested.firstOrNull()
        val sourceMatch = source?.takeIf {
            it.choice == InterestChoice.MORE || (it.choice == InterestChoice.AUTO && it.works >= 2)
        }
        // A single saved title is not enough to recommend a whole source.
        val reason = principal ?: sourceMatch ?: return null
        val genreScore = interested.take(3).sumOf { it.strength } / sqrt(tags.size.coerceAtLeast(1).toDouble())
        val sourceScore = when (sourceMatch?.choice) {
            InterestChoice.MORE -> sourceMatch.strength * .6
            InterestChoice.AUTO -> min(.65, sourceMatch.strength * .22)
            else -> 0.0
        }
        val penalty = if (matches.any { it.choice == InterestChoice.LESS } || source?.choice == InterestChoice.LESS) {
            .25
        } else {
            1.0
        }
        val total = (genreScore + sourceScore) * penalty
        if (total < .10) return null
        return Match(total, reason, interested.take(3) + listOfNotNull(sourceMatch))
    }

    private data class Match(val score: Double, val reason: Interest, val matches: List<Interest>)
    private data class Candidate<T>(val item: T, val entry: InterestEntry, val match: Match)
}
