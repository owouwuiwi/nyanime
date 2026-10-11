package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.UpIcon
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.SettingsRow
import eu.kanade.presentation.more.settings.screen.about.AboutScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsMainScreen
import eu.kanade.presentation.more.settings.toSettingsRows
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import it.lorelore.nyanime.settings.SettingsDestination
import it.lorelore.nyanime.settings.SettingsSectionRow
import it.lorelore.nyanime.settings.meaning.SettingsMeaningSearch
import it.lorelore.nyanime.settings.meaning.SettingsMeaningSearchScreen
import it.lorelore.nyanime.settings.meaning.SettingsSearchDocument
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import androidx.compose.ui.res.stringResource as androidStringResource
import eu.kanade.presentation.navigation.Screen as DestinationScreen

class SettingsSearchScreen(private val isPlayer: Boolean = false) : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val keyboard = LocalSoftwareKeyboardController.current
        val focus = LocalFocusManager.current
        val requester = remember { FocusRequester() }
        val field = rememberTextFieldState()
        var firstOpen by rememberSaveable { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            if (firstOpen) {
                requester.requestFocus()
                firstOpen = false
            }
        }
        val label = stringResource(
            if (isPlayer) AYMR.strings.action_search_player_settings else MR.strings.action_search_settings,
        )
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { navigator.pop() }) { UpIcon() }
                    },
                    title = {
                        BasicTextField(
                            state = field,
                            modifier = Modifier.fillMaxWidth().focusRequester(requester).semantics {
                                contentDescription =
                                    label
                            },
                            textStyle = MaterialTheme.typography.bodyLarge
                                .copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            lineLimits = TextFieldLineLimits.SingleLine,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            onKeyboardAction = { focus.clearFocus() },
                            decorator = {
                                if (field.text.isEmpty()) {
                                    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                it()
                            },
                        )
                    },
                    actions = {
                        if (field.text.isNotEmpty()) {
                            IconButton(onClick = {
                                field.clearText()
                                requester.requestFocus()
                                keyboard?.show()
                            }) {
                                Icon(Icons.Outlined.Close, androidStringResource(R.string.store_clear_search))
                            }
                        }
                    },
                )
            },
        ) { padding ->
            CompositionLocalProvider(LocalSettingsSearchIndexing provides true) {
                SettingsSearchResults(field.text.toString(), isPlayer, padding) { result ->
                    keyboard?.hide()
                    focus.clearFocus()
                    val destination = result.route
                    val target = result.rowId?.let { SettingsSearchTarget(destination, it) } ?: destination
                    navigator.push(target)
                }
            }
        }
    }
}

@Composable
private fun SettingsSearchResults(
    query: String,
    isPlayer: Boolean,
    padding: PaddingValues,
    onOpen: (SettingsSearchResult) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val state = rememberLazyListState()
    var lastQuery by rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (lastQuery != query) {
            state.requestScrollToItem(0)
            lastQuery = query
        }
    }
    val (categories, documents) = settingsSearchCatalog(isPlayer, includeRows = query.isNotBlank())
    val index = remember(documents) { SettingsSearchIndex(documents, { it.title }, { it.searchText }, { it.rowId }) }
    val matches = remember(index, query) { index.search(query) }
    val modelDocuments = remember(documents) {
        documents.filter { canSuggestSetting(it.rowId, it.terms) }
            .map { SettingsSearchDocument(it.id, it.title, it.searchText) }
    }
    val meaning = remember(context) { SettingsMeaningSearch.get(context) }
    val suggestions = meaning.suggestions(query, modelDocuments, matches.map { it.id }.toSet())
    val related = remember(documents, suggestions) {
        val byId = documents.associateBy { it.id }
        suggestions.ids.mapNotNull(byId::get)
    }

    if (query.isNotBlank() && matches.isEmpty() && related.isEmpty() && !suggestions.searching) {
        val status = if (suggestions.unavailable) {
            androidStringResource(R.string.settings_search_meaning_unavailable)
        } else {
            stringResource(MR.strings.no_results_found)
        }
        EmptyScreen(status, modifier = Modifier.padding(padding))
        return
    }

    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = padding) {
        if (query.isBlank()) {
            items(categories, key = { it.id }) { result ->
                SettingsSectionRow(result.title, result.destination.icon, onClick = { onOpen(result) })
            }
        } else {
            items(matches, key = { it.id }) { SearchResultRow(it, onOpen) }
            if (suggestions.searching) {
                item("index-progress") { SearchPreparation(suggestions.indexing) }
            }
            if (related.isNotEmpty()) {
                item("suggestions") {
                    Text(
                        text = androidStringResource(R.string.settings_search_suggestions),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp).semantics { heading() },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(related, key = { it.id }) { SearchResultRow(it, onOpen) }
            }
        }
    }
}

