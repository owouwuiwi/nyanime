package eu.kanade.presentation.discovery

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.motion.posterForeground
import eu.kanade.presentation.motion.posterOpen
import eu.kanade.presentation.motion.posterSource
import eu.kanade.presentation.motion.posterSourcePlaceholder
import eu.kanade.presentation.motion.rememberPosterSource
import eu.kanade.presentation.privacy.nsfwPrivacy
import eu.kanade.presentation.privacy.privacyRegion
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.theme.cinemaHairline
import eu.kanade.presentation.theme.cinemaPanel
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.discovery.LocalHomeItem
import eu.kanade.tachiyomi.ui.privacy.PrivacyArea
import tachiyomi.domain.discovery.SectionState
import java.util.Locale
import androidx.compose.ui.res.stringResource as androidStringResource

@Composable
internal fun homeContentAccent(manga: Boolean): Color = if (manga) {
    Color(0xFF7BC8DD)
} else {
    Color(0xFFF0A561)
}

@Composable
internal fun HomeResumeCard(
    title: String,
    subtitle: String,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    manga: Boolean = false,
    menu: (@Composable (() -> Unit) -> Unit)? = null,
    artwork: @Composable (Modifier) -> Unit,
) {
    val cinema = LocalCinemaGlass.current
    val colors = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    Surface(
        onClick = onResume,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (cinema) colors.cinemaPanel else colors.surfaceContainerLow,
        border = if (cinema) colors.cinemaHairline else null,
    ) {
        Row(
            Modifier.heightIn(min = homeResumeCardHeight())
                .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(48.dp).height(68.dp).clip(RoundedCornerShape(8.dp))) { artwork(Modifier.fillMaxSize()) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                progress?.let {
                    LinearProgressIndicator(
                        progress = { it.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().padding(top = 3.dp).height(3.dp),
                        color = if (cinema) colors.primary else homeContentAccent(manga),
                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                }
            }
            Box {
                if (cinema && menu == null) {
                    HomeMediaAction(manga)
                } else {
                    IconButton(onClick = { if (menu == null) onResume() else expanded = true }) {
                        Icon(
                            when {
                                menu != null -> Icons.Outlined.MoreHoriz
                                manga -> Icons.AutoMirrored.Outlined.MenuBook
                                else -> Icons.Filled.PlayArrow
                            },
                            if (menu != null) {
                                androidStringResource(R.string.home_content_options, title)
                            } else {
                                androidStringResource(R.string.home_resume_action)
                            },
                        )
                    }
                }
                if (menu != null) {
                    DropdownMenu(expanded, onDismissRequest = { expanded = false }) { menu { expanded = false } }
                }
            }
        }
    }
}

@Composable
internal fun HomeUpdateCard(
    title: String,
    subtitle: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    manga: Boolean = false,
    onDetails: (() -> Unit)? = null,
    artwork: @Composable (Modifier) -> Unit,
) {
    if (LocalCinemaGlass.current) {
        CinemaUpdateCard(title, subtitle, onOpen, modifier, manga, onDetails, artwork)
        return
    }
    val accent = homeContentAccent(manga)
    Surface(
        onClick = onOpen,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, accent.copy(alpha = .55f)),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Box(Modifier.width(42.dp).height(58.dp).clip(RoundedCornerShape(8.dp))) {
                    artwork(Modifier.fillMaxSize())
                }
                Spacer(Modifier.weight(1f))
                onDetails?.let {
                    IconButton(onClick = it, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.Outlined.Info,
                            androidStringResource(R.string.home_named_details, title),
                            Modifier.size(20.dp),
                        )
                    }
                }
            }
            Text(
                androidStringResource(
                    if (manga) R.string.home_content_new_chapter else R.string.home_content_new_episode,
                ),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun HomeMediaAction(manga: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Icon(
            if (manga) Icons.AutoMirrored.Outlined.MenuBook else Icons.Filled.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(36.dp).background(colors.onSurface, CircleShape)
                .padding(if (manga) 9.dp else 6.dp),
            tint = colors.surface,
        )
    }
}

@Composable
private fun CinemaUpdateCard(
    title: String,
    subtitle: String,
    onOpen: () -> Unit,
    modifier: Modifier,
    manga: Boolean,
    onDetails: (() -> Unit)?,
    artwork: @Composable (Modifier) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val action = androidStringResource(if (manga) R.string.home_featured_read else R.string.home_featured_play)
    Surface(
        modifier = modifier,
        color = colors.cinemaPanel,
        shape = RoundedCornerShape(18.dp),
        border = colors.cinemaHairline,
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = action, onClick = onOpen)
                .padding(start = 10.dp, top = 10.dp, end = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(62.dp, 88.dp).clip(RoundedCornerShape(10.dp))) { artwork(Modifier.fillMaxSize()) }
            Column(
                Modifier.weight(1f).padding(start = 12.dp, end = 4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(6.dp).background(colors.primary, CircleShape))
                    Text(
                        androidStringResource(
                            if (manga) R.string.home_content_new_chapter else R.string.home_content_new_episode,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onDetails != null) {
                IconButton(onClick = onDetails) {
                    Icon(Icons.Outlined.Info, androidStringResource(R.string.home_named_details, title))
                }
            } else {
                HomeMediaAction(manga)
            }
        }
    }
}

