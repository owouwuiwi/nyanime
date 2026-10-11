package eu.kanade.tachiyomi.ui.search

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.discovery.LocalDiscoveryHeaderHost
import eu.kanade.presentation.discovery.LocalHomeContentActive
import eu.kanade.presentation.discovery.SourceHomeWordmark
import eu.kanade.presentation.motion.ModernMotion
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.TabOptions
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.privacy.privacyRegion
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.browse.anime.source.browse.BrowseAnimeSourceScreen
import eu.kanade.tachiyomi.ui.browse.manga.source.browse.BrowseMangaSourceScreen
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import eu.kanade.tachiyomi.ui.home.searchContentPadding
import eu.kanade.tachiyomi.ui.privacy.PrivacyArea
import eu.kanade.tachiyomi.ui.watch.WatchTogetherButton
import it.lorelore.nyanime.presentation.main.MainSearchResults
import it.lorelore.nyanime.presentation.main.SearchArtworkKind
import it.lorelore.nyanime.presentation.main.SearchResultMotion
import it.lorelore.nyanime.presentation.main.SearchResultsAction
import it.lorelore.nyanime.presentation.main.SearchResultsState
import tachiyomi.domain.search.SearchMedium
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

val LocalUnifiedSearch = compositionLocalOf<UnifiedSearchScreenModel?> { null }

data object UnifiedSearchTab : Tab {
    override val options: TabOptions
        @Composable
        get() =
            TabOptions(
                2u,
                stringResource(R.string.unified_search_search),
                rememberVectorPainter(Icons.Outlined.Search),
            )

