package eu.kanade.presentation.discovery

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.motion.posterNavigationRunning
import eu.kanade.presentation.privacy.privacyRegion
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.discovery.LocalHomeItem
import eu.kanade.tachiyomi.ui.privacy.PrivacyArea
import androidx.compose.ui.res.stringResource as androidStringResource

internal fun shouldRevealNewestResume(
    previous: Long?,
    newest: Long?,
    index: Int,
    offset: Int,
    scrolling: Boolean,
): Boolean = previous != null && newest != null && previous != newest && index == 0 && offset == 0 && !scrolling

@Composable
internal fun WatchResumeCarousel(
    entries: List<LocalHomeItem>,
    card: @Composable (item: LocalHomeItem, modifier: Modifier, remainingMinutes: Long?, landscape: Boolean) -> Unit,
) {
    var requested by rememberSaveable { mutableStateOf<Int?>(null) }
    val filter = remember(entries, requested) { resumeTimeFilter(entries, requested) }
    if (requested != null && filter.selected == null) {
        LaunchedEffect(requested) { requested = null }
    }
    val all = rememberLazyListState()
    val matches = rememberLazyListState()
    val list = if (filter.selected == null) all else matches
    val newest = filter.visible.firstOrNull()?.anime?.id
    // LazyRow normally anchors by key, even when a new title is inserted before a single card.
    // Inspect the previous layout after composition and before the next measure, without
    // subscribing the carousel to scroll updates.
    SideEffect {
        val previous = list.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? Long
        val reveal = shouldRevealNewestResume(
            previous,
            newest,
            list.firstVisibleItemIndex,
            list.firstVisibleItemScrollOffset,
            list.isScrollInProgress,
        )
        if (reveal) list.requestScrollToItem(0)
    }
    val animate = appMotionEnabled() && !posterNavigationRunning()
    val landscape = LocalCinemaGlass.current && entries.size > 1
    val inset = PaddingValues(horizontal = if (landscape) 16.dp else 20.dp)
    val layout = Modifier.fillMaxWidth().privacyRegion(PrivacyArea.RESUME)
    Column(if (animate) layout.animateContentSize(tween(HomeMotion.RESIZE_MILLIS)) else layout) {
        if (filter.limits.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.selectableGroup().padding(bottom = 4.dp),
                contentPadding = inset,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "all") {
                    ResumeTimeChoice(null, filter.selected == null) { requested = null }
                }
                items(filter.limits, key = { it }) { limit ->
                    ResumeTimeChoice(limit, limit == filter.selected) {
                        requested = limit.takeUnless { it == filter.selected }
                        matches.requestScrollToItem(0)
                    }
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Keep card geometry stable while switching limits, even when only one item matches.
            val width = if (landscape) {
                WatchResumeLayout.landscapeWidth(maxWidth, LocalDensity.current.fontScale)
            } else {
                WatchResumeLayout.width(maxWidth, entries.size)
            }
            LazyRow(
                state = list,
                contentPadding = inset,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(filter.visible, key = { it.anime.id }) { item ->
                    val modifier = Modifier.width(width).then(
                        if (animate) {
                            Modifier.animateItem(
                                fadeInSpec = tween(HomeMotion.CONTENT_MILLIS),
                                fadeOutSpec = null,
                                placementSpec = tween(HomeMotion.RESIZE_MILLIS),
                            )
                        } else {
                            Modifier
                        },
                    )
                    card(
                        item,
                        modifier,
                        item.remainingVideoMinutes.takeIf {
                            landscape || filter.selected != null
                        },
                        landscape,
                    )
                }
            }
        }
    }
}

@Composable
private fun ResumeTimeChoice(minutes: Int?, selected: Boolean, onClick: () -> Unit) {
    val label = if (minutes == null) {
        androidStringResource(R.string.home_resume_all_times)
    } else {
        androidStringResource(R.string.home_resume_time_limit, minutes)
    }
    val description = if (minutes == null) label else androidStringResource(R.string.home_resume_time_filter, minutes)
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 7.dp).clearAndSetSemantics {
                contentDescription = description
            },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (selected) Icons.Outlined.Check else Icons.Outlined.Schedule, null, Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}
