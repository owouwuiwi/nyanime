package it.lorelore.nyanime.presentation.main

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun MainSearchResults(
    state: SearchResultsState,
    contentPadding: PaddingValues,
    motion: SearchResultMotion?,
    artwork: @Composable (SearchResultCard, Modifier) -> Unit,
    onAction: (SearchResultsAction) -> Unit,
) {
    val grid = rememberLazyGridState()
    val currentAction by rememberUpdatedState(onAction)
    val categoryLabel = state.categoryLabel ?: stringResource(R.string.unified_search_all)
    var appliedScrollRevision by rememberSaveable { mutableIntStateOf(state.scrollRevision) }
    LaunchedEffect(state.scrollRevision) {
        if (appliedScrollRevision != state.scrollRevision) {
            if (grid.firstVisibleItemIndex != 0 || grid.firstVisibleItemScrollOffset != 0 || grid.isScrollInProgress) {
                grid.requestScrollToItem(0)
            }
            appliedScrollRevision = state.scrollRevision
        }
    }
    LaunchedEffect(grid) {
        snapshotFlow {
            val info = grid.layoutInfo
            val nearEnd = info.totalItemsCount > 0 &&
                (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 5
            nearEnd to (grid.firstVisibleItemIndex > 1)
        }.distinctUntilChanged().collect { (nearEnd, reading) ->
            currentAction(SearchResultsAction.ViewportChanged(nearEnd, reading))
        }
    }
    LaunchedEffect(state.loading, state.cards.size, state.narrowed) {
        val last = grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        if (!state.loading && !state.narrowed && last >= grid.layoutInfo.totalItemsCount - 5) {
            currentAction(SearchResultsAction.LoadMore)
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (LocalDensity.current.fontScale > 1.3f) 154.dp else 128.dp),
        state = grid,
        modifier = Modifier.fillMaxSize().testTag("unified_search_results"),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "heading", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                SearchHeading(state.exploring, categoryLabel) {
                    onAction(SearchResultsAction.ChooseCategory)
                }
                if (!state.exploring) {
                    Text(
                        stringResource(
                            R.string.unified_search_query_scope,
                            state.queryLabel,
                            categoryLabel,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
        if (!state.exploring) {
            item(key = "assistance", span = { GridItemSpan(maxLineSpan) }) {
                val corrected = state.correctedQueries
                Surface(
                    onClick = { onAction(SearchResultsAction.OpenAssistance) },
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("unified_search_assistance"),
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            when {
                                !state.assistanceAvailable && state.loading ->
                                    stringResource(R.string.unified_search_preparing_help)
                                state.exact -> stringResource(R.string.search_exact_active)
                                corrected.isNotEmpty() ->
                                    stringResource(
                                        R.string.search_recovered,
                                        corrected.joinToString(" · "),
                                    )
                                state.assistanceLoading -> stringResource(R.string.search_finding_titles)
                                else -> stringResource(R.string.unified_search_search_help)
                            },
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp))
                    }
                }
            }
        }
        if (state.anyCards) {
            item(key = "count", span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        stringResource(
                            if (state.exploring) {
                                R.string.unified_search_discover
                            } else {
                                R.string.unified_search_found
                            },
                        ),
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        state.cards.size.toString(),
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp))
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        itemsIndexed(
            state.cards,
            key = { _, card -> card.key },
            contentType = { index, card ->
                when {
                    index == 0 && state.exploring -> "featured"
                    card.kind == SearchArtworkKind.Live -> "channel"
                    else -> "cover"
                }
            },
            span = { index, _ ->
                GridItemSpan(if (index == 0 && state.exploring) maxLineSpan else 1)
            },
        ) { index, card ->
            val transition = motion?.takeUnless { grid.isScrollInProgress }
            UnifiedSearchPoster(
                card,
                index == 0 && state.exploring,
                { onAction(SearchResultsAction.Open(card.key)) },
                artwork = artwork,
                modifier = Modifier.animateItem(
                    fadeInSpec = transition?.let { tween(it.enterMillis) },
                    placementSpec = transition?.let { tween(it.placementMillis) },
                    fadeOutSpec = transition?.let { tween(it.exitMillis) },
                ),
            )
        }
        if (state.narrowed) {
            item(key = "other-results", span = { GridItemSpan(maxLineSpan) }) {
                TextButton(
                    onClick = { onAction(SearchResultsAction.ShowOtherTitles) },
                    modifier = Modifier.fillMaxWidth().testTag("unified_search_other_results"),
                    colors =
                    ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) {
                    Text(
                        stringResource(
                            R.string.unified_search_other_results,
                            state.otherCount,
                        ),
                    )
                    Icon(
                        Icons.Outlined.ExpandMore,
                        null,
                        Modifier.padding(start = 6.dp).size(18.dp),
                    )
                }
            }
        }
        if (state.loading || state.initializing) {
            item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(
                        stringResource(R.string.unified_search_searching),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        } else if (!state.anyCards) {
            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 44.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.Search, null, Modifier.size(28.dp))
                    Text(
                        stringResource(
                            when {
                                state.offline -> R.string.unified_search_offline
                                state.exploring -> R.string.unified_search_begin
                                state.inputDiffers ->
                                    R.string.unified_search_confirm
                                else -> R.string.unified_search_empty
                            },
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    if (state.genreFiltersActive) {
                        TextButton(onClick = { onAction(SearchResultsAction.ClearGenres) }) {
                            Text(stringResource(R.string.unified_search_clear_filters))
                        }
                    }
                    if (state.extensionFiltersActive) {
                        TextButton(onClick = { onAction(SearchResultsAction.ClearExtensions) }) {
                            Text(stringResource(R.string.unified_search_all_extensions))
                        }
                    }
                }
            }
        }
        if (state.failures > 0) {
            item(key = "errors", span = { GridItemSpan(maxLineSpan) }) {
                TextButton(onClick = { onAction(SearchResultsAction.Retry) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.unified_search_retry_sources, state.failures))
                }
            }
        }
        if (state.more && !state.loading) {
            item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                TextButton(
                    onClick = { onAction(SearchResultsAction.LoadMore) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.unified_search_more))
                }
            }
        }
    }
}

