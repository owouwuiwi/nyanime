package eu.kanade.presentation.components.releases

import eu.kanade.tachiyomi.data.releases.ReleaseAgendaItem
import eu.kanade.tachiyomi.data.releases.ReleaseMedium
import kotlinx.collections.immutable.toImmutableMap
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class ReleaseAgendaIndex private constructor(
    releasesByDate: Map<LocalDate, List<ReleaseAgendaTimeline.Row.Release>>,
) {
    constructor(items: List<ReleaseAgendaItem>) : this(
        indexByDate(items, ZoneId.systemDefault()),
    )

    val events = releasesByDate.mapValues { (_, releases) -> releases.size }.toImmutableMap()
    internal val isEmpty = releasesByDate.isEmpty()
    private val rowsByDate = releasesByDate.mapValues { (date, releases) ->
        buildList<ReleaseAgendaTimeline.Row> {
            add(ReleaseAgendaTimeline.Row.Day(date))
            addAll(releases)
        }
    }
    internal val rows = rowsByDate.values.flatten()

    internal fun rowsOn(date: LocalDate): List<ReleaseAgendaTimeline.Row> = rowsByDate[date] ?: emptyDay(date)

    companion object {
        internal val Empty = ReleaseAgendaIndex(emptyList())

        internal fun byMedium(
            items: List<ReleaseAgendaItem>,
            scope: ReleaseMedium?,
            zone: ZoneId,
        ): Map<ReleaseMedium?, ReleaseAgendaIndex> {
            val releasesByDate = indexByDate(items, zone)
            if (scope != null) return mapOf(scope to ReleaseAgendaIndex(releasesByDate))
            return buildMap {
                put(null, ReleaseAgendaIndex(releasesByDate))
                ReleaseMedium.entries.forEach { medium ->
                    val dates = buildMap {
                        releasesByDate.forEach { (date, releases) ->
                            val matches = releases.filter { it.item.medium == medium }
                            if (matches.isNotEmpty()) put(date, matches)
                        }
                    }
                    put(medium, ReleaseAgendaIndex(dates))
                }
            }
        }

        private fun indexByDate(items: List<ReleaseAgendaItem>, zone: ZoneId) =
            items.sortedWith(compareBy({ it.at }, { it.key }))
                .asSequence()
                .map { ReleaseAgendaTimeline.Row.Release(it, Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate()) }
                .groupBy { it.date }
                .toSortedMap()
    }
}

/** Local, chronological rows. Empty anchor days remain reachable without inventing releases. */
internal class ReleaseAgendaTimeline(
    private val index: ReleaseAgendaIndex,
    today: LocalDate,
    focusDate: LocalDate = today,
) {
    sealed interface Row {
        val key: String
        val date: LocalDate

        data class Day(override val date: LocalDate) : Row {
            override val key = "day-$date"
        }

        data class Release(val item: ReleaseAgendaItem, override val date: LocalDate = item.date) : Row {
            override val key = "release-${item.key}"
        }

        data class Empty(override val date: LocalDate) : Row {
            override val key = "empty-$date"
        }
    }

    val rows: List<Row> = index.rows.withEmptyDay(today).withEmptyDay(focusDate)

    fun rowsOn(date: LocalDate): List<Row> = index.rowsOn(date)

    fun indexOf(date: LocalDate): Int = rows.dayIndex(date).coerceAtLeast(0)

    fun terminalEmptyDay(focusDate: LocalDate): LocalDate? {
        val empty = rows.lastOrNull() as? Row.Empty ?: return null
        return empty.date.takeIf { it == focusDate }
    }
}

private fun emptyDay(date: LocalDate) = listOf(ReleaseAgendaTimeline.Row.Day(date), ReleaseAgendaTimeline.Row.Empty(date))

private fun List<ReleaseAgendaTimeline.Row>.dayIndex(date: LocalDate) = binarySearch { row ->
    val order = row.date.compareTo(date)
    if (order == 0 && row !is ReleaseAgendaTimeline.Row.Day) 1 else order
}

/** Keep the snapshot rows shared when the selected date has no releases. */
private fun List<ReleaseAgendaTimeline.Row>.withEmptyDay(date: LocalDate): List<ReleaseAgendaTimeline.Row> {
    val index = dayIndex(date)
    if (index >= 0) return this
    val insertion = -index - 1
    val added = emptyDay(date)
    return object : AbstractList<ReleaseAgendaTimeline.Row>() {
        override val size = this@withEmptyDay.size + added.size

        override fun get(index: Int) = when {
            index < insertion -> this@withEmptyDay[index]
            index < insertion + added.size -> added[index - insertion]
            else -> this@withEmptyDay[index - added.size]
        }
    }
}
