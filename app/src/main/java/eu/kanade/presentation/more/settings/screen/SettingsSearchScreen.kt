// Modified for Nyanime.
package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ChromeReaderMode
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.GetApp
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.UpIcon
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsAdvancedScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsAudioScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsDecoderScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsGesturesScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsPlayerScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsSubtitleScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsTorrentScreen
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import it.lorelore.nyanime.settings.SettingsSectionRow
import kotlinx.coroutines.flow.drop
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.icons.CustomIcons
import tachiyomi.presentation.core.icons.Magnet
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.util.runOnEnterKeyPressed
import androidx.compose.ui.res.stringResource as androidStringResource

class SettingsSearchScreen(
    val isPlayer: Boolean = false,
) : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val softKeyboardController = LocalSoftwareKeyboardController.current
        val focusManager = LocalFocusManager.current
        val focusRequester = remember { FocusRequester() }
        val listState = rememberLazyListState()

        // Hide keyboard on change screen
        DisposableEffect(Unit) {
            onDispose {
                softKeyboardController?.hide()
            }
        }

        LaunchedEffect(listState, focusManager) {
            snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
                if (scrolling) focusManager.clearFocus()
            }
        }

        // Request text field focus on launch
        LaunchedEffect(focusRequester) {
            focusRequester.requestFocus()
        }

        val textFieldState = rememberTextFieldState()
        Scaffold(
            topBar = {
                Column {
                    TopAppBar(
                        navigationIcon = {
                            if (navigator.canPop) {
                                IconButton(onClick = navigator::pop) {
                                    UpIcon()
                                }
                            }
                        },
                        title = {
                            BasicTextField(
                                state = textFieldState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .runOnEnterKeyPressed(action = focusManager::clearFocus),
                                textStyle = MaterialTheme.typography.bodyLarge
                                    .copy(color = MaterialTheme.colorScheme.onSurface),
                                lineLimits = TextFieldLineLimits.SingleLine,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                onKeyboardAction = { focusManager.clearFocus() },
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                decorator = {
                                    if (textFieldState.text.isEmpty()) {
                                        Text(
                                            text = stringResource(
                                                resource = if (isPlayer) {
                                                    AYMR.strings.action_search_player_settings
                                                } else {
                                                    MR.strings.action_search_settings
                                                },
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                    }
                                    it()
                                },
                            )
                        },
                        actions = {
                            if (textFieldState.text.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        textFieldState.clearText()
                                        focusRequester.requestFocus()
                                        softKeyboardController?.show()
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = androidStringResource(R.string.store_clear_search),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                    )
                    HorizontalDivider()
                }
            },
        ) { contentPadding ->
            SearchResult(
                field = textFieldState,
                isPlayer = isPlayer,
                listState = listState,
                contentPadding = contentPadding,
            ) { screen, highlight ->
                SearchableSettings.highlightKey = highlight
                navigator.replace(screen)
            }
        }
    }
}

@Composable
private fun SearchResult(
    field: TextFieldState,
    isPlayer: Boolean,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onOpen: (SearchableSettings, String?) -> Unit,
) {
    // Only the blank/nonblank boundary should recompose the screen preference providers.
    val searching by remember(field) { derivedStateOf { field.text.isNotBlank() } }
    val sections = remember(isPlayer) { if (isPlayer) playerSettingScreens else settingScreens + playerSettingScreens }
    LaunchedEffect(field, listState) {
        snapshotFlow { field.text.toString() }.drop(1).collect { listState.requestScrollToItem(0) }
    }
    if (!searching) {
        LazyColumn(modifier = Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
            itemsIndexed(sections, key = { index, _ -> "section:$index" }) { index, (screen, icon) ->
                if (index == 0 || !isPlayer && index == settingScreens.size) {
                    Text(
                        text = stringResource(
                            if (isPlayer || index > 0) {
                                AYMR.strings.label_player_settings
                            } else {
                                MR.strings.label_settings
                            },
                        ),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp).semantics { heading() },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SettingsSectionRow(
                    title = stringResource(screen.getTitleRes()),
                    icon = icon,
                    onClick = { onOpen(screen, null) },
                )
            }
        }
        return
    }

    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val playerLabel = stringResource(AYMR.strings.label_player_settings)
    val entries = sections.mapIndexed { index, (screen, _) ->
        val title = stringResource(screen.getTitleRes())
        val prefix = if (!isPlayer && index >= settingScreens.size) listOf(playerLabel, title) else listOf(title)
        val preferences = screen.getPreferences()
        remember(preferences, prefix, isLtr, screen) { searchableEntries(screen, prefix, isLtr, preferences) }
    }.flatten()
    val index = remember(entries) {
        SettingsSearchIndex(
            entries = entries,
            title = { it.title },
            details = { "${it.breadcrumbs} ${it.subtitle.orEmpty()}" },
        )
    }
    MatchingPreferences(field, index, listState, contentPadding, onOpen)
}

@Composable
private fun MatchingPreferences(
    field: TextFieldState,
    index: SettingsSearchIndex<SearchResultItem>,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onOpen: (SearchableSettings, String?) -> Unit,
) {
    val query = field.text.toString()
    val matches = remember(index, query) { index.search(query) }
    if (matches.isEmpty()) {
        EmptyScreen(stringResource(MR.strings.no_results_found))
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
        // Positional keys are unique even when two translated preferences have the same title and section.
        items(matches) { item ->
            Column(
                modifier = Modifier.fillMaxWidth()
                    .clickable(role = Role.Button) { onOpen(item.route, item.title) }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.title,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 2,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = item.breadcrumbs,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 2,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private fun searchableEntries(
    screen: SearchableSettings,
    prefix: List<String>,
    isLtr: Boolean,
    preferences: List<Preference>,
): List<SearchResultItem> = buildList {
    fun appendItem(item: Preference.PreferenceItem<*>, path: List<String>) {
        if (!item.enabled || item.title.isBlank() || item is Preference.PreferenceItem.InfoPreference) return
        val breadcrumb = if (isLtr) path.joinToString(" › ") else path.asReversed().joinToString(" ‹ ")
        val subtitle = item.subtitle?.takeUnless { it == "%s" || item is Preference.PreferenceItem.MPVConfPreference }
        add(SearchResultItem(screen, item.title, subtitle, breadcrumb))
    }
    for (preference in preferences) {
        if (!preference.enabled) continue
        when (preference) {
            is Preference.PreferenceGroup -> {
                val path = if (preference.title.isBlank()) prefix else prefix + preference.title
                preference.preferenceItems.forEach { appendItem(it, path) }
            }
            is Preference.PreferenceItem<*> -> appendItem(preference, prefix)
        }
    }
}

private val playerSettingScreens = listOf(
    PlayerSettingsPlayerScreen to Icons.Outlined.PlayCircleOutline,
    PlayerSettingsGesturesScreen to Icons.Outlined.Gesture,
    PlayerSettingsDecoderScreen to Icons.Outlined.Memory,
    PlayerSettingsSubtitleScreen to Icons.Outlined.Subtitles,
    PlayerSettingsAudioScreen to Icons.Outlined.Audiotrack,
    PlayerSettingsTorrentScreen to CustomIcons.Magnet,
    PlayerSettingsAdvancedScreen to Icons.Outlined.Code,
)

private val settingScreens = listOf(
    SettingsAppearanceScreen to Icons.Outlined.Palette,
    SettingsReleaseNotificationsScreen to Icons.Outlined.NotificationsActive,
    SettingsLibraryScreen to Icons.Outlined.CollectionsBookmark,
    SettingsReaderScreen to Icons.AutoMirrored.Outlined.ChromeReaderMode,
    SettingsDownloadScreen to Icons.Outlined.GetApp,
    SettingsTrackingScreen to Icons.Outlined.Sync,
    SettingsBrowseScreen to Icons.Outlined.Explore,
    SettingsDataScreen to Icons.Outlined.Storage,
    SettingsSecurityScreen to Icons.Outlined.Security,
    SettingsAdvancedScreen to Icons.Outlined.Code,
)

private data class SearchResultItem(
    val route: SearchableSettings,
    val title: String,
    val subtitle: String?,
    val breadcrumbs: String,
)
