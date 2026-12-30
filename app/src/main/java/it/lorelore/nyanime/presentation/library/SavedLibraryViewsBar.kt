package it.lorelore.nyanime.presentation.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
internal fun SavedLibraryViewsBar(
    medium: String,
    capture: () -> LibraryViewSettings,
    apply: suspend (LibraryViewSettings) -> Unit,
    order: @Composable () -> Unit = {},
) {
    val preference = remember(medium) { Injekt.get<LibraryPreferences>().savedViews(medium) }
    val values by preference.collectAsState()
    val views = remember(values) { SavedLibraryViews.decode(values) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var managing by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var applying by remember { mutableStateOf(false) }
    val trimmed = name.trim()
    val duplicate = views.any { it.name.equals(trimmed, ignoreCase = true) }

    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        order()
        AssistChip(
            onClick = { managing = true },
            label = { Text(stringResource(R.string.library_saved_views)) },
            leadingIcon = { Icon(Icons.Outlined.BookmarkBorder, null) },
            enabled = !applying,
        )
        views.forEach { view ->
            AssistChip(
                onClick = {
                    if (!applying) {
                        applying = true
                        scope.launch {
                            try {
                                apply(view.settings)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                context.toast(context.getString(R.string.library_view_apply_failed))
                            } finally {
                                applying = false
                            }
                        }
                    }
                },
                label = { Text(view.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.widthIn(max = 220.dp),
                enabled = !applying,
            )
        }
    }
    if (managing) {
        AlertDialog(
            onDismissRequest = { managing = false },
            title = { Text(stringResource(R.string.library_saved_views)) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.library_view_name)) },
                        isError = duplicate,
                        supportingText = if (duplicate) {
                            { Text(stringResource(R.string.library_view_name_exists)) }
                        } else {
                            null
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    views.forEach { view ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(view.name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            IconButton(onClick = { preference.set(SavedLibraryViews.remove(preference.get(), view)) }) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    stringResource(R.string.library_view_remove, view.name),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = trimmed.isNotEmpty() && !duplicate,
                    onClick = {
                        preference.set(SavedLibraryViews.save(preference.get(), SavedLibraryView(trimmed, capture())))
                        name = ""
                        managing = false
                    },
                ) { Text(stringResource(R.string.library_view_save_current)) }
            },
            dismissButton = {
                TextButton(onClick = { managing = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

@Composable
internal fun UnifiedLibraryOrderChip(order: UnifiedLibraryOrder, onSelect: (UnifiedLibraryOrder) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        AssistChip(
            onClick = { expanded = true },
            label = { Text(stringResource(order.label)) },
            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Sort, null) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            UnifiedLibraryOrder.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.label)) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

private val UnifiedLibraryOrder.label: Int get() = when (this) {
    UnifiedLibraryOrder.AUTOMATIC -> R.string.library_view_sort_auto
    UnifiedLibraryOrder.TITLE -> R.string.library_view_sort_title
    UnifiedLibraryOrder.MOST_UNVIEWED -> R.string.library_view_sort_unviewed
}
