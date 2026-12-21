package eu.kanade.tachiyomi.data.discovery

import tachiyomi.domain.entries.anime.model.Anime
import java.util.Locale

/** Uses the history already available to this Home and leaves editorial order intact on a cold start. */
internal class HomeViewingSignals private constructor(
    private val preferredEpisode: Long?,
    private val interrupted: Map<Long, LocalHomeItem>,
    private val affinities: Map<String, Double>,
    private val canResume: (Anime) -> Boolean,
    private val allowed: (Anime) -> Boolean = { true },
    private val eligibleLabels: (List<String>) -> Boolean = { true },
) {
    val resumeFirst: Boolean get() = preferredEpisode != null

    /** Only an interruption of this exact local entry can replace the source's suggested episode. */
    fun resumeFor(animeId: Long): LocalHomeItem? = interrupted[animeId]

    /**
     * Older feeds could store two local ids when the same title loaded in parallel.
     * Only the displayed edition has a concrete entry URL. Never cross a selected
     * source, a season, or a privacy boundary by matching a title or a catalogue id.
     */
    fun resumeFor(card: Anime, selectedId: Long): LocalHomeItem? {
        if (selectedId <= 0) return null
        if (selectedId != card.id) return resumeFor(selectedId)
        if (!canResume(card)) return null
        resumeFor(selectedId)?.let { return it.takeIf { item -> item.anime.source == card.source } }
        if (card.url.isBlank()) return null
        return interrupted.values.asSequence().filter {
            it.anime.source == card.source && it.anime.url == card.url && it.anime.parentId == card.parentId
        }.maxByOrNull { it.lastWatchedAt ?: 0L }
    }

    fun rankResume(items: List<LocalHomeItem>): List<LocalHomeItem> {
        if (preferredEpisode == null) return items
        val index = items.indexOfFirst { it.episode.id == preferredEpisode }
        if (index <= 0) return items
        return items.toMutableList().apply { add(0, removeAt(index)) }
    }

    fun rankSourceFeatured(items: List<Anime>): List<Anime> =
        rankAllowed(items, allowed) { it.genre.orEmpty() }

    fun <T> rankFeatured(items: List<T>, genres: (T) -> List<String>): List<T> =
        rankAllowed(items, { true }, genres)

    private fun <T> rankAllowed(items: List<T>, canRank: (T) -> Boolean, genres: (T) -> List<String>): List<T> {
        if (affinities.isEmpty() || items.size < 2) return items
        // Normalize once per work. Stable ordering preserves the source's decisions when there is no signal.
        // Keep private, sensitive and explicitly excluded entries in their original editorial slots.
        val slots = mutableListOf<Int>()
        val ranked = items.mapIndexedNotNull { index, item ->
            if (!canRank(item)) return@mapIndexedNotNull null
            val labels = genres(item)
            if (!eligibleLabels(labels)) return@mapIndexedNotNull null
            slots += index
            val tags = normalizedGenres(labels)
            val score = tags.sumOf { affinities[it] ?: 0.0 } / tags.size.coerceAtLeast(1)
            Candidate(item, tags, score)
        }.sortedByDescending { it.score }.toMutableList()
        if (ranked.size < 2 || ranked.first().score == 0.0) return items

        // Interleave equally relevant genres in the first few slots. Never promote unrelated titles or
        // remove items. Limit the lookahead so a longer catalogue can't make this a quadratic sort.
        val limit = minOf(ranked.size, DIVERSITY_WINDOW)
        for (index in 1 until limit) {
            val current = ranked[index]
            if (current.score == 0.0) break
            if (current.genres != ranked[index - 1].genres) continue
            val alternative = (index + 1 until limit).firstOrNull {
                ranked[it].score >= current.score * MIN_RELATIVE_INTEREST && ranked[it].genres != current.genres
            } ?: continue
            ranked.add(index, ranked.removeAt(alternative))
        }
        return items.toMutableList().apply { slots.forEachIndexed { index, slot -> this[slot] = ranked[index].item } }
    }

    private data class Candidate<T>(val item: T, val genres: Set<String>, val score: Double)

    companion object {
        private const val DIVERSITY_WINDOW = 8
        private const val MIN_RELATIVE_INTEREST = .8
        private const val DAY_MILLIS = 86_400_000L
        private const val RESUME_DAYS = 7
        private const val INTEREST_DAYS = 30

        fun fromHistory(
            items: List<LocalHomeItem>,
            now: Long,
            personalized: Boolean,
            genreWeights: Map<String, Double>? = null,
            allowed: (Anime) -> Boolean = { true },
            eligibleLabels: (List<String>) -> Boolean = { true },
            personalizedAfter: Long = 0L,
            canResume: (Anime) -> Boolean = { personalized && allowed(it) && eligibleLabels(it.genre.orEmpty()) },
        ): HomeViewingSignals {
            var preferredEpisode: Long? = null
            var latestResumeAt = 0L
            val interrupted = mutableMapOf<Long, LocalHomeItem>()
            val affinities = mutableMapOf<String, Double>()
            items.forEach { item ->
                val watchedAt = item.lastWatchedAt?.takeIf { it in 1..now } ?: return@forEach
                val age = now - watchedAt
                val episode = item.episode
                val minimumProgress = (episode.totalSeconds / 12).coerceIn(5_000L, 45_000L)
                val resumed = !episode.seen &&
                    episode.totalSeconds > 0 &&
                    episode.lastSecondSeen >= minimumProgress &&
                    item.progress < .96f
                // The exact progress action belongs to this title, independently of suggestion rules.
                val id = item.anime.id
                val playable = resumed && id > 0 && episode.id > 0 && episode.animeId == id && canResume(item.anime)
                if (playable && watchedAt > (interrupted[id]?.lastWatchedAt ?: 0L)) {
                    interrupted[id] = item
                }
                if (!personalized ||
                    watchedAt <= personalizedAfter ||
                    !allowed(item.anime) ||
                    !eligibleLabels(item.anime.genre.orEmpty())
                ) {
                    return@forEach
                }
                if (playable && age <= RESUME_DAYS * DAY_MILLIS && watchedAt > latestResumeAt) {
                    preferredEpisode = episode.id
                    latestResumeAt = watchedAt
                }
                if (genreWeights != null || age > INTEREST_DAYS * DAY_MILLIS) return@forEach
                val engagement = when {
                    item.anime.favorite -> 3.0
                    item.previousEpisodeCompleted -> 2.0
                    resumed -> 1.0
                    else -> return@forEach
                }
                val weight = engagement / (1.0 + age.toDouble() / (7 * DAY_MILLIS))
                normalizedGenres(item.anime.genre.orEmpty()).forEach { genre ->
                    affinities[genre] = (affinities[genre] ?: 0.0) + weight
                }
            }
            return HomeViewingSignals(
                preferredEpisode,
                interrupted,
                if (personalized) genreWeights ?: affinities else emptyMap(),
                canResume,
                allowed,
                eligibleLabels,
            )
        }
    }
}

private fun normalizedGenres(genres: List<String>): Set<String> =
    genres.mapNotNullTo(mutableSetOf()) { it.trim().lowercase(Locale.ROOT).takeIf(String::isNotEmpty) }
