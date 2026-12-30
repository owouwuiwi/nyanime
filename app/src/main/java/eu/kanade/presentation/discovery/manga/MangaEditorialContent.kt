package eu.kanade.presentation.discovery.manga

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.discovery.PosterCard
import eu.kanade.presentation.discovery.RankedHomePoster
import eu.kanade.presentation.discovery.TitleInformationSheet
import eu.kanade.presentation.privacy.nsfwPrivacy
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.theme.cinemaHairline
import eu.kanade.presentation.theme.cinemaPanel
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.discovery.MangaHomeChapter
import eu.kanade.tachiyomi.data.discovery.MangaHomeItem
import it.lorelore.nyanime.presentation.design.components.ActivityIndicator
import tachiyomi.domain.discovery.SourceHomeSection
import tachiyomi.domain.discovery.SourceHomeSectionRole
import tachiyomi.domain.entries.manga.model.Manga
import androidx.compose.ui.res.stringResource as androidStringResource

internal data class MangaEditorialGroup(
    val key: String,
    val variants: List<SourceHomeSection>,
) {
    val role get() = variants.first().editorialRole
    val title get() = variants.first().group?.title?.takeIf { variants.size > 1 } ?: variants.first().title
}

internal fun mangaEditorialGroups(sections: List<SourceHomeSection>): List<MangaEditorialGroup> =
    sections.groupBy { section ->
        section.group?.let { "group:${section.editorialRole.name}:${it.id}" } ?: "section:${section.id}"
    }.map { (key, sections) ->
        MangaEditorialGroup(key, sections)
    }.sortedBy { it.role.ordinal }

/** Limit only the inline preview. A row is always complete, even on a wide screen. */
internal fun recentTitleCount(count: Int, columns: Int, expanded: Boolean): Int {
    val preview = if (columns == 1) 3 else columns * 2
    return if (expanded) count else minOf(count, preview)
}

@Composable
internal fun MangaEditorialUpdateCard(
    item: MangaHomeItem,
    sourceLabel: String,
    availableSourceIds: Set<Long>,
    opening: String?,
    onTitle: (Manga) -> Unit,
    onChapter: (MangaHomeChapter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth().nsfwPrivacy(item.manga),
        shape = RoundedCornerShape(18.dp),
        color = colors.cinemaPanel,
        border = colors.cinemaHairline,
    ) {
        Column(Modifier.padding(10.dp)) {
            val openTitle = { onTitle(item.manga) }
            var information by remember(item.key) { mutableStateOf(false) }
            if (information) {
                TitleInformationSheet(
                    title = item.manga.title,
                    metadata = item.presentation?.badges.orEmpty().joinToString(" · "),
                    description = item.subtitle(sourceLabel),
                    onDismiss = { information = false },
                    onOpen = openTitle,
                    cover = item.manga,
                    mangaVariants = item.alternateSources,
                )
            }
            Surface(
                modifier = Modifier.combinedClickable(
                    role = Role.Button,
                    onClick = openTitle,
                    onLongClick = { information = true },
                    onLongClickLabel = androidStringResource(R.string.home_title_information, item.manga.title),
                ),
                shape = RoundedCornerShape(12.dp),
                color = colors.cinemaPanel,
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val artwork = remember(item.manga) { item.manga.copy(favorite = false) }
                    Artwork(artwork, null, Modifier.width(52.dp), animated = false)
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            item.manga.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (sourceLabel.isNotBlank()) {
                            Text(
                                sourceLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (item.sourceVariants.isNotEmpty()) {
                MangaKnownSourceAction(
                    item,
                    sourceLabel,
                    availableSourceIds,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 4.dp),
                    onOpen = onTitle,
                )
            }
            val chapters = item.presentation?.chapters
            val visibleChapters = remember(chapters) { chapters.orEmpty().distinctBy { it.url }.take(3) }
            if (visibleChapters.isNotEmpty()) {
                BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    val cellWidth = 136.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
                    if (visibleChapters.size > 1 && maxWidth >= cellWidth * visibleChapters.size) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            visibleChapters.forEach { chapter ->
                                MangaEditorialChapter(chapter, opening, Modifier.weight(1f)) { onChapter(chapter) }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            visibleChapters.forEach { chapter ->
                                MangaEditorialChapter(chapter, opening, Modifier.fillMaxWidth()) { onChapter(chapter) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MangaEditorialChapter(
    chapter: MangaHomeChapter,
    opening: String?,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val pending = opening == chapter.url
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = opening == null,
        shape = RoundedCornerShape(12.dp),
        color = if (chapter.isNew) colors.primaryContainer.copy(alpha = .65f) else colors.surfaceContainer,
        contentColor = colors.onSurface,
        modifier = modifier,
    ) {
        Row(
            Modifier.heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    chapter.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val detail = when {
                    pending -> androidStringResource(R.string.reading_home_opening)
                    chapter.isNew -> {
                        val newLabel = androidStringResource(R.string.reading_home_new)
                        chapter.date?.takeIf { it.isNotBlank() }?.let { "$newLabel · $it" } ?: newLabel
                    }
                    else -> chapter.date
                }
                if (!detail.isNullOrBlank()) {
                    Text(
                        detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (chapter.isNew && !pending) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (pending) {
                ActivityIndicator(Modifier.size(18.dp))
            } else {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
internal fun MangaEditorialShelfCard(
    item: MangaHomeItem,
    onTitle: (Manga) -> Unit,
    modifier: Modifier = Modifier,
    ranking: Boolean = false,
    sourceLabel: String = "",
) {
    if (LocalCinemaGlass.current) {
        RankedHomePoster(item.presentation?.rank, modifier.nsfwPrivacy(item.manga)) {
            PosterCard(
                title = item.manga.title,
                cover = item.manga,
                subtitle = item.subtitle(sourceLabel),
                onClick = { onTitle(item.manga) },
                badges = item.presentation?.badges.orEmpty(),
                mangaVariants = item.alternateSources,
            )
        }
        return
    }
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = { onTitle(item.manga) },
        modifier = modifier.width(144.dp).nsfwPrivacy(item.manga),
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceContainerLow,
    ) {
        Column {
            Box {
                val artwork = remember(item.manga) { item.manga.copy(favorite = false) }
                Artwork(artwork, null, Modifier.fillMaxWidth(), animated = false)
                item.presentation?.rank?.let { rank ->
                    Surface(
                        color = colors.primaryContainer,
                        contentColor = colors.onPrimaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                    ) {
                        Text(
                            androidStringResource(R.string.manga_editorial_rank, rank),
                            Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Column(
                Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    item.manga.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val metadata = item.presentation?.let {
                    if (ranking) {
                        it.details.firstOrNull() ?: it.badges.firstOrNull()
                    } else {
                        it.badges.firstOrNull() ?: it.details.firstOrNull()
                    }
                }
                if (!metadata.isNullOrEmpty()) {
                    Text(
                        metadata,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (ranking && sourceLabel.isNotBlank()) {
                    Text(
                        sourceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun MangaHomeItem.subtitle(sourceLabel: String): String =
    (presentation?.details.orEmpty() + sourceLabel).filter(String::isNotBlank).joinToString("\n")
