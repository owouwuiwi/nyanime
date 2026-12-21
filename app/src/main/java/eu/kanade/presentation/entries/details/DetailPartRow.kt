package eu.kanade.presentation.entries.details

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.discovery.SourceHomeArtwork
import eu.kanade.tachiyomi.R

@Composable
internal fun DetailPartRow(
    part: DetailPart,
    current: Boolean,
    selection: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    trailing: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val largeType = LocalDensity.current.fontScale > 1.3f
    val narrow = LocalConfiguration.current.screenWidthDp < 355 || largeType
    val preview = part.preview?.takeIf { it.isNotBlank() && !selection }
    val shape = RoundedCornerShape(12.dp)
    val selectionState = if (selection) {
        Modifier.semantics { toggleableState = ToggleableState(selected) }
    } else {
        Modifier
    }
    Column(
        Modifier.fillMaxWidth().clip(shape).then(selectionState)
            .background(
                when {
                    selected -> colors.primaryContainer
                    current && !selection -> colors.onSurface.copy(alpha = .065f)
                    else -> Color.Transparent
                },
            )
            .combinedClickable(
                role = if (selection) Role.Checkbox else Role.Button,
                onClick = onClick,
                onLongClickLabel = stringResource(
                    if (selection) R.string.detail_select_range else R.string.detail_select,
                ),
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(
                min = DetailRowMinHeight,
            ).padding(start = 7.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                selection -> Icon(
                    if (selected) TitleDetailsIcons.SquareCheck else TitleDetailsIcons.Square,
                    null,
                    Modifier.size(24.dp),
                    tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                )
                preview != null && !largeType -> PartThumbnail(preview, part, narrow)
                !largeType -> Box(
                    Modifier.widthIn(min = 40.dp, max = 68.dp).heightIn(min = 44.dp)
                        .background(colors.surfaceContainerHigh, RoundedCornerShape(10.dp)).padding(horizontal = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        part.number,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(
                Modifier.weight(1f).padding(end = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val status = when {
                    part.fresh && !part.completed -> stringResource(R.string.detail_new)
                    current && !part.completed && !selection -> stringResource(
                        if (part.started) R.string.detail_current_progress else R.string.detail_resume_point,
                    )
                    else -> null
                }
                if (status != null || part.bookmarked || part.completed) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (part.completed) Icon(TitleDetailsIcons.Check, null, Modifier.size(16.dp))
                        if (part.bookmarked) Icon(TitleDetailsIcons.Bookmark, null, Modifier.size(16.dp))
                        if (status != null) {
                            Text(
                                status,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                            )
                        }
                    }
                }
                val inlineNumber = selection || largeType
                val name = if (inlineNumber && part.number != "—" && !part.title.contains(part.number)) {
                    "${part.number} · ${part.title}"
                } else {
                    part.title
                }
                Text(
                    name.ifBlank { part.number },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (current) FontWeight.Bold else FontWeight.SemiBold,
                    color = when {
                        selected -> colors.onPrimaryContainer
                        part.completed -> colors.onSurfaceVariant
                        else -> colors.onSurface
                    },
                    maxLines = if (largeType) 4 else 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (part.information.isNotBlank()) {
                    Text(
                        part.information,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = if (largeType) 3 else 2,
                        overflow = TextOverflow.Ellipsis,
                        color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    )
                }
                part.badge?.invoke()
                if (part.progress > 0 && !part.completed && (preview == null || largeType)) {
                    DetailProgressBar(part.progress)
                }
            }
            if (!selection) trailing()
        }
        if (largeType && preview != null) {
            SourceHomeArtwork(
                preview,
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)
                    .aspectRatio(16f / 9).clip(RoundedCornerShape(10.dp)),
            )
        }
        if (!selection) {
            part.summary?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    Modifier.padding(start = 8.dp, end = 8.dp, bottom = 14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        HorizontalDivider(color = colors.outlineVariant.copy(alpha = .55f), thickness = .5.dp)
    }
}

@Composable
private fun PartThumbnail(preview: String, part: DetailPart, narrow: Boolean) {
    Box(
        Modifier.width(if (narrow) 82.dp else 108.dp).aspectRatio(16f / 9).clip(RoundedCornerShape(9.dp)),
    ) {
        SourceHomeArtwork(preview, Modifier.matchParentSize())
        if (part.number != "—") {
            Text(
                part.number,
                Modifier.padding(4.dp).background(Color.Black.copy(alpha = .78f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (part.progress > 0 && !part.completed) {
            DetailProgressBar(
                part.progress,
                Modifier.align(Alignment.BottomCenter),
                background = Color.Black.copy(alpha = .6f),
            )
        }
    }
}
