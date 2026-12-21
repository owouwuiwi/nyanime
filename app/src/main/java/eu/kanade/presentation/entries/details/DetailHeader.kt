package eu.kanade.presentation.entries.details

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.discovery.SourceHomeArtwork
import eu.kanade.presentation.motion.ModernMotion
import eu.kanade.presentation.motion.PosterDestinationContent
import eu.kanade.presentation.motion.PosterDetailArtwork
import eu.kanade.presentation.motion.modernMotionEnabled
import eu.kanade.presentation.motion.posterDetailPreview
import eu.kanade.presentation.motion.posterForeground
import eu.kanade.presentation.motion.posterRequestsEnabled
import eu.kanade.presentation.theme.NyanimeFloatingSurface
import eu.kanade.tachiyomi.R

@Composable
internal fun DetailTopBar(
    title: String,
    manga: Boolean,
    onBack: () -> Unit,
    onShare: (() -> Unit)?,
    onMenu: () -> Unit,
    enabled: Boolean,
    playLabel: String,
    onPlay: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 54.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DetailIcon(TitleDetailsIcons.Back, stringResource(R.string.detail_back), onBack)
        Text(
            title.ifBlank { stringResource(R.string.detail_details) },
            Modifier.weight(1f).padding(horizontal = 6.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onPlay != null) {
            IconButton(onClick = onPlay) {
                Box(
                    Modifier.size(34.dp).background(colors.onSurface, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (manga) TitleDetailsIcons.Book else TitleDetailsIcons.Play,
                        playLabel,
                        Modifier.size(19.dp),
                        tint = colors.surface,
                    )
                }
            }
        }
        onShare?.let { DetailIcon(TitleDetailsIcons.Share, stringResource(R.string.detail_share), it) }
        DetailIcon(TitleDetailsIcons.More, stringResource(R.string.detail_actions), onMenu, enabled)
    }
}

@Composable
internal fun DetailHero(
    title: String,
    kicker: String,
    subtitle: String,
    artwork: Any?,
    background: Boolean,
    onCover: () -> Unit,
    onSource: (() -> Unit)?,
    loading: Boolean,
) = PosterDestinationContent {
    BoxWithConstraints(Modifier.widthIn(max = 700.dp).fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale
        val short = LocalConfiguration.current.screenHeightDp < 520
        val stacked = maxWidth < 320.dp || maxWidth < 440.dp && scale > 1.3f
        val coverWidth = when {
            short -> 90.dp
            stacked -> 110.dp
            else -> (maxWidth * .32f).coerceIn(102.dp, 158.dp)
        }
        val rise = when {
            short || !background -> 16.dp
            stacked -> 32.dp
            else -> (maxWidth * .23f).coerceIn(70.dp, 116.dp)
        }
        val colors = MaterialTheme.colorScheme
        val preview = posterDetailPreview()?.artwork
        val backdropHeight = rise + coverWidth * 1.5f
        Box(
            Modifier.fillMaxWidth().height(
                backdropHeight,
            ).clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)),
        ) {
            if (background && artwork != null && posterRequestsEnabled()) {
                SourceHomeArtwork(artwork, Modifier.matchParentSize().clearAndSetSemantics { }, background = true)
            } else if (preview != null) {
                // Reuse the shared transition's decoded poster. A cover alone never starts a second request.
                Image(preview, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, alpha = .28f)
            } else {
                Spacer(Modifier.matchParentSize().background(colors.surfaceContainerHigh))
            }
            val shade = colors.background
            Spacer(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(
                        0f to shade.copy(alpha = if (background && !short) .08f else .30f),
                        (if (background && !short && !stacked) .31f else .14f) to shade.copy(alpha = .84f),
                        1f to shade,
                    ),
                ),
            )
        }
        val poster: @Composable () -> Unit = {
            val shape = RoundedCornerShape(20.dp)
            Box(
                Modifier.width(coverWidth).aspectRatio(2f / 3)
                    .clip(shape).border(Dp.Hairline, colors.onSurface.copy(alpha = .20f), shape)
                    .clickable(
                        enabled = !loading,
                        onClickLabel = stringResource(R.string.detail_cover),
                        role = Role.Button,
                        onClick = onCover,
                    ),
            ) {
                PosterDetailArtwork(artwork, Modifier.matchParentSize(), sourceArtwork = true)
            }
        }
        val metadata: @Composable () -> Unit = {
            DetailIdentity(title, kicker, subtitle, onSource, loading, stacked)
        }
        val body = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = rise)
        if (stacked) {
            Column(
                body,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                poster()
                metadata()
            }
        } else {
            Row(
                body,
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(17.dp),
            ) {
                poster()
                Box(Modifier.weight(1f)) { metadata() }
            }
        }
    }
}

