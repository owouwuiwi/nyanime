package eu.kanade.presentation.discovery

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.tachiyomi.R
import androidx.compose.ui.res.stringResource as androidStringResource

internal object WatchResumeLayout {
    // One compact bookmark and a peek at the next; tablets show several, not an oversized card.
    fun width(viewport: Dp, count: Int): Dp = (viewport - if (count > 1) 56.dp else 40.dp)
        .coerceIn(1.dp, 380.dp)

    fun landscapeWidth(viewport: Dp, fontScale: Float): Dp {
        val width = (viewport * .56f).coerceIn(178.dp, 244.dp) * fontScale.coerceIn(1f, 1.3f)
        return width.coerceAtMost((viewport - 32.dp).coerceAtLeast(1.dp))
    }

    fun coverWidth(width: Dp, height: Dp): Dp = (height * .64f).coerceAtMost(width * .28f)
}

/** A short bookmark: the whole surface resumes, while its separate menu keeps every secondary action. */
@Composable
internal fun WatchResumeCard(
    title: String,
    episode: String,
    timing: String?,
    progress: Float?,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
    foregroundModifier: Modifier = Modifier,
    landscape: Boolean = false,
    menu: @Composable (() -> Unit) -> Unit,
    artwork: @Composable (Modifier) -> Unit,
) {
    if (landscape) {
        LandscapeResumeCard(title, episode, timing, progress, onResume, modifier, foregroundModifier, menu, artwork)
        return
    }
    var expanded by remember { mutableStateOf(false) }
    val height = watchResumeHeight()
    val resumeLabel = androidStringResource(R.string.home_resume_action)
    BoxWithConstraints(modifier) {
        val coverWidth = WatchResumeLayout.coverWidth(maxWidth, height)
        Surface(
            onClick = onResume,
            modifier = Modifier.fillMaxWidth().height(height),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .7f)),
        ) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(coverWidth).fillMaxHeight()) {
                    artwork(Modifier.fillMaxSize())
                    Box(
                        Modifier.align(Alignment.Center).then(foregroundModifier).size(38.dp)
                            .background(Color.Black.copy(alpha = .76f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.PlayArrow, resumeLabel, Modifier.size(24.dp), tint = Color.White)
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight().then(foregroundModifier)) {
                    Column(
                        Modifier.fillMaxSize().padding(12.dp),
                    ) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            episode,
                            modifier = Modifier.padding(end = 40.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            timing ?: resumeLabel,
                            modifier = Modifier.padding(top = 4.dp, end = 40.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(Modifier.align(Alignment.BottomEnd).padding(end = 2.dp, bottom = 4.dp)) {
                        IconButton(onClick = { expanded = true }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Outlined.MoreHoriz, androidStringResource(R.string.home_content_options, title))
                        }
                        DropdownMenu(expanded, onDismissRequest = { expanded = false }) { menu { expanded = false } }
                    }
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.outlineVariant,
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                        )
                    }
                }
            }
        }
    }
}

/** Multi-title shelves keep the timing and actions on the artwork so titles can wrap freely below it. */
@Composable
private fun LandscapeResumeCard(
    title: String,
    episode: String,
    timing: String?,
    progress: Float?,
    onResume: () -> Unit,
    modifier: Modifier,
    foreground: Modifier,
    menu: @Composable (() -> Unit) -> Unit,
    artwork: @Composable (Modifier) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val scrim = remember {
        Brush.verticalGradient(listOf(Color.Black.copy(.13f), Color.Black.copy(.24f), Color.Black.copy(.83f)))
    }
    Surface(
        onClick = onResume,
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(1.65f)) {
                artwork(Modifier.fillMaxSize())
                Box(Modifier.matchParentSize().then(foreground).background(scrim)) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        androidStringResource(R.string.home_resume_action),
                        Modifier.align(Alignment.Center).size(42.dp)
                            .background(Color.Black.copy(alpha = .46f), CircleShape)
                            .border(1.5.dp, Color.White, CircleShape).padding(7.dp),
                        tint = Color.White,
                    )
                    if (timing != null) {
                        Text(
                            timing,
                            Modifier.align(Alignment.BottomStart).padding(horizontal = 10.dp, vertical = 7.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(3.dp).then(foreground),
                    color = HomeCinemaRed,
                    trackColor = MaterialTheme.colorScheme.outlineVariant,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
            }
            Row(Modifier.fillMaxWidth().then(foreground), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(start = 10.dp, top = 8.dp, bottom = 10.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        episode,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box {
                    IconButton(onClick = { expanded = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.MoreHoriz, androidStringResource(R.string.home_content_options, title))
                    }
                    DropdownMenu(expanded, onDismissRequest = { expanded = false }) { menu { expanded = false } }
                }
            }
        }
    }
}

@Composable
private fun watchResumeHeight(): Dp {
    val density = LocalDensity.current
    val typography = MaterialTheme.typography
    val measurer = rememberTextMeasurer(cacheSize = 3)
    return remember(density, typography, measurer) {
        // Measure the actual lines: Android's non-linear font scaling means converting
        // lineHeight from sp alone can underestimate the space needed by large text.
        val textHeight = measurer.measure(
            "M\nM",
            typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        ).size.height +
            measurer.measure("M", typography.bodySmall).size.height +
            measurer.measure("M", typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)).size.height
        (with(density) { textHeight.toDp() } + 32.dp).coerceAtLeast(116.dp)
    }
}

@Composable
internal fun WatchResumeSkeleton() {
    if (LocalCinemaGlass.current) return HomePosterRowSkeleton(wide = true)
    val height = watchResumeHeight()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = WatchResumeLayout.width(maxWidth, 2)
        val coverWidth = WatchResumeLayout.coverWidth(width, height)
        HomeSkeleton {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                userScrollEnabled = false,
            ) {
                items(2) {
                    Row(
                        Modifier.width(width).height(height).clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    ) {
                        SkeletonBlock(Modifier.width(coverWidth).fillMaxHeight())
                        Column(Modifier.weight(1f).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SkeletonBlock(Modifier.fillMaxWidth(.9f).height(16.dp))
                            SkeletonBlock(Modifier.fillMaxWidth(.65f).height(16.dp))
                            SkeletonBlock(Modifier.fillMaxWidth(.55f).height(12.dp))
                            SkeletonBlock(Modifier.fillMaxWidth(.45f).height(10.dp))
                        }
                    }
                }
            }
        }
    }
}
