package eu.kanade.tachiyomi.ui.discovery

import androidx.annotation.StringRes
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.discovery.SourceHomeSourceChoice
import tachiyomi.domain.discovery.SourceHomeGroup
import tachiyomi.domain.discovery.SourceHomeSectionRole
import tachiyomi.domain.entries.anime.model.Anime

internal const val EDITORIAL_RANKING_PERIODS_ROW = "editorial:ranking-periods"

internal enum class SourceHomeRankingPeriod(val sectionId: String, @StringRes val label: Int) {
    DAY("top-day", R.string.home_today),
    WEEK("top-week", R.string.source_home_editorial_ranking_week),
    MONTH("top-month", R.string.source_home_editorial_ranking_month),
    ALL("top-all", R.string.source_home_editorial_ranking_all),
    ;

    companion object {
        fun forSection(id: String) = entries.firstOrNull { it.sectionId == id }
    }
}

/** Some older manifests publish the standard periods as independent sections. */
internal fun groupEditorialRankingPeriods(rows: List<SourceHomeGroup.Row>, title: String): List<SourceHomeGroup.Row> {
    val standalone = rows.mapNotNull { row ->
        val section = row.sections.singleOrNull()
        val period = section?.let { SourceHomeRankingPeriod.forSection(it.id) }
        if (section?.editorialRole != SourceHomeSectionRole.RANKING || section.group != null || period == null) {
            null
        } else {
            Triple(row, section, period)
        }
    }
    if (standalone.size < 2) return rows

    val members = standalone.map { it.first.id }.toSet()
    val group = SourceHomeGroup.Row(
        EDITORIAL_RANKING_PERIODS_ROW,
        title,
        standalone.sortedBy { it.third.ordinal }.map { it.second },
    )
    return rows.mapNotNull { row ->
        when (row.id) {
            standalone.first().first.id -> group
            in members -> null
            else -> row
        }
    }
}

/** Merged variants can name the same work while advertising different episodes. */
internal fun Anime.editorialEpisodeTarget(): String? = SourceHomeSourceChoice.episodeTarget(this, id)

/** A combined list has no implied global position. Keep only a source-supplied rank in that case. */
internal fun editorialRank(explicit: Int?, singleFeed: Boolean, index: Int): Int? =
    explicit?.takeIf { it > 0 } ?: (index + 1).takeIf { singleFeed && it > 0 }
