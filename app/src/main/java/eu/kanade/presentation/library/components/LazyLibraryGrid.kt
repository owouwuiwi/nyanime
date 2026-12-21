// Modified for Nyanime.
package eu.kanade.presentation.library.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.LocalNyanimeStyle
import tachiyomi.presentation.core.components.FastScrollLazyVerticalGrid
import tachiyomi.presentation.core.util.plus

@Composable
internal fun LazyLibraryGrid(
    modifier: Modifier = Modifier,
    columns: Int,
    contentPadding: PaddingValues,
    showTitle: Boolean = true,
    content: LazyGridScope.() -> Unit,
) {
    val titleScale = if (showTitle) LocalDensity.current.fontScale.coerceIn(1f, 1.5f) else 1f
    val modern = LocalNyanimeStyle.current
    val automaticCellSize = (if (modern) 104.dp else 128.dp) * titleScale
    FastScrollLazyVerticalGrid(
        columns = if (columns == 0) GridCells.Adaptive(automaticCellSize) else GridCells.Fixed(columns),
        modifier = modifier,
        contentPadding = contentPadding + PaddingValues(if (modern) 12.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (modern) 10.dp else CommonEntryItemDefaults.GridVerticalSpacer),
        horizontalArrangement = Arrangement.spacedBy(
            if (modern) 8.dp else CommonEntryItemDefaults.GridHorizontalSpacer,
        ),
        content = content,
    )
}

fun LazyGridScope.globalSearchItem(
    searchQuery: String?,
    onGlobalSearchClicked: () -> Unit,
) {
    if (!searchQuery.isNullOrEmpty()) {
        item(
            span = { GridItemSpan(maxLineSpan) },
            contentType = { "library_global_search_item" },
        ) {
            GlobalSearchItem(
                searchQuery = searchQuery,
                onClick = onGlobalSearchClicked,
            )
        }
    }
}
