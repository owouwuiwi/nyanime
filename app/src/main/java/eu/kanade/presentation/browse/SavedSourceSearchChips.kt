package eu.kanade.presentation.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.discovery.SavedSourceSearch

@Composable
internal fun SavedSourceSearchChips(
    searches: List<SavedSourceSearch>,
    active: String?,
    canSave: Boolean,
    onSelect: (SavedSourceSearch) -> Unit,
    onSave: (String) -> Unit,
    onRemove: (SavedSourceSearch) -> Unit,
) {
    searches.forEach { search ->
        FilterChip(selected = search.name == active, onClick = { onSelect(search) }, label = { Text(search.name) })
    }
    if (searches.isEmpty() && !canSave) return

    var showManager by rememberSaveable { mutableStateOf(false) }
    AssistChip(
        onClick = { showManager = true },
        label = { Text(stringResource(R.string.saved_source_searches)) },
    )
    if (showManager) {
        var name by rememberSaveable { mutableStateOf("") }
        val availableName = name.isNotBlank() && searches.none { it.name.equals(name.trim(), true) }
        val close = { showManager = false }
        AlertDialog(
            onDismissRequest = close,
            title = { Text(stringResource(R.string.saved_source_searches)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (canSave) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text(stringResource(R.string.saved_source_search_name)) },
                            singleLine = true,
                        )
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                        items(searches, key = { it.name }) { search ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(search.name, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onRemove(search) }) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = stringResource(R.string.saved_source_search_remove, search.name),
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (canSave) {
                    TextButton(
                        onClick = {
                            onSave(name)
                            close()
                        },
                        enabled = availableName,
                    ) {
                        Text(stringResource(R.string.saved_source_search_save))
                    }
                }
            },
            dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.saved_source_search_close)) } },
        )
    }
}
