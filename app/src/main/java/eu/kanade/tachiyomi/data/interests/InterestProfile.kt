package eu.kanade.tachiyomi.data.interests

import kotlin.math.ln
import kotlin.math.pow

internal data class Interest(
    val key: InterestKey,
    val label: String,
    val choice: InterestChoice,
    val strength: Double,
    val favorites: Int,
    val engaged: Int,
    val lastActivity: Long,
    val works: Int,
)

internal data class InterestEntry(val media: InterestMedia, val sourceId: Long, val entryId: Long)

/** A transient projection of data already kept by the library. It is never sent back to an extension. */
internal data class InterestProfile(
    val topics: Map<InterestKey, Interest>,
    val known: Set<InterestEntry>,
) {
    companion object {
        val Empty = InterestProfile(emptyMap(), emptySet())
        private const val DAY_MS = 86_400_000.0

        fun build(
            signals: List<InterestSignal>,
            preferences: InterestPreferences,
            now: Long,
        ): InterestProfile {
            if (!preferences.enabled) return Empty
            val rules = preferences.rules.associateBy { it.key }
            val topics = linkedMapOf<InterestKey, Evidence>()
            val known = mutableSetOf<InterestEntry>()
            for (signal in signals) {
                val media = signal.media
                val entry = InterestEntry(media, signal.sourceId, signal.entryId)
                if (signal.entryId <= 0 || entry in known) continue
                val recent = listOfNotNull(signal.favoriteAt, signal.engagedAt)
                    .any { it > preferences.after && it <= now }
                if (!recent) continue
                known += entry
                signal.otherIds.forEach { id -> known += entry.copy(entryId = id) }
                val labels = linkedMapOf<InterestKey, String>()
                for (raw in signal.genres) {
                    val key = InterestKey.genre(media, raw) ?: continue
                    labels.putIfAbsent(key, raw.trim())
                    if (labels.size >= 16) break
                }
                labels[InterestKey.source(media, signal.sourceId)] = ""
                for ((key, label) in labels) {
                    val after = maxOf(preferences.after, rules[key]?.after ?: 0L)
                    val saved = signal.favoriteAt?.takeIf { it > after && it <= now }
                    val used = signal.engagedAt?.takeIf { it > after && it <= now }
                    if (saved == null && used == null) continue
                    val evidence = topics.getOrPut(key) { Evidence(label) }
                    val favorite = saved?.let { 1.5 * decay(it, now, 120) } ?: 0.0
                    val engagement = used?.let { (if (signal.completed) 2.0 else 1.0) * decay(it, now, 35) } ?: 0.0
                    // One long series and repeated visits to its episodes count as evidence for one work.
                    evidence.works++
                    evidence.weight += favorite + engagement
                    if (saved != null) evidence.favorites++
                    if (used != null) evidence.engaged++
                    evidence.latest = maxOf(evidence.latest, saved ?: 0L, used ?: 0L)
                }
            }
            for (rule in rules.values) {
                if (rule.choice != InterestChoice.AUTO) {
                    topics.putIfAbsent(rule.key, Evidence(rule.key.value))
                }
            }
            val profile = topics.mapValues { (key, evidence) ->
                val choice = rules[key]?.choice ?: InterestChoice.AUTO
                // Log compression prevents a large source from silencing a smaller, newer interest.
                val base = ln(1.0 + evidence.weight)
                val strength = when (choice) {
                    InterestChoice.MORE -> base + 2.0
                    InterestChoice.LESS -> base * .18
                    InterestChoice.EXCLUDE -> 0.0
                    InterestChoice.AUTO -> base
                }
                Interest(
                    key,
                    evidence.label,
                    choice,
                    strength,
                    evidence.favorites,
                    evidence.engaged,
                    evidence.latest,
                    evidence.works,
                )
            }
            return InterestProfile(profile, known)
        }

        private fun decay(at: Long, now: Long, halfLifeDays: Int): Double =
            .5.pow((now - at) / (DAY_MS * halfLifeDays))
    }

    private class Evidence(val label: String) {
        var weight = 0.0
        var works = 0
        var favorites = 0
        var engaged = 0
        var latest = 0L
    }
}
