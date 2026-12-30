package it.lorelore.nyanime.presentation.library

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.tachiyomi.R

/** Single-height rail keeps the shelf in reach on narrow screens and at large font scales. */
@Composable
internal fun LibraryQuickFilters(selected: LibraryQuickFilter, onSelect: (LibraryQuickFilter) -> Unit) {
    val cinema = LocalCinemaGlass.current
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    Row(
        Modifier.fillMaxWidth().horizontalScroll(scroll).selectableGroup().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LibraryQuickFilter.entries.forEach { filter ->
            val active = selected == filter
            val bringIntoView = remember { BringIntoViewRequester() }
            LaunchedEffect(active, scroll.maxValue) {
                if (active && scroll.maxValue > 0) bringIntoView.bringIntoView()
            }
            val color = when {
                cinema && active -> colors.surface
                cinema -> colors.onSurface
                active -> colors.onPrimary
                else -> colors.onSurfaceVariant
            }
            val fill = when {
                cinema && active -> colors.onSurface
                cinema -> colors.surfaceContainer
                active -> colors.primary
                else -> colors.surfaceContainerHigh
            }
            val (icon, label) = when (filter) {
                LibraryQuickFilter.ALL -> Icons.Outlined.CollectionsBookmark to R.string.library_medium_all
                LibraryQuickFilter.CONTINUE -> Icons.Outlined.History to R.string.library_filter_continue
                LibraryQuickFilter.NEWS -> Icons.Outlined.NewReleases to R.string.library_filter_news
            }
            Box(
                Modifier.bringIntoViewRequester(bringIntoView)
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .selectable(selected = active, role = Role.RadioButton, onClick = { onSelect(filter) }),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    Modifier.background(fill, CircleShape)
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (active) Icons.Outlined.Check else icon, null, Modifier.size(16.dp), tint = color)
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = color,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun LibraryFilterEmpty(
    quickFilter: LibraryQuickFilter,
    recovery: LibraryRecovery,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = when (recovery) {
        LibraryRecovery.QUICK_FILTER -> if (quickFilter == LibraryQuickFilter.CONTINUE) {
            R.string.library_continue_no_titles
        } else {
            R.string.library_news_no_titles
        }
        LibraryRecovery.QUERY -> R.string.library_query_no_titles
        LibraryRecovery.COLLECTION -> R.string.library_empty_collection
    }
    val action = when (recovery) {
        LibraryRecovery.QUICK_FILTER -> R.string.library_clear_quick_filter
        LibraryRecovery.QUERY -> R.string.library_clear_query
        LibraryRecovery.COLLECTION -> R.string.library_all_categories
    }
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        Icon(Icons.Outlined.SearchOff, null, Modifier.size(30.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = stringResource(title),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        FilledTonalButton(onClick = onReset) { Text(stringResource(action), textAlign = TextAlign.Center) }
    }
}
