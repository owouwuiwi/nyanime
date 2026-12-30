package it.lorelore.nyanime.presentation.main

import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.theme.cinemaPanel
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
    val pageSize by rememberUpdatedState(if (state.canPage) state.cards.size else 0)
    LaunchedEffect(grid, state.scrollRevision) {
        var previousRequest = -1
        snapshotFlow {
            val info = grid.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            val reading = grid.canScrollBackward && info.totalItemsCount > 0
            // A short, empty or duplicate page must never drain a source automatically.
            // A tap on "Load more" remains available when the grid cannot scroll.
            val nearEnd = reading && grid.isScrollInProgress && last >= info.totalItemsCount - 5
            (if (nearEnd) pageSize else 0) to reading
        }.distinctUntilChanged().collect { (count, reading) ->
            val nearEnd = count > 0 && count != previousRequest
            if (nearEnd) previousRequest = count
            currentAction(SearchResultsAction.ViewportChanged(nearEnd, reading))
        }
    }
    val rows = state.exploring || (state.narrowed && state.cards.size == 1)
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (rows) 312.dp * scale else 100.dp * scale),
        state = grid,
        modifier = Modifier.fillMaxSize().testTag("unified_search_results"),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(if (rows) 8.dp else 12.dp),
    ) {
        item(key = "heading", span = { GridItemSpan(maxLineSpan) }) {
            SearchHeading(state, categoryLabel, onAction)
        }
        items(
            items = state.cards,
            key = SearchResultCard::key,
            contentType = { if (rows) "row" else "poster" },
        ) { card ->
            val transition = motion?.takeUnless { grid.isScrollInProgress }
            MainSearchResult(
                card = card,
                row = rows,
                onOpen = { onAction(SearchResultsAction.Open(card.key)) },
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
                    if (motion != null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(
                        stringResource(R.string.unified_search_searching),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        } else if (!state.anyCards) {
            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                EmptySearchResults(state, onAction)
            }
        }
        if (state.failures > 0 && !state.loading && !state.initializing && !state.inputDiffers) {
            item(key = "errors", span = { GridItemSpan(maxLineSpan) }) {
                TextButton(onClick = { onAction(SearchResultsAction.Retry) }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (state.failures == 1) {
                            stringResource(R.string.search_results_retry_one)
                        } else {
                            stringResource(R.string.unified_search_retry_sources, state.failures)
                        },
                    )
                }
            }
        }
        if (state.canPage) {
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
private fun EmptySearchResults(state: SearchResultsState, onAction: (SearchResultsAction) -> Unit) {
    val message = when {
        state.offline -> R.string.unified_search_offline
        state.inputDiffers -> R.string.unified_search_confirm
        state.failures == 1 -> R.string.search_results_source_failed
        state.failures > 1 -> R.string.unified_search_sources_failed
        state.exploring && state.categoryLabel == null && !state.extensionFiltersActive -> R.string.unified_search_begin
        else -> R.string.unified_search_empty
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Outlined.Search, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(message), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (!state.offline && !state.inputDiffers) {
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
            if (state.categoryLabel != null) {
                TextButton(onClick = { onAction(SearchResultsAction.ClearCategory) }) {
                    Text(stringResource(R.string.search_results_clear_category))
                }
            }
        }
    }
}

@Composable
private fun SearchHeading(
    state: SearchResultsState,
    categoryLabel: String,
    onAction: (SearchResultsAction) -> Unit,
) {
    val title = stringResource(
        if (state.exploring) R.string.unified_search_explore else R.string.unified_search_results,
    )
    val colors = MaterialTheme.colorScheme
    Column {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = maxWidth < 324.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            val controlWidth = maxWidth * .5f
            val heading: @Composable (Modifier) -> Unit = { modifier ->
                Row(
                    modifier.semantics(mergeDescendants = true) { heading() },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title,
                        Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    if (state.anyCards) {
                        Text(
                            state.cards.size.toString(),
                            Modifier.background(colors.surfaceContainerHigh, RoundedCornerShape(12.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
            val controls: @Composable (Modifier) -> Unit = { modifier ->
                Row(modifier, verticalAlignment = Alignment.CenterVertically) {
                    SearchCategoryButton(categoryLabel, Modifier.weight(1f, fill = false)) {
                        onAction(SearchResultsAction.ChooseCategory)
                    }
                    if (!state.exploring) {
                        IconButton(
                            onClick = { onAction(SearchResultsAction.OpenAssistance) },
                            modifier = Modifier.testTag("unified_search_assistance"),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ManageSearch,
                                stringResource(R.string.unified_search_search_help),
                                tint = if (state.exact) colors.primary else colors.onSurface,
                            )
                        }
                    }
                }
            }
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    heading(Modifier)
                    controls(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    heading(Modifier.weight(1f))
                    controls(Modifier.widthIn(max = controlWidth))
                }
            }
        }
        when {
            state.inputDiffers && state.anyCards && !state.exploring -> {
                Text(
                    stringResource(R.string.unified_search_query_scope, state.queryLabel, categoryLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            !state.exploring && (state.exact || state.correctedQueries.isNotEmpty()) -> {
                TextButton(onClick = { onAction(SearchResultsAction.OpenAssistance) }) {
                    Text(
                        if (state.exact) {
                            stringResource(R.string.search_exact_active)
                        } else {
                            stringResource(R.string.search_recovered, state.correctedQueries.joinToString(" · "))
                        },
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun SearchCategoryButton(label: String, modifier: Modifier, onCategory: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val cinema = LocalCinemaGlass.current
    Surface(
        onClick = onCategory,
        shape = RoundedCornerShape(24.dp),
        color = if (cinema) colors.cinemaPanel else colors.surfaceContainerLow.copy(alpha = .8f),
        border = BorderStroke(1.dp, colors.onSurface.copy(alpha = if (cinema) .12f else .17f)),
        modifier = modifier.heightIn(min = 48.dp).testTag("unified_search_category"),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                label,
                Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Outlined.ExpandMore, stringResource(R.string.unified_search_categories), Modifier.size(18.dp))
        }
    }
}
