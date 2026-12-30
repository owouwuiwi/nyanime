package eu.kanade.tachiyomi.ui.search

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.browse.BrowseTab
import it.lorelore.nyanime.navigation.FloatingNavigationLayout
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun UnifiedSearchBar(model: UnifiedSearchScreenModel, compact: Boolean, onClose: () -> Unit, onBrowse: () -> Unit) {
    val input by model.searchInput.collectAsState(initial = model.state.value.input)
    UnifiedSearchQueryBar(
        input,
        model::edit,
        model::submit,
        compact,
        onClose,
        onBrowse,
        stringResource(R.string.unified_search_hint),
        takeInitialFocus = model::takeInitialFocus,
        filters = { UnifiedSearchFilterButton(model) },
    )
}

@Composable
internal fun UnifiedSearchFilterButton(model: UnifiedSearchScreenModel) {
    val filters by model.searchFilters.collectAsState(initial = model.state.value.filterState())
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val colors = MaterialTheme.colorScheme
    IconButton(
        modifier = Modifier.testTag("unified_search_filters"),
        onClick = {
            keyboard?.hide()
            focus.clearFocus()
            model.showPanel(UnifiedSearchPanel.FILTERS)
        },
    ) {
        BadgedBox(
            badge = {
                if (filters.activeCount > 0) {
                    Badge(containerColor = colors.primary, contentColor = colors.onPrimary) {
                        Text(filters.activeCount.toString())
                    }
                }
            },
        ) {
            Icon(Icons.Outlined.FilterList, stringResource(R.string.unified_search_filters))
        }
    }
}

@Composable
fun UnifiedSearchQueryBar(
    value: String,
    onEdit: (String) -> Unit,
    onSubmit: () -> Unit,
    compact: Boolean,
    onClose: () -> Unit,
    onBrowse: () -> Unit,
    hint: String,
    onFocused: () -> Unit = {},
    takeInitialFocus: () -> Boolean = { true },
    filters: (@Composable () -> Unit)? = null,
) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val fieldStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)
    LaunchedEffect(Unit) {
        if (takeInitialFocus() && Injekt.get<SourcePreferences>().unifiedSearchKeyboardOnOpen().get()) {
            focus.requestFocus()
        }
    }
    val search = {
        onSubmit()
        keyboard?.hide()
        focusManager.clearFocus()
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = FloatingNavigationLayout.itemMinHeight(compact)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = {
            keyboard?.hide()
            focusManager.clearFocus()
            onClose()
        }) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.unified_search_close))
        }
        BasicTextField(
            value = value,
            onValueChange = onEdit,
            modifier = Modifier.weight(1f).focusRequester(focus)
                .onFocusChanged { if (it.isFocused) onFocused() }.testTag("unified_search_query"),
            textStyle = fieldStyle.copy(
                color = androidx.compose.material3.LocalContentColor.current,
            ),
            cursorBrush = SolidColor(androidx.compose.material3.LocalContentColor.current),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }),
            decorationBox = { input ->
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            hint,
                            style = fieldStyle,
                            color = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    input()
                }
            },
        )
        if (value.isNotEmpty()) {
            IconButton(onClick = {
                onEdit("")
                focus.requestFocus()
                keyboard?.show()
            }) {
                Icon(Icons.Outlined.Close, stringResource(R.string.unified_search_clear))
            }
        }
        filters?.invoke()
        Box(
            Modifier.size(48.dp).clip(CircleShape).combinedClickable(
                role = Role.Button,
                onLongClickLabel = BrowseTab.options.title,
                onLongClick = {
                    keyboard?.hide()
                    focusManager.clearFocus()
                    onBrowse()
                },
                onClick = search,
            ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Search, stringResource(R.string.unified_search_search))
        }
    }
}
