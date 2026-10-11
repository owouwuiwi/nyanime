package eu.kanade.presentation.category.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.model.CategoryTree

@Composable
internal fun CategoryParentDialog(
    category: Category,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onMove: (Category?) -> Unit,
) {
    val tree = remember(categories) { CategoryTree(categories) }
    val parents = remember(tree, category.id) { tree.possibleParents(category.id) }
    var selected by rememberSaveable(category.id) { mutableStateOf(category.parentId) }
    val parent = parents.firstOrNull { it.id == selected }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.category_move_title, category.name)) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 320.dp).selectableGroup()) {
                item {
                    CategoryParentChoice(stringResource(R.string.category_move_root), selected == null) { selected = null }
                }
                items(parents, key = { it.id }) { choice ->
                    val label = tree.pathTo(choice.id).joinToString(" / ", transform = Category::name)
                    CategoryParentChoice(label, selected == choice.id) { selected = choice.id }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onMove(parent)
                    onDismiss()
                },
                enabled = selected != category.parentId && (selected == null || parent != null),
            ) { Text(stringResource(R.string.category_move)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

@Composable
private fun CategoryParentChoice(title: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(title)
    }
}
