package it.lorelore.nyanime.presentation.library

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.discovery.HomeMediaAction
import eu.kanade.presentation.discovery.SourceHomeArtwork
import eu.kanade.presentation.motion.ModernMotion
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.motion.posterForeground
import eu.kanade.presentation.motion.posterOpen
import eu.kanade.presentation.motion.posterSource
import eu.kanade.presentation.motion.rememberPosterSource
import eu.kanade.presentation.privacy.nsfwPrivacy
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.theme.cinemaHairline
import eu.kanade.presentation.theme.cinemaPanel
import eu.kanade.tachiyomi.R
import it.lorelore.nyanime.presentation.components.QuietActionIconButton
import it.lorelore.nyanime.presentation.design.components.ActivityIndicator
import tachiyomi.domain.entries.EntryCover

/** The same row is used by All, Anime and Manga. No provider policy or image-derived palette. */
@Composable
internal fun LibraryEntryRow(
    title: String,
    cover: EntryCover,
    progress: String?,
    fraction: Float?,
    status: String,
    news: Boolean,
    manga: Boolean,
    downloads: Long,
    downloading: Boolean,
    selected: Boolean,
    labels: List<String>?,
    onOpen: () -> Unit,
    onLongClick: () -> Unit,
    onContinue: (() -> Unit)?,
    onDownload: (() -> Unit)?,
    modifier: Modifier = Modifier,
    mediumLabel: String? = null,
    posterTransition: Boolean = true,
) {
    val cinema = LocalCinemaGlass.current
    val poster = rememberPosterSource(cover)
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(18.dp)
    val motion = appMotionEnabled()
    val container by animateColorAsState(
        when {
            selected -> MaterialTheme.colorScheme.secondaryContainer
            cinema -> MaterialTheme.colorScheme.cinemaPanel
            news -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = .22f)
            else -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = .7f)
        },
        tween(if (motion) ModernMotion.RESIZE_MILLIS else 0),
        label = "library-entry-surface",
    )
    val largeText = LocalDensity.current.fontScale > 1.2f || LocalConfiguration.current.screenWidthDp < 340
    val coverWidth = if (largeText) 76.dp else 92.dp
    val medium = if (manga) R.string.library_medium_manga else R.string.library_medium_anime
    val colors = MaterialTheme.colorScheme
    val secondary = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
    Surface(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp).nsfwPrivacy(cover, labels)
            .semantics { this.selected = selected }
            .combinedClickable(
                role = Role.Button,
                onClick = if (posterTransition) posterOpen(poster, title, onOpen) else onOpen,
                onLongClick = onLongClick,
            ),
        shape = shape,
        color = container,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
        border = when {
            selected -> BorderStroke(2.dp, accent)
            cinema -> colors.cinemaHairline
            else -> null
        },
    ) {
        // Enlarging the text must not stretch a portrait into a strip along the entire row.
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.width(coverWidth).aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(11.dp)).posterSource(poster),
            ) {
                SourceHomeArtwork(
                    cover,
                    Modifier.fillMaxSize(),
                    initialPainter = poster.painter,
                    animateAppearance = false,
                    onPainterReady = { poster.painter = it },
                )
                if (selected) {
                    Icon(
                        Icons.Filled.Check,
                        null,
                        Modifier.padding(8.dp).background(accent, CircleShape).padding(5.dp).size(18.dp),
                        tint = colors.onPrimary,
                    )
                }
            }
            Column(
                Modifier.weight(1f).posterForeground(poster).padding(
                    start = 12.dp,
                    end = 8.dp,
                    top = 4.dp,
                    bottom = 4.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    mediumLabel ?: stringResource(medium),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = secondary,
                )
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = if (largeText) 3 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        !news || selected -> secondary
                        cinema -> colors.onPrimaryContainer
                        else -> accent
                    },
                    fontWeight = if (news) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                progress?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelMedium,
                        color = secondary,
                    )
                }
                if (downloads > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Download,
                            null,
                            Modifier.size(14.dp),
                            tint = secondary,
                        )
                        Text(
                            stringResource(R.string.library_downloaded_count, downloads),
                            style = MaterialTheme.typography.labelSmall,
                            color = secondary,
                        )
                    }
                }
                fraction?.takeIf { it.isFinite() }?.let {
                    LibraryEntryProgress(fraction = it, motion = motion)
                }
                if (largeText && (onContinue != null || onDownload != null)) {
                    Row {
                        LibraryRowActions(title, manga, downloading, onContinue, onDownload)
                    }
                }
            }
            if (!largeText && (onContinue != null || onDownload != null)) {
                Column(
                    Modifier.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    LibraryRowActions(title, manga, downloading, onContinue, onDownload)
                }
            }
        }
    }
}

@Composable
private fun LibraryRowActions(
    title: String,
    manga: Boolean,
    downloading: Boolean,
    onContinue: (() -> Unit)?,
    onDownload: (() -> Unit)?,
) {
    if (onContinue != null) {
        val label = if (manga) R.string.library_shelf_continue_reading else R.string.library_shelf_continue_watching
        val description = stringResource(R.string.library_item_action, stringResource(label), title)
        if (LocalCinemaGlass.current) {
            IconButton(onClick = onContinue, modifier = Modifier.semantics { contentDescription = description }) {
                HomeMediaAction(manga)
            }
        } else {
            QuietActionIconButton(
                icon = if (manga) Icons.Outlined.AutoStories else Icons.Filled.PlayArrow,
                contentDescription = description,
                onClick = onContinue,
            )
        }
    }
    if (onDownload != null) {
        val label = if (downloading) R.string.download_hub_in_progress else R.string.library_shelf_download_all
        val description = stringResource(R.string.library_item_action, stringResource(label), title)
        IconButton(
            onClick = onDownload,
            enabled = !downloading,
            modifier = Modifier.size(48.dp).semantics { contentDescription = description },
        ) {
            if (downloading) {
                ActivityIndicator(Modifier.size(18.dp))
            } else {
                Icon(
                    Icons.Outlined.Download,
                    null,
                    Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LibraryEntryProgress(fraction: Float, motion: Boolean) {
    val progress by animateFloatAsState(
        fraction.coerceIn(0f, 1f),
        tween(if (motion) ModernMotion.RESIZE_MILLIS else 0),
        label = "library-entry-progress",
    )
    val colors = MaterialTheme.colorScheme
    // Read the animated fraction in draw only, avoiding recomposition and layout on every frame.
    Canvas(Modifier.fillMaxWidth().padding(top = 2.dp).height(3.dp).clip(CircleShape)) {
        drawRect(colors.surfaceContainerHighest)
        val width = size.width * progress
        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
        drawRect(colors.primary, Offset(x, 0f), Size(width, size.height))
    }
}
