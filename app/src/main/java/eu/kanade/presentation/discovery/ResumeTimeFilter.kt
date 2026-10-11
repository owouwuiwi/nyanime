package eu.kanade.presentation.discovery

import eu.kanade.tachiyomi.data.discovery.LocalHomeItem

private val timeLimits = listOf(5, 10, 15, 20, 30, 45, 60)

/** Both legacy episode fields store milliseconds. Round up so even a partial minute must fit. */
internal val LocalHomeItem.remainingVideoMinutes: Long?
    get() {
        val duration = episode.totalSeconds
        val position = forcedStartPositionMs ?: episode.lastSecondSeen
        if (episode.seen || position < 0 || position >= duration) return null
        return (duration - position - 1) / 60_000L + 1
    }

internal data class ResumeTimeFilter(
    val limits: List<Int>,
    val selected: Int?,
    val visible: List<LocalHomeItem>,
)

/** Work only with the eligible Home entries. Never turn a missing duration into a short episode. */
internal fun resumeTimeFilter(entries: List<LocalHomeItem>, requested: Int?): ResumeTimeFilter {
    val minutes = entries.mapNotNull { it.remainingVideoMinutes }
    // The sets are nested. Keep the shortest useful limit for each distinct result.
    val limits = timeLimits
        .groupBy { limit -> minutes.count { it <= limit } }
        .filterKeys { it in 1 until entries.size }
        .values.map { choices -> choices.firstOrNull { it == requested } ?: choices.first() }
    val selected = requested?.takeIf { it in limits }
    val visible = if (selected == null) {
        entries
    } else {
        entries.filter { item -> item.remainingVideoMinutes?.let { it <= selected } == true }
    }
    return ResumeTimeFilter(limits, selected, visible)
}