@Composable
private fun SearchPreparation(indexing: Int?) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val progress = indexing?.takeIf { it in 0..99 }
        val text = if (progress == null) {
            androidStringResource(R.string.settings_search_suggesting)
        } else {
            androidStringResource(R.string.settings_search_indexing, progress)
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (progress == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun settingsSearchCatalog(
    isPlayer: Boolean,
    includeRows: Boolean,
): Pair<List<SettingsSearchResult>, List<SettingsSearchResult>> {
    val main = if (isPlayer) emptyList() else SettingsMainScreen.destinations
    val playerLabel = stringResource(AYMR.strings.label_player_settings)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val categories = (main + PlayerSettingsMainScreen.destinations).map { destination ->
        SettingsSearchResult(destination, stringResource(destination.titleRes), "", null)
    }
    val documents = if (!includeRows) {
        emptyList()
    } else {
        categories.flatMapIndexed { index, category ->
            key(category.id) {
                val directory = androidStringResource(category.destination.group)
                val path = if (!isPlayer && index >= main.size) {
                    listOf(playerLabel, category.title)
                } else {
                    listOf(directory, category.title)
                }
                searchEntries(category, path, rtl)
            }
        }
    }
    return categories to documents
}

@Composable
private fun SearchResultRow(result: SettingsSearchResult, onOpen: (SettingsSearchResult) -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(role = Role.Button) { onOpen(result) }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(result.title, style = MaterialTheme.typography.titleMedium)
        if (result.breadcrumbs.isNotBlank()) {
            Text(
                result.breadcrumbs,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun searchEntries(
    category: SettingsSearchResult,
    path: List<String>,
    rtl: Boolean,
): List<SettingsSearchResult> {
    fun breadcrumb(labels: List<String>): String =
        if (rtl) labels.asReversed().joinToString(" ‹ ") else labels.joinToString(" › ")

    val categoryAliases = when (category.route) {
        SettingsAppUpdatesScreen -> androidStringResource(R.string.settings_search_updates_terms)
        AboutScreen -> androidStringResource(R.string.settings_search_about_terms)
        SettingsMeaningSearchScreen -> androidStringResource(R.string.settings_search_model_terms)
        else -> ""
    }
    val result = category.copy(breadcrumbs = breadcrumb(path.dropLast(1)), terms = categoryAliases)
    val screen = category.route as? SearchableSettings ?: return listOf(result)
    val preferences = screen.getPreferences()
    return buildList {
        add(result)
        preferences.toSettingsRows().filterIsInstance<SettingsRow.Item>().forEach { row ->
            val preference = row.preference
            if (!preference.enabled ||
                preference.title.isBlank() ||
                preference is Preference.PreferenceItem.InfoPreference
            ) {
                return@forEach
            }
            val group = row.group?.takeIf(String::isNotBlank)
            val description = when (preference) {
                is Preference.PreferenceItem.TextPreference -> preference.searchDescription
                is Preference.PreferenceItem.SwitchPreference -> preference.searchDescription
                is Preference.PreferenceItem.ListPreference<*> -> preference.searchDescription
                is Preference.PreferenceItem.CustomPreference -> preference.searchDescription
                else -> null
            }
            add(
                SettingsSearchResult(
                    category.destination,
                    preference.title,
                    breadcrumb(path + listOfNotNull(group)),
                    row.id,
                    description.orEmpty(),
                ),
            )
        }
    }
}

private data class SettingsSearchResult(
    val destination: SettingsDestination,
    val title: String,
    val breadcrumbs: String,
    val rowId: String?,
    val terms: String = "",
) {
    val route: DestinationScreen get() = destination.screen
    val id: String get() = route.javaClass.name + "/" + rowId.orEmpty()
    val searchText: String get() = "$breadcrumbs $terms"
}