@Composable
private fun SearchHeading(exploring: Boolean, categoryLabel: String, onCategory: () -> Unit) {
    val title = stringResource(if (exploring) R.string.unified_search_explore else R.string.unified_search_results)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = maxWidth < 300.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val titleContent: @Composable (Modifier) -> Unit = { modifier ->
            Text(
                title,
                modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        val maxCategoryWidth = maxWidth * .46f
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                titleContent(Modifier)
                SearchCategoryButton(categoryLabel, onCategory, Modifier.fillMaxWidth())
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                titleContent(Modifier.weight(1f))
                SearchCategoryButton(categoryLabel, onCategory, Modifier.widthIn(max = maxCategoryWidth))
            }
        }
    }
}

@Composable
private fun SearchCategoryButton(label: String, onCategory: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onCategory,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.heightIn(min = 48.dp).testTag("unified_search_category"),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                label,
                Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                Icons.Outlined.ExpandMore,
                stringResource(R.string.unified_search_categories),
                Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private val featuredScrim = Brush.verticalGradient(
    0f to Color.Transparent,
    .4f to Color.Black.copy(alpha = .72f),
    1f to Color.Black.copy(alpha = .94f),
)

@Composable
private fun UnifiedSearchPoster(
    card: SearchResultCard,
    featured: Boolean,
    onOpen: () -> Unit,
    artwork: @Composable (SearchResultCard, Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val live = card.kind == SearchArtworkKind.Live
    val badge = card.badge.ifBlank { stringResource(card.fallbackBadge) }
    val shape = RoundedCornerShape(if (featured) 22.dp else 16.dp)
    // Artwork, title and source count all open the same result. Expose one target to TalkBack.
    Column(modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen)) {
        Box(
            Modifier.fillMaxWidth()
                .then(
                    when {
                        featured && !live -> Modifier.heightIn(min = 224.dp)
                        featured -> Modifier.height(160.dp)
                        live -> Modifier.aspectRatio(16f / 9f)
                        else -> Modifier.aspectRatio(.72f)
                    },
                )
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            artwork(card, Modifier.matchParentSize().then(if (live) Modifier.padding(18.dp) else Modifier))
            if (featured && !live) {
                // In-flow text can grow with Android's font scale without colliding with the badge.
                Column(
                    Modifier.align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(featuredScrim)
                        .padding(start = 16.dp, end = 16.dp, top = 72.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        badge,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        card.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else if (!live) {
                Text(
                    badge,
                    Modifier.padding(8.dp)
                        .background(Color.Black.copy(alpha = .78f), RoundedCornerShape(9.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (live) {
            Text(
                badge,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!featured || live) {
            Text(
                card.title,
                Modifier.padding(horizontal = 4.dp).padding(top = if (live) 2.dp else 8.dp, bottom = 4.dp),
                style = if (featured) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (card.targetCount > 1) {
            Row(
                Modifier.padding(start = 4.dp, end = 4.dp, top = if (featured) 6.dp else 0.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    stringResource(R.string.unified_search_sources, card.targetCount),
                    Modifier.weight(1f, fill = false),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                )
                Icon(Icons.Outlined.ExpandMore, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
