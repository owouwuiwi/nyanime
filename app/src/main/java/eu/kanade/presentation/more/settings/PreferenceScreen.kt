package eu.kanade.presentation.more.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.more.settings.screen.LocalSettingsSearchTarget
import eu.kanade.presentation.more.settings.screen.settingsSearchId
import eu.kanade.presentation.more.settings.widget.PreferenceGroupHeader
import tachiyomi.presentation.core.components.ScrollbarLazyColumn

@Composable
fun PreferenceScreen(
    items: List<Preference>,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val rows = items.toSettingsRows()
    val target = LocalSettingsSearchTarget.current
    val position = if (target == null) {
        -1
    } else {
        rows.indexOfFirst {
            it is SettingsRow.Item && it.id == target && it.preference.enabled
        }
    }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = position.coerceAtLeast(0))
    LaunchedEffect(target, position) {
        if (position >= 0 && state.layoutInfo.visibleItemsInfo.none { it.index == position }) {
            state.scrollToItem(position)
        }
    }

    ScrollbarLazyColumn(
        modifier = modifier,
        state = state,
        contentPadding = contentPadding,
    ) {
        items(rows, key = { it.id }, contentType = { it.javaClass }) { row ->
            when (row) {
                is SettingsRow.Header -> PreferenceGroupHeader(title = row.title)
                is SettingsRow.Item -> PreferenceItem(row.preference, highlighted = row.id == target)
                is SettingsRow.Gap -> Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

internal sealed interface SettingsRow {
    val id: String

    data class Header(override val id: String, val title: String) : SettingsRow
    data class Item(
        override val id: String,
        val group: String?,
        val preference: Preference.PreferenceItem<*>,
    ) : SettingsRow

    data class Gap(override val id: String) : SettingsRow
}

internal fun List<Preference>.toSettingsRows(): List<SettingsRow> = buildList {
    val keys = mutableMapOf<String, Int>()
    fun rowId(item: Preference.PreferenceItem<*>, position: String): String {
        val key = item.settingsSearchId() ?: return "row:$position"
        val occurrence = keys.getOrDefault(key, 0)
        keys[key] = occurrence + 1
        return "pref:$key:$occurrence"
    }

    this@toSettingsRows.forEachIndexed { index, preference ->
        when (preference) {
            is Preference.PreferenceGroup -> {
                val children = preference.preferenceItems.mapIndexed { childIndex, child ->
                    SettingsRow.Item(rowId(child, "$index.$childIndex"), preference.title, child)
                }
                if (!preference.enabled) return@forEachIndexed
                if (preference.title.isNotBlank()) add(SettingsRow.Header("group:$index", preference.title))
                addAll(children)
                if (index < this@toSettingsRows.lastIndex) add(SettingsRow.Gap("gap:$index"))
            }
            is Preference.PreferenceItem<*> -> add(SettingsRow.Item(rowId(preference, "$index"), null, preference))
        }
    }
}
