package it.lorelore.nyanime.presentation.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.theme.cinemaHairline
import eu.kanade.presentation.theme.cinemaPanel

/** Exploration uses a readable list. After a search, keep the poster free of text and badges. */
@Composable
internal fun MainSearchResult(
    card: SearchResultCard,
    row: Boolean,
    onOpen: () -> Unit,
    artwork: @Composable (SearchResultCard, Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val live = card.kind == SearchArtworkKind.Live
    val largeText = LocalDensity.current.fontScale > 1.3f
    val cinema = LocalCinemaGlass.current
    val shape = RoundedCornerShape(if (cinema) 12.dp else 10.dp)
    val cover: @Composable (Modifier) -> Unit = { bounds ->
        Box(
            bounds.aspectRatio(if (live) 16f / 9f else 2f / 3f)
                .clip(shape)
                .background(colors.surfaceContainerHigh)
                .border(1.dp, colors.onSurface.copy(alpha = .09f), shape),
        ) {
            artwork(card, Modifier.matchParentSize().then(if (live) Modifier.padding(8.dp) else Modifier))
        }
    }
    val caption: @Composable (Modifier) -> Unit = { bounds ->
        Column(bounds, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                card.title,
                style = if (row) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = if (row || largeText) 3 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                card.badge.ifBlank { stringResource(card.fallbackBadge) },
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                maxLines = if (row || largeText) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (card.targetCount > 1) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.unified_search_sources, card.targetCount),
                        Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Icon(Icons.Outlined.ExpandMore, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                }
            }
        }
    }
    val framed = cinema && row
    val bounds = if (framed) {
        val frame = RoundedCornerShape(20.dp)
        modifier.clip(frame).background(colors.cinemaPanel).border(colors.cinemaHairline, frame)
    } else {
        modifier.clip(shape)
    }
    val target = bounds.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen)
    if (row) {
        Row(
            if (framed) target.padding(10.dp) else target.padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            cover(
                Modifier.width(
                    if (largeText) {
                        64.dp
                    } else if (cinema) {
                        72.dp
                    } else {
                        80.dp
                    },
                ),
            )
            caption(Modifier.weight(1f))
            if (card.targetCount <= 1) {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    null,
                    Modifier.size(24.dp),
                    tint = colors.onSurfaceVariant,
                )
            }
        }
    } else {
        Column(target, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            cover(Modifier.fillMaxWidth())
            caption(Modifier.padding(horizontal = 2.dp, vertical = 1.dp))
        }
    }
}