    @Composable
    override fun Content() {
        if (eu.kanade.tachiyomi.ui.news.LocalNewsSearch.current) {
            eu.kanade.tachiyomi.ui.news.NewsContent(
                requireNotNull(eu.kanade.tachiyomi.ui.news.LocalNewsModel.current),
                search = true,
            )
            return
        }
        val model = requireNotNull(LocalUnifiedSearch.current)
        val pane by model.searchPane.collectAsState(initial = model.state.value.paneState())
        val visible = LocalHomeContentActive.current
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val focusManager = LocalFocusManager.current
        var chosen by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(pane.searchRevision, visible) { chosen = null }
        val open: (UnifiedSearchTarget) -> Unit = { target ->
            chosen = null
            if (target.medium == SearchMedium.VIDEO) {
                navigator.push(AnimeScreen(target.id))
            } else {
                navigator.push(MangaScreen(target.id))
            }
        }
        UnifiedSearchContent(
            pane = pane,
            model = model,
            visible = visible,
            onOpen = { card ->
                focusManager.clearFocus()
                val live = card.entry.tvChannel
                if (live != null) {
                    eu.kanade.tachiyomi.ui.tv.TvActions.play(context, live)
                } else if (card.entry.novel != null) {
                    navigator.push(
                        it.lorelore.nyanime.novel.ui.NovelDetailsScreen(
                            card.entry.source,
                            card.entry.url,
                        ),
                    )
                } else if (card.targets.size == 1) {
                    open(card.targets.single())
                } else {
                    chosen = card.key
                }
            },
            onAdvanced = { route, selected ->
                val state = model.state.value
                model.showPanel(null)
                val section = UnifiedSearchFilters.section(route, selected)
                if (route.tv) {
                    navigator.push(eu.kanade.tachiyomi.ui.tv.TvBrowseScreen())
                } else if (route.medium == SearchMedium.VIDEO) {
                    navigator.push(
                        BrowseAnimeSourceScreen(
                            route.source,
                            state.query,
                            section,
                            route.home?.browseFilters.orEmpty(),
                        ),
                    )
                } else {
                    navigator.push(
                        BrowseMangaSourceScreen(
                            route.source,
                            state.query,
                            section?.selections.orEmpty(),
                        ),
                    )
                }
            },
        )
        chosen?.takeIf { visible }?.let { key ->
            val state by model.state.collectAsState()
            val card = state.results.cards.firstOrNull { it.key == key } ?: return@let
            UnifiedSearchSheet(onDismiss = { chosen = null }, title = card.entry.title) {
                LazyColumn(Modifier.heightIn(max = 540.dp)) {
                    items(card.targets, key = { "${it.medium}:${it.id}" }) { target ->
                        val route =
                            state.routes.firstOrNull {
                                !it.tv && it.source == target.source && it.medium == target.medium
                            }
                        Row(
                            Modifier.fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(role = Role.Button) { open(target) }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    route?.name ?: target.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (route != null && !target.title.equals(card.entry.title, ignoreCase = true)) {
                                    Text(
                                        target.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            route?.language?.takeIf { it.isNotBlank() }?.let { language ->
                                Text(
                                    language.uppercase(),
                                    Modifier.widthIn(max = 84.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnifiedSearchContent(
    pane: SearchPaneState,
    model: UnifiedSearchScreenModel,
    visible: Boolean,
    onOpen: (UnifiedSearchCard) -> Unit,
    onAdvanced: (UnifiedSearchRoute, List<UnifiedSearchGenre>) -> Unit,
) {
    val published by model.renderedResults.collectAsState()
    val frame = if (published.view.scrollRevision == pane.searchRevision) {
        published
    } else {
        remember(pane.searchRevision) {
            val search = model.state.value
            if (search.open && search.scrollRevision == pane.searchRevision) {
                search.presentResults()
            } else {
                SearchResultsPresentation(view = SearchResultsState(scrollRevision = pane.searchRevision))
            }
        }
    }
    val motion = appMotionEnabled()
    val context = LocalContext.current
    var announcedFilters by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(visible, pane.removedFilters) {
        if (visible && pane.removedFilters > announcedFilters) {
            android.widget.Toast.makeText(
                context,
                R.string.unified_search_filters_removed,
                android.widget.Toast.LENGTH_SHORT,
            )
                .show()
            announcedFilters = pane.removedFilters
        }
    }
    Column(Modifier.fillMaxSize().privacyRegion(PrivacyArea.SEARCH)) {
        if (LocalDiscoveryHeaderHost.current == null) {
            Row(
                Modifier.fillMaxWidth()
                    .statusBarsPadding()
                    .heightIn(min = 54.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SourceHomeWordmark(null, Modifier.weight(1f))
                WatchTogetherButton()
                IconButton(onClick = { model.showPanel(UnifiedSearchPanel.SETTINGS) }) {
                    Icon(Icons.Outlined.Tune, stringResource(R.string.unified_search_settings))
                }
            }
            UnifiedSearchGenreBar(model)
        }
        MainSearchResults(
            state = frame.view,
            contentPadding = searchContentPadding(horizontal = 16.dp, top = 8.dp),
            motion = if (motion) {
                SearchResultMotion(
                    ModernMotion.PAGE_MILLIS,
                    ModernMotion.RESIZE_MILLIS,
                    ModernMotion.EXIT_MILLIS,
                )
            } else {
                null
            },
            artwork = { card, modifier ->
                val data = frame.artwork[card.key]
                var failed by remember(card.key, data) { mutableStateOf(false) }
                if (data == null || failed) {
                    Box(modifier, contentAlignment = Alignment.Center) {
                        val icon = when (card.kind) {
                            SearchArtworkKind.Live -> Icons.Outlined.LiveTv
                            SearchArtworkKind.Video -> Icons.Outlined.Movie
                            SearchArtworkKind.Manga, SearchArtworkKind.Novel -> Icons.Outlined.AutoStories
                        }
                        Icon(icon, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    // The grid owns the entrance transition and the card already announces its title.
                    val request = remember(context, data) {
                        ImageRequest.Builder(context).data(data).crossfade(false).build()
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = if (card.kind == SearchArtworkKind.Live) ContentScale.Fit else ContentScale.Crop,
                        modifier = modifier,
                        onError = { failed = true },
                    )
                }
            },
            onAction = action@{ action ->
                if (!visible || !model.state.value.open || model.state.value.scrollRevision != pane.searchRevision) {
                    return@action
                }
                when (action) {
                    is SearchResultsAction.Open -> model.state.value.results.cards.firstOrNull {
                        it.key == action.key
                    }?.let(onOpen)
                    is SearchResultsAction.ViewportChanged -> model.onResultsViewportChanged(
                        action.nearEnd,
                        action.reading,
                    )
                    SearchResultsAction.ChooseCategory -> model.showPanel(UnifiedSearchPanel.CATEGORIES)
                    SearchResultsAction.OpenAssistance -> model.showPanel(UnifiedSearchPanel.ASSISTANCE)
                    SearchResultsAction.ShowOtherTitles -> model.showOtherResults()
                    SearchResultsAction.ClearGenres -> model.clearGenres()
                    SearchResultsAction.ClearExtensions -> model.clearExtensions()
                    SearchResultsAction.ClearCategory -> model.selectCategory(null)
                    SearchResultsAction.Retry -> model.retryFailures()
                    SearchResultsAction.LoadMore -> model.loadMore()
                }
            },
        )
    }
    pane.panel?.takeIf { visible }?.let { panel ->
        val state by model.state.collectAsState()
        UnifiedSearchPanelContent(panel, state, model, onAdvanced)
    }
}

@Composable
private fun categoryLabel(state: UnifiedSearchState): String =
    state.categories.firstOrNull { it.id == state.category }?.title
        ?: stringResource(R.string.unified_search_all)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnifiedSearchSheet(
    onDismiss: () -> Unit,
    title: String,
    onApply: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (onApply != null) {
                    FilledTonalButton(onClick = onApply, modifier = Modifier.testTag("unified_search_apply")) {
                        Text(stringResource(R.string.search_apply_filters))
                    }
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, stringResource(R.string.action_close)) }
            }
            content()
        }
    }
}

@Composable
private fun UnifiedSearchPanelContent(
    panel: UnifiedSearchPanel,
    state: UnifiedSearchState,
    model: UnifiedSearchScreenModel,
    onAdvanced: (UnifiedSearchRoute, List<UnifiedSearchGenre>) -> Unit,
) {
    val preferences = remember { Injekt.get<SourcePreferences>() }
    // Keep an uncommitted draft across the genre and extension pages. Back or swipe cancels.
    var genres by remember(state.selectedGenres, state.genres) { mutableStateOf(state.selectedGenres) }
    var extensions by remember(state.selectedExtensions, state.extensions) { mutableStateOf(state.selectedExtensions) }
    val filters = panel == UnifiedSearchPanel.FILTERS || panel == UnifiedSearchPanel.EXTENSIONS
    UnifiedSearchSheet(
        onDismiss = { model.showPanel(null) },
        onApply = if (filters) {
            { model.applyFilters(genres, extensions) }
        } else {
            null
        },
        title =
        stringResource(
            when (panel) {
                UnifiedSearchPanel.CATEGORIES -> R.string.unified_search_categories
                UnifiedSearchPanel.FILTERS -> R.string.unified_search_filters
                UnifiedSearchPanel.EXTENSIONS -> R.string.unified_search_choose_extensions
                UnifiedSearchPanel.ASSISTANCE -> R.string.unified_search_search_help
                UnifiedSearchPanel.SETTINGS -> R.string.unified_search_settings
            },
        ),
    ) {
        LazyColumn(
            Modifier.heightIn(max = 540.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when (panel) {
                UnifiedSearchPanel.CATEGORIES -> {
                    item {
                        UnifiedSearchCategoryRow(
                            stringResource(R.string.unified_search_all),
                            state.category == null,
                        ) {
                            model.selectCategory(null)
                            model.showPanel(null)
                        }
                    }
                    items(state.categories, key = { it.orderKey }) { category ->
                        UnifiedSearchCategoryRow(
                            category.title,
                            category.id == state.category,
                        ) {
                            model.selectCategory(category.id)
                            model.showPanel(null)
                        }
                    }
                }
                UnifiedSearchPanel.FILTERS -> {
                    val draft = state.copy(selectedGenres = genres, selectedExtensions = extensions)
                    val eligible = draft.eligible.distinctBy { Triple(it.medium, it.source, it.tv) }
                    item {
                        TextButton(onClick = { model.showPanel(UnifiedSearchPanel.EXTENSIONS) }) {
                            Text(stringResource(R.string.unified_search_choose_extensions))
                        }
                    }
                    item {
                        Text(
                            stringResource(
                                R.string.unified_search_supported_sources,
                                eligible.size,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (genres.isNotEmpty()) {
                        item {
                            TextButton(onClick = { genres = emptySet() }) {
                                Text(stringResource(R.string.unified_search_clear_filters))
                            }
                        }
                    }
                    items(state.genres, key = { it.key }) { genre ->
                        UnifiedSearchCategoryRow(
                            genre.label,
                            genre.key in genres,
                        ) {
                            genres = if (genre.key in genres) genres - genre.key else genres + genre.key
                        }
                    }
                    if (eligible.any { it.medium != SearchMedium.NOVEL }) {
                        item {
                            Text(
                                stringResource(R.string.unified_search_advanced),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(top = 20.dp),
                            )
                        }
                    }
                    items(
                        eligible.filter { it.medium != SearchMedium.NOVEL },
                        key = { it.key },
                    ) { route ->
                        TextButton(
                            onClick = {
                                onAdvanced(route, draft.selected)
                            },
                        ) {
                            val labels = listOf(route.name, route.language.uppercase()).filter(String::isNotBlank)
                            Text(labels.joinToString(" · "))
                        }
                    }
                }
                UnifiedSearchPanel.EXTENSIONS -> {
                    item(key = "edit-genres") {
                        TextButton(onClick = { model.showPanel(UnifiedSearchPanel.FILTERS) }) {
                            Text(stringResource(R.string.unified_search_filters))
                        }
                    }
                    item(key = "all-extensions") {
                        UnifiedSearchCategoryRow(
                            stringResource(R.string.unified_search_all_extensions),
                            extensions.isEmpty(),
                            { extensions = emptySet() },
                        )
                    }
                    if (state.extensions.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.unified_search_extensions_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                    state.extensions.groupBy(UnifiedSearchExtension::medium).forEach { (medium, group) ->
                        item(key = "extension-medium:$medium") {
                            Text(
                                stringResource(
                                    if (medium == SearchMedium.VIDEO) {
                                        R.string.unified_search_video
                                    } else {
                                        R.string.unified_search_manga
                                    },
                                ),
                                modifier = Modifier.padding(start = 12.dp, top = 12.dp),
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        items(group, key = UnifiedSearchExtension::key) { extension ->
                            UnifiedSearchCategoryRow(extension.name, extension.key in extensions) {
                                extensions = if (extension.key in extensions) {
                                    extensions - extension.key
                                } else {
                                    extensions + extension.key
                                }
                            }
                        }
                    }
                }
                UnifiedSearchPanel.ASSISTANCE -> {
                    item {
                        TextButton(
                            onClick = {
                                model.toggleExact()
                                model.showPanel(null)
                            },
                        ) {
                            Text(
                                stringResource(
                                    if (state.exact) {
                                        R.string.search_smart_resume
                                    } else {
                                        R.string.search_exact
                                    },
                                ),
                            )
                        }
                    }
                    items(
                        state.assistance.values
                            .flatMap {
                                it.suggestions
                            }
                            .distinctBy {
                                it.title
                            },
                        key = {
                            it.title
                        },
                    ) { suggestion ->
                        TextButton(
                            onClick = {
                                model.useSuggestion(suggestion.title)
                                model.showPanel(null)
                            },
                        ) {
                            Text(suggestion.title)
                        }
                    }
                }
                UnifiedSearchPanel.SETTINGS -> {
                    item {
                        UnifiedSearchSetting(
                            R.string.unified_search_remember,
                            preferences.rememberUnifiedSearch(),
                        )
                    }
                    item {
                        UnifiedSearchSetting(
                            R.string.unified_search_keyboard,
                            preferences.unifiedSearchKeyboardOnOpen(),
                        )
                    }
                    item {
                        UnifiedSearchSetting(
                            R.string.unified_search_live,
                            preferences.liveUnifiedSearch(),
                        )
                    }
                    item {
                        UnifiedSearchSetting(R.string.search_tolerant, preferences.tolerantSearch())
                    }
                    item {
                        UnifiedSearchSetting(
                            R.string.search_catalog_assistance,
                            preferences.onlineSearchAssistance(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnifiedSearchSetting(
    label: Int,
    preference: tachiyomi.core.common.preference.Preference<Boolean>,
) {
    val checked by preference.changes().collectAsState(initial = preference.get())
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = preference::set)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(label),
            Modifier.weight(1f).padding(end = 12.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun UnifiedSearchCategoryRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { this.selected = selected },
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            if (selected) {
                Icon(
                    Icons.Outlined.Check,
                    null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun UnifiedSearchGenreBar(model: UnifiedSearchScreenModel) {
    val state by model.searchFilters.collectAsState(initial = model.state.value.filterState())
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            UnifiedSearchGenrePill(
                selected = state.selectedGenres.isNotEmpty(),
                onClick = { model.showPanel(UnifiedSearchPanel.FILTERS) },
                label = stringResource(R.string.unified_search_filters),
                isFilter = true,
                count = state.selectedGenres.size,
            )
        }
        item(key = "extension-filter") {
            UnifiedSearchGenrePill(
                selected = state.extensionCount > 0,
                onClick = { model.showPanel(UnifiedSearchPanel.EXTENSIONS) },
                label = state.extensionName ?: stringResource(R.string.unified_search_extensions),
                count = if (state.extensionName == null) state.extensionCount else 0,
                modifier = Modifier.testTag("unified_search_extension_filter"),
            )
        }
        items(state.genres, key = { it.key }) { genre ->
            UnifiedSearchGenrePill(
                selected = genre.key in state.selectedGenres,
                onClick = { model.toggleGenre(genre.key) },
                label = genre.label,
            )
        }
    }
}

@Composable
private fun UnifiedSearchGenrePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    isFilter: Boolean = false,
    count: Int = 0,
    modifier: Modifier = Modifier,
) {
    val motion = appMotionEnabled()
    val colors = MaterialTheme.colorScheme
    val color by
        animateColorAsState(
            targetValue = if (selected) colors.onSurface else colors.surfaceContainerLow.copy(alpha = .8f),
            animationSpec = tween(if (motion) ModernMotion.RESIZE_MILLIS else 0),
            label = "unifiedSearchGenreSelection",
        )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = color,
        contentColor = if (selected) colors.surface else colors.onSurface,
        border = BorderStroke(1.dp, colors.onSurface.copy(alpha = .17f)),
        modifier = modifier.heightIn(min = 48.dp).semantics { this.selected = selected },
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isFilter) Icon(Icons.Outlined.Tune, null, Modifier.size(18.dp))
            Text(
                label,
                Modifier.widthIn(max = 220.dp),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (count > 0) Text(count.toString(), style = MaterialTheme.typography.labelLarge)
            if (selected && !isFilter && count == 0) Icon(Icons.Outlined.Check, null, Modifier.size(16.dp))
        }
    }
}