@Composable
internal fun HomeAnimeRow(
    state: SectionState<List<LocalHomeItem>>,
    onOpen: (LocalHomeItem) -> Unit,
    emptyMessage: String,
    onHide: ((LocalHomeItem) -> Unit)?,
    resume: Boolean,
    onPlay: (LocalHomeItem) -> Unit,
) {
    LoadNotice(state.loading, state.error, showLoadingIndicator = false)
    val entries = state.data.orEmpty()
    if (!state.loading && entries.isEmpty() && state.error == null) {
        Text(
            emptyMessage,
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    HomeLoadingTransition(
        loading = state.awaitingContent,
        placeholder = { if (resume) WatchResumeSkeleton() else HomePosterRowSkeleton() },
    ) {
        if (resume) {
            WatchResumeCarousel(entries) { item, cardModifier, remaining, landscape ->
                val shape = if (landscape) {
                    RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
                } else {
                    RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp)
                }
                val poster = rememberPosterSource(item.anime, shape)
                val openDetails = posterOpen(poster, item.anime.title) { onOpen(item) }
                WatchResumeCard(
                    title = item.anime.title,
                    episode = item.episode.name,
                    timing = remaining?.let { androidStringResource(R.string.home_resume_time_remaining, it) }
                        ?: item.episode.totalSeconds.takeIf { it > 0 }?.let { total ->
                            androidStringResource(
                                R.string.home_content_watch_progress,
                                homeResumeTime(item.episode.lastSecondSeen.coerceIn(0L, total)),
                                homeResumeTime(total),
                            )
                        },
                    onResume = { onPlay(item) },
                    modifier = cardModifier.nsfwPrivacy(item.anime),
                    landscape = landscape,
                    foregroundModifier = Modifier.posterForeground(poster),
                    progress = item.progress.takeIf { item.episode.totalSeconds > 0 },
                    menu = { close ->
                        DropdownMenuItem(text = {
                            Text(androidStringResource(R.string.home_resume_action))
                        }, onClick = {
                            close()
                            onPlay(item)
                        })
                        DropdownMenuItem(text = {
                            Text(androidStringResource(R.string.home_open_title_details))
                        }, onClick = {
                            close()
                            openDetails()
                        })
                        item.finale?.let { finale ->
                            DropdownMenuItem(text = {
                                Text(androidStringResource(R.string.home_resume_ending))
                            }, onClick = {
                                close()
                                onPlay(
                                    item.copy(
                                        episode = finale,
                                        finale = null,
                                        forcedStartPositionMs = finale.lastSecondSeen,
                                    ),
                                )
                            })
                        }
                        onHide?.let { hide ->
                            DropdownMenuItem(text = {
                                Text(
                                    androidStringResource(
                                        R.string.home_hide_resume,
                                        item.anime.title,
                                    ),
                                )
                            }, onClick = {
                                close()
                                hide(item)
                            })
                        }
                    },
                ) { modifier ->
                    SourceHomeArtwork(
                        item.anime,
                        modifier.posterSource(poster),
                        initialPainter = posterSourcePlaceholder(poster),
                        onPainterReady = { poster.painter = it },
                    )
                }
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth().privacyRegion(PrivacyArea.RESUME)) {
                val cinema = LocalCinemaGlass.current
                val scale = LocalDensity.current.fontScale
                val width = if (cinema) {
                    HomeLayout.updateWidth(maxWidth, entries.size, scale)
                } else {
                    ((maxWidth - 52.dp) / 2).coerceAtLeast(150.dp * scale.coerceAtMost(1.4f))
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = if (cinema) 16.dp else 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(entries, key = { it.episode.id }) { item ->
                        HomeUpdateCard(item.anime.title, item.episode.name, {
                            onPlay(item)
                        }, Modifier.width(width).nsfwPrivacy(item.anime), onDetails = { onOpen(item) }) {
                            SourceHomeArtwork(item.anime, it)
                        }
                    }
                }
            }
        }
    }
}

private fun homeResumeTime(milliseconds: Long): String {
    val seconds = milliseconds.coerceAtLeast(0) / 1000
    return if (seconds >=
        3600
    ) {
        String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    } else {
        String.format(
            Locale.ROOT,
            "%d:%02d",
            seconds / 60,
            seconds % 60,
        )
    }
}

@Composable
private fun homeResumeCardHeight() = with(LocalDensity.current) {
    (
        MaterialTheme.typography.titleSmall.lineHeight.toDp() *
            2 +
            MaterialTheme.typography.bodySmall.lineHeight.toDp() *
            2 +
            12.dp
        ).coerceAtLeast(68.dp) +
        24.dp
}

@Composable
internal fun HomeResumeSkeleton() {
    HomeSkeleton(Modifier.padding(horizontal = if (LocalCinemaGlass.current) 16.dp else 20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(2) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = homeResumeCardHeight()).background(
                        MaterialTheme.colorScheme.surfaceContainerLow,
                        RoundedCornerShape(16.dp),
                    ).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkeletonBlock(Modifier.size(48.dp, 68.dp))
                    Column(
                        Modifier.weight(1f).padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SkeletonBlock(Modifier.fillMaxWidth(.85f).height(16.dp))
                        SkeletonBlock(Modifier.fillMaxWidth(.65f).height(12.dp))
                        SkeletonBlock(Modifier.fillMaxWidth().height(3.dp))
                    }
                    SkeletonBlock(Modifier.size(24.dp))
                }
            }
        }
    }
}
