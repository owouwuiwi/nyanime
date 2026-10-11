package eu.kanade.tachiyomi.data.interests

/** An ephemeral list of already visible labels. A card cannot introduce arbitrary profile keys. */
internal data class InterestTitle(
    val media: InterestMedia,
    val sourceId: Long,
    val genres: List<String>,
    val variants: List<Variant> = emptyList(),
) {
    data class Variant(val sourceId: Long, val genres: List<String>)

    fun controls(
        state: HomeInterestState,
        eligible: (InterestMedia, Long, List<String>) -> Boolean,
    ): List<Interest> {
        if (!state.personalized ||
            !eligible(media, sourceId, genres) ||
            variants.any { !eligible(media, it.sourceId, it.genres) }
        ) {
            return emptyList()
        }
        val labels = linkedMapOf<InterestKey, String>()
        for (genre in genres) {
            val key = InterestKey.genre(media, genre) ?: continue
            labels.putIfAbsent(key, genre.trim())
            if (labels.size >= 16) break
        }
        labels[InterestKey.source(media, sourceId)] = ""
        return labels.map { (key, label) ->
            state.profile.topics[key] ?: Interest(key, label, InterestChoice.AUTO, 0.0, 0, 0, 0L, 0)
        }
    }
}
