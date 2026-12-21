package eu.kanade.presentation.library.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.screens.EmptyScreenAction
import tachiyomi.presentation.core.util.plus

@Composable
internal fun LibraryPagerEmptyScreen(
    searchQuery: String?,
    hasActiveFilters: Boolean,
    isManga: Boolean,
    contentPadding: PaddingValues,
    onGlobalSearchClicked: () -> Unit,
    onClearSearch: () -> Unit,
    onOpenFilter: () -> Unit,
    emptyQuickFilter: (@Composable () -> Unit)?,
) {
    Column(Modifier.padding(contentPadding + PaddingValues(8.dp)).fillMaxSize()) {
        val query = searchQuery?.takeIf(String::isNotBlank)
        if (query != null) {
            GlobalSearchItem(searchQuery = query, onClick = onGlobalSearchClicked, modifier = Modifier.fillMaxWidth())
        }
        when {
            query != null -> LibraryEmptyScreen(
                stringRes = MR.strings.no_results_found,
                supportingText = stringResource(R.string.library_empty_search_hint),
                isManga = isManga,
                modifier = Modifier.weight(1f),
                actions = persistentListOf(
                    EmptyScreenAction(MR.strings.action_reset, Icons.Outlined.Close, onClearSearch),
                ),
            )
            emptyQuickFilter != null -> emptyQuickFilter()
            hasActiveFilters -> LibraryEmptyScreen(
                stringRes = MR.strings.error_no_match,
                supportingText = stringResource(R.string.library_empty_filter_hint),
                isManga = isManga,
                modifier = Modifier.weight(1f),
                actions = persistentListOf(
                    EmptyScreenAction(MR.strings.action_filter, Icons.Outlined.FilterList, onOpenFilter),
                ),
            )
            else -> LibraryEmptyScreen(
                stringRes = MR.strings.information_no_manga_category,
                supportingText = stringResource(R.string.library_empty_category_hint),
                isManga = isManga,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