@Composable
private fun DetailIdentity(
    title: String,
    kicker: String,
    subtitle: String,
    onSource: (() -> Unit)?,
    loading: Boolean,
    centered: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val align = if (centered) TextAlign.Center else TextAlign.Start
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    var truncated by remember(title) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().posterForeground(),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        if (kicker.isNotBlank()) {
            Text(
                kicker,
                textAlign = align,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
        }
        if (title.isBlank() && loading) {
            Skeleton(Modifier.fillMaxWidth(.90f).height(25.dp))
            Spacer(Modifier.height(8.dp))
            Skeleton(Modifier.fillMaxWidth(.60f).height(25.dp))
        } else {
            val toggle = if (truncated || expanded) {
                Modifier.clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(
                        if (expanded) R.string.detail_collapse_title else R.string.detail_expand_title,
                    ),
                ) { expanded = !expanded }
            } else {
                Modifier
            }
            Text(
                title,
                Modifier.semantics { heading() }.then(toggle),
                textAlign = align,
                style = MaterialTheme.typography.headlineSmall,
                lineHeight = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = if (expanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) truncated = it.hasVisualOverflow },
            )
        }
        if (loading) {
            Box(Modifier.height(48.dp), contentAlignment = Alignment.CenterStart) {
                Skeleton(Modifier.fillMaxWidth(.65f).height(13.dp))
            }
        } else if (subtitle.isNotBlank()) {
            val action = if (onSource != null) {
                Modifier.clip(RoundedCornerShape(8.dp)).clickable(
                    onClickLabel = stringResource(R.string.title_details_source_open),
                    role = Role.Button,
                    onClick = onSource,
                )
            } else {
                Modifier
            }
            Row(
                action.heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(TitleDetailsIcons.Globe, null, Modifier.size(16.dp), colors.onSurfaceVariant)
                Text(
                    subtitle,
                    Modifier.weight(1f, fill = false),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                if (onSource != null) Icon(TitleDetailsIcons.Next, null, Modifier.size(16.dp))
            }
        }
    }
}

@Composable
internal fun DetailPrimary(
    label: String,
    information: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    loading: Boolean,
    progress: Float,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(15.dp),
        color = if (enabled) colors.onSurface else colors.surfaceContainerHigh,
        contentColor = if (enabled) colors.surface else colors.onSurfaceVariant,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(11.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (enabled) {
                    Icon(icon, null, Modifier.size(23.dp))
                }
                Column(Modifier.weight(1f, fill = false), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (loading) {
                        Spacer(
                            Modifier.fillMaxWidth(.45f).height(18.dp)
                                .background(colors.onSurface.copy(alpha = .12f), CircleShape),
                        )
                    } else {
                        Text(
                            label,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        if (information.isNotBlank()) {
                            Text(
                                information,
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalContentColor.current.copy(alpha = .8f),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            if (progress > 0f && enabled) {
                DetailProgressBar(progress, Modifier.align(Alignment.BottomCenter), background = Color.Transparent)
            }
        }
    }
}

@Composable
internal fun DetailProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.outlineVariant,
) {
    val value = fraction.coerceIn(0f, 1f)
    Box(
        modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(background).progressSemantics(value),
    ) {
        Spacer(Modifier.fillMaxWidth(value).height(3.dp).background(MaterialTheme.colorScheme.primary))
    }
}

@Composable
internal fun DetailProgress(manga: Boolean, completed: Int, total: Int, loading: Boolean, seasons: Boolean) {
    if (total <= 0 || loading) return
    val count = completed.coerceIn(0, total)
    val fraction = count.toFloat() / total
    val progress by animateFloatAsState(
        fraction,
        tween(if (modernMotionEnabled()) ModernMotion.RESIZE_MILLIS else 0),
        label = "detail_progress",
    )
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val label = when {
            seasons -> R.string.detail_progress_seasons
            manga -> R.string.detail_progress_read
            else -> R.string.detail_progress_watch
        }
        Text(
            stringResource(label, count, total),
            Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(Modifier.weight(1f)) { DetailProgressBar(progress) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailQuickActions(
    libraryLabel: String,
    libraryIcon: ImageVector,
    favorite: Boolean,
    enabled: Boolean,
    onLibrary: () -> Unit,
    onEditCategories: (() -> Unit)?,
    onTracking: (() -> Unit)?,
    onInformation: (() -> Unit)?,
    informationSelected: Boolean,
    follow: @Composable RowScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 300.dp || LocalDensity.current.fontScale > 1.2f) 2 else 4
        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = columns) {
            DetailQuickAction(libraryLabel, libraryIcon, onLibrary, onEditCategories, favorite, enabled)
            onTracking?.let {
                DetailQuickAction(
                    stringResource(R.string.detail_tracking),
                    TitleDetailsIcons.Checks,
                    it,
                    enabled = enabled,
                )
            }
            onInformation?.let {
                DetailQuickAction(
                    stringResource(R.string.entry_information),
                    TitleDetailsIcons.Info,
                    it,
                    active = informationSelected,
                )
            }
            follow()
        }
    }
}

@Composable
internal fun RowScope.DetailQuickAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    active: Boolean = false,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val tint by animateColorAsState(
        when {
            !enabled -> colors.onSurface.copy(alpha = .38f)
            active -> colors.primary
            else -> colors.onSurface
        },
        tween(if (modernMotionEnabled()) ModernMotion.EXIT_MILLIS else 0),
        label = "detail-action",
    )
    Column(
        Modifier.weight(1f).heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(vertical = 9.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, null, Modifier.size(23.dp), tint = tint)
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) colors.onSurface else tint,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun DetailNotice(title: String, subtitle: String, icon: ImageVector, onClick: (() -> Unit)? = null) {
    NyanimeFloatingSurface(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        val action = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
        Row(
            action.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, null, Modifier.size(21.dp), tint = LocalContentColor.current)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalContentColor.current.copy(alpha = .78f),
                    )
                }
            }
            if (onClick != null) Icon(TitleDetailsIcons.Next, null, Modifier.size(19.dp))
        }
    }
}

@Composable
internal fun DetailTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            Modifier.padding(start = 2.dp, end = 2.dp, top = 14.dp, bottom = 14.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.onSurface else colors.onSurfaceVariant,
        )
        if (selected) {
            Spacer(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth(.67f).height(3.dp)
                    .background(colors.primary, CircleShape),
            )
        }
    }
}
