package eu.kanade.tachiyomi.data.discovery

import java.util.Locale

/** Uses the history already available to this Home and leaves editorial order intact on a cold start. */
internal class HomeViewingSignals private constructor(
    private val preferredEpisode: Long?,
    private val affinities: Map<String, Double>,
) {
    val resumeFirst: Boolean get() = preferredEpisode != null

    fun rankResume(items: List<LocalHomeItem>): List<LocalHomeItem> {
        if (preferredEpisode == null) return items
        val index = items.indexOfFirst { it.episode.id == preferredEpisode }
        if (index <= 0) return items
        return items.toMutableList().apply { add(0, removeAt(index)) }
    }

    fun <T> rankFeatured(items: List<T>, genres: (T) -> List<String>): List<T> {
        if (affinities.isEmpty()) return items
        return items.sortedByDescending { item ->
            val tags = normalizedGenres(genres(item))
            // An item with a long list of tags should not outrank a closer match.
            tags.sumOf { affinities[it] ?: 0.0 } / tags.size.coerceAtLeast(1)
        }
    }

    companion object {
        private const val DAY_MILLIS = 86_400_000L
        private const val RESUME_DAYS = 7
        private const val INTEREST_DAYS = 30

        fun fromHistory(items: List<LocalHomeItem>, now: Long, personalized: Boolean): HomeViewingSignals {
            if (!personalized) return HomeViewingSignals(null, emptyMap())
            var preferredEpisode: Long? = null
            var latestResumeAt = 0L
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
                if (resumed && age <= RESUME_DAYS * DAY_MILLIS && watchedAt > latestResumeAt) {
                    preferredEpisode = episode.id
                    latestResumeAt = watchedAt
                }
                if (age > INTEREST_DAYS * DAY_MILLIS) return@forEach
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
            return HomeViewingSignals(preferredEpisode, affinities)
        }
    }
}

private fun normalizedGenres(genres: List<String>): Set<String> =
    genres.mapNotNullTo(mutableSetOf()) { it.trim().lowercase(Locale.ROOT).takeIf(String::isNotEmpty) }
