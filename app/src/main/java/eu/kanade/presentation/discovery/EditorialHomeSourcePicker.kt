package eu.kanade.presentation.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R

internal data class EditorialHomeSource(val id: String, val label: String)

@Composable
internal fun EditorialHomeSourcePicker(
    choices: List<EditorialHomeSource>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
) {
    if (choices.size < 2) return
    val selectedIndex = choices.indexOfFirst { it.id == selectedId } + 1
    val scroll = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
    LaunchedEffect(selectedIndex) {
        if (scroll.layoutInfo.visibleItemsInfo.none { it.index == selectedIndex }) {
            scroll.scrollToItem(selectedIndex)
        }
    }

    LazyRow(
        state = scroll,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.selectableGroup().semantics {
            collectionInfo = CollectionInfo(1, choices.size + 1)
        },
    ) {
        item(key = "all") {
            EditorialSourcePill(
                stringResource(R.string.home_editorial_all_sources),
                selectedIndex == 0,
            ) { onSelect(null) }
        }
        items(choices, key = { "source:${it.id}" }) { source ->
            EditorialSourcePill(source.label, selectedId == source.id) { onSelect(source.id) }
        }
    }
}

@Composable
private fun EditorialSourcePill(label: String, selected: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onSelect,
        shape = RoundedCornerShape(percent = 50),
        color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        modifier = Modifier.heightIn(min = 48.dp).widthIn(max = 280.dp),
    ) {
        Text(
            label,
            Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
