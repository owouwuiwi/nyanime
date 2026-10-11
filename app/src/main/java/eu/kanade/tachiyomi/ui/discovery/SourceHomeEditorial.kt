package eu.kanade.tachiyomi.ui.discovery

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.discovery.HomeSkeleton
import eu.kanade.presentation.discovery.SkeletonBlock
import eu.kanade.presentation.discovery.SourceHomeArtwork
import eu.kanade.presentation.privacy.nsfwPrivacy
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.discovery.SourceHomeSourceChoice
import tachiyomi.domain.discovery.SourceHomeGroup
import tachiyomi.domain.discovery.SourceHomeSectionRole
import tachiyomi.domain.discovery.homePresentation
import tachiyomi.domain.entries.anime.model.Anime

private val EditorialCoverShape = RoundedCornerShape(10.dp)
private val EditorialCardShape = RoundedCornerShape(20.dp)
private val EditorialCoverSize = 43.dp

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

@Composable
internal fun SourceHomeEditorialPlaceholder(count: Int) {
    HomeSkeleton {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(count) {
                Surface(
                    shape = EditorialCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SkeletonBlock(Modifier.size(EditorialCoverSize, 62.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            SkeletonBlock(Modifier.fillMaxWidth(.56f).height(16.dp))
                            SkeletonBlock(Modifier.fillMaxWidth(.35f).height(12.dp))
                        }
                    }
                }
            }
        }
    }
}

/** A title opens its sheet; only a separate action can request an exact episode. */
@Composable
internal fun SourceHomeEditorialEntry(
    anime: Anime,
    sourceLabel: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    refreshKey: Int = 0,
    rank: Int? = null,
    onEpisode: (() -> Unit)? = null,
    onSources: (() -> Unit)? = null,
) {
    val presentation = remember(anime.memo) { anime.homePresentation }
    val detail = presentation?.details.orEmpty().firstOrNull()
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.nsfwPrivacy(anime),
        shape = EditorialCardShape,
        color = if (rank == 1) colors.primaryContainer else colors.surfaceContainerLow,
        contentColor = if (rank == 1) colors.onPrimaryContainer else colors.onSurface,
    ) {
        Row(
            Modifier.padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f)
                    .clip(EditorialCardShape)
                    .clickable(onClick = onOpen)
                    .heightIn(min = 77.dp)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (rank != null) {
                    Text(
                        text = rank.toString(),
                        modifier = Modifier.padding(start = 6.dp),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (rank == 1) colors.onPrimaryContainer else colors.primary,
                    )
                }
                Box(Modifier.size(EditorialCoverSize, 62.dp).clip(EditorialCoverShape)) {
                    SourceHomeArtwork(anime, Modifier.matchParentSize(), refreshKey = refreshKey)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        anime.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!detail.isNullOrBlank()) {
                        Text(
                            detail,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (sourceLabel.isNotBlank()) {
                        Text(
                            sourceLabel,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (onSources != null) {
                IconButton(onClick = onSources) {
                    Icon(Icons.Outlined.SwapHoriz, stringResource(R.string.home_content_sources))
                }
            }
            if (onEpisode != null) {
                FilledTonalIconButton(onClick = onEpisode, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        stringResource(R.string.source_home_editorial_play_episode_title, anime.title),
                    )
                }
            }
        }
    }
}
