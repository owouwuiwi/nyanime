package eu.kanade.presentation.discovery

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.privacy.nsfwPrivacy
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.tachiyomi.R
import tachiyomi.domain.discovery.homePresentation
import tachiyomi.domain.entries.anime.model.Anime

@Composable
fun SourceHomePosterCard(
    anime: Anime,
    sourceLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    refreshKey: Int = 0,
    onSources: (() -> Unit)? = null,
    onEpisode: (() -> Unit)? = null,
    rank: Int? = null,
    landscape: Boolean = false,
) {
    val presentation = anime.homePresentation
    val sourceCount = presentation?.choices.orEmpty().size
    RankedHomePoster(rank, modifier.nsfwPrivacy(anime)) {
        PosterCard(
            title = anime.title,
            cover = anime,
            subtitle = (presentation?.details.orEmpty() + sourceLabel).filter { it.isNotBlank() }.joinToString("\n"),
            onClick = onClick,
            badges = presentation?.badges.orEmpty(),
            subtitleMaxLines = 12,
            artworkRefreshKey = refreshKey,
            onEpisode = onEpisode,
            landscape = landscape && rank == null,
        )
        if (onSources != null && sourceCount > 1) {
            val label = stringResource(R.string.home_source_count, sourceCount)
            Surface(
                onClick = onSources,
                modifier = Modifier.align(Alignment.TopStart).padding(5.dp)
                    .semantics { contentDescription = label },
                shape = RoundedCornerShape(14.dp),
                color = Color.Black.copy(alpha = 0.78f),
            ) {
                Row(
                    Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.SwapHoriz, null, tint = Color.White)
                    Text("$sourceCount", color = Color.White)
                }
            }
        }
    }
}

@Composable
internal fun RankedHomePoster(rank: Int?, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val width = HomeLayout.currentPosterWidth()
    val indent = when {
        rank == null -> 0.dp
        rank < 10 -> width * .49f
        else -> width * .78f
    }
    Box(modifier) {
        if (rank != null) HomeRankNumber(rank, indent, width)
        Box(Modifier.padding(start = indent), content = content)
    }
}

/** Size the digits from the cover, then let its edge partially overlap the outline. */
@Composable
private fun HomeRankNumber(rank: Int, indent: Dp, width: Dp) {
    val label = stringResource(R.string.home_position_label, rank)
    val digits = rank.toString()
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            strokeJoin = Paint.Join.ROUND
        }
    }
    val bounds = remember { Rect() }
    val colors = MaterialTheme.colorScheme
    val first = rank == 1 && LocalCinemaGlass.current
    val outline = if (first) colors.primary else colors.onSurface.copy(alpha = .88f)
    val fill = if (first) colors.primary else colors.background
    Canvas(
        Modifier.width(indent + width * .12f).height(width * 1.5f)
            .semantics { contentDescription = label },
    ) {
        paint.textSize = size.height
        paint.getTextBounds(digits, 0, digits.length, bounds)
        if (bounds.isEmpty) return@Canvas
        val scale = minOf((size.width - 4.dp.toPx()) / bounds.width(), size.height * .76f / bounds.height())
        paint.textSize *= scale
        paint.getTextBounds(digits, 0, digits.length, bounds)
        val left = if (layoutDirection ==
            LayoutDirection.Ltr
        ) {
            size.width - bounds.width() - 2.dp.toPx()
        } else {
            2.dp.toPx()
        }
        val x = left - bounds.left
        val baseline = size.height - bounds.bottom - 3.dp.toPx()
        val canvas = drawContext.canvas.nativeCanvas
        paint.color = outline.toArgb()
        paint.strokeWidth = 3.5.dp.toPx()
        paint.style = Paint.Style.STROKE
        canvas.drawText(digits, x, baseline, paint)
        paint.style = Paint.Style.FILL
        paint.color = fill.toArgb()
        canvas.drawText(digits, x, baseline, paint)
    }
}
