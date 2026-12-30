package it.lorelore.nyanime.presentation.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import eu.kanade.presentation.theme.LocalCinemaGlass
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
    var renameTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var renameText by rememberSaveable { mutableStateOf("") }
    var applying by remember { mutableStateOf(false) }

    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        order()
        LibraryToolChip(
            onClick = { managing = true },
            label = { Text(stringResource(R.string.library_saved_views)) },
            leadingIcon = { Icon(Icons.Outlined.BookmarkBorder, null) },
            enabled = !applying,
        )
        views.forEach { view ->
            LibraryToolChip(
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
        val renaming = views.firstOrNull { it.name == renameTarget }
        val trimmed = (if (renaming == null) name else renameText).trim()
        val duplicate = views.any { it != renaming && it.name.equals(trimmed, ignoreCase = true) }
        val dismiss = {
            if (renaming == null) managing = false
            renameTarget = null
        }
        AlertDialog(
            onDismissRequest = dismiss,
            title = {
                Text(
                    stringResource(
                        if (renaming ==
                            null
                        ) {
                            R.string.library_saved_views
                        } else {
                            R.string.library_view_rename
                        },
                    ),
                )
            },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = if (renaming == null) name else renameText,
                        onValueChange = { if (renaming == null) name = it else renameText = it },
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
                    if (renaming == null) {
                        views.forEach { view ->
                            key(view.name, view.settings) {
                                SavedLibraryViewActions(
                                    view.name,
                                    onRename = {
                                        renameText = view.name
                                        renameTarget = view.name
                                    },
                                    onUpdate = {
                                        val current = preference.get()
                                        val updated = SavedLibraryViews.replace(
                                            current,
                                            view,
                                            view.copy(settings = capture()),
                                        )
                                        if (updated != current) {
                                            preference.set(updated)
                                            context.toast(context.getString(R.string.library_view_updated, view.name))
                                        }
                                    },
                                    onRemove = { preference.set(SavedLibraryViews.remove(preference.get(), view)) },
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
                        val current = preference.get()
                        if (renaming == null) {
                            preference.set(SavedLibraryViews.save(current, SavedLibraryView(trimmed, capture())))
                            name = ""
                            managing = false
                        } else {
                            preference.set(SavedLibraryViews.replace(current, renaming, renaming.copy(name = trimmed)))
                            renameTarget = null
                        }
                    },
                ) {
                    val action = if (renaming ==
                        null
                    ) {
                        R.string.library_view_save_current
                    } else {
                        R.string.library_view_save_name
                    }
                    Text(stringResource(action))
                }
            },
            dismissButton = {
                TextButton(onClick = dismiss) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun SavedLibraryViewActions(name: String, onRename: () -> Unit, onUpdate: () -> Unit, onRemove: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Box {
            IconButton(onClick = { expanded = true }) {
                Icon(Icons.Outlined.MoreVert, stringResource(R.string.library_view_actions, name))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.library_view_rename)) },
                    onClick = {
                        expanded = false
                        onRename()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.library_view_update_current)) },
                    onClick = {
                        expanded = false
                        onUpdate()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.library_view_remove, name)) },
                    onClick = {
                        expanded = false
                        onRemove()
                    },
                )
            }
        }
    }
}

@Composable
private fun LibraryToolChip(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    val cinema = LocalCinemaGlass.current
    val colors = MaterialTheme.colorScheme
    AssistChip(
        onClick = onClick,
        modifier = modifier,
        label = label,
        leadingIcon = leadingIcon,
        enabled = enabled,
        shape = if (cinema) CircleShape else AssistChipDefaults.shape,
        border = if (cinema) null else AssistChipDefaults.assistChipBorder(enabled = enabled),
        colors = if (cinema) {
            AssistChipDefaults.assistChipColors(
                containerColor = colors.surfaceContainer,
                labelColor = colors.onSurface,
                leadingIconContentColor = colors.onSurface,
            )
        } else {
            AssistChipDefaults.assistChipColors()
        },
    )
}

@Composable
internal fun UnifiedLibraryOrderChip(order: UnifiedLibraryOrder, onSelect: (UnifiedLibraryOrder) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        LibraryToolChip(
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
