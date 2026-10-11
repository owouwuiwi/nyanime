package eu.kanade.tachiyomi.ui.discovery.manga

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.discovery.HomeLoadingTransition
import eu.kanade.presentation.discovery.HomeMangaLoadingSkeleton
import eu.kanade.presentation.discovery.manga.MangaHomeContent
import eu.kanade.presentation.discovery.rememberWeekPosition
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.browse.BrowseTab
import eu.kanade.tachiyomi.ui.browse.manga.source.browse.BrowseMangaSourceScreen
import eu.kanade.tachiyomi.ui.discovery.DiscoveryHomePage
import eu.kanade.tachiyomi.ui.discovery.DiscoveryTab
import eu.kanade.tachiyomi.ui.discovery.rememberFeaturedLibraryActions
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import eu.kanade.tachiyomi.ui.interests.MangaSuggestions
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.updates.AcknowledgeUpdateNoticeWhenVisible
import eu.kanade.tachiyomi.ui.updates.MangaUpdatesScreen
import eu.kanade.tachiyomi.ui.updates.hasNewLibraryUpdateNotice
import eu.kanade.tachiyomi.ui.updates.inboxKey
import eu.kanade.tachiyomi.ui.updates.markLibraryUpdateNoticesSeen
import kotlinx.coroutines.flow.collectLatest
import tachiyomi.domain.discovery.SourceHomeRequest
import tachiyomi.domain.discovery.SourceHomeSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
internal fun MangaHomeTabContent(
    page: DiscoveryHomePage.Manga,
    active: Boolean,
    onCycleCategory: () -> Unit,
) {
    val model = page.model
    val state by model.state.collectAsState()
    val navigator = LocalNavigator.currentOrThrow
    val homeKey = if (state.mixed) "" else state.selected?.key.orEmpty()
    val library = rememberFeaturedLibraryActions(active)
    val seenNotices = remember { Injekt.get<UiPreferences>().lastSeenMangaUpdateNotice() }
    val lastSeenAt by remember(seenNotices) { seenNotices.changes() }.collectAsState(initial = seenNotices.get())
    val autoAcknowledge = remember { Injekt.get<UiPreferences>().autoAcknowledgeHomeUpdates() }
    val acknowledgeOnScroll by remember(autoAcknowledge) { autoAcknowledge.changes() }
        .collectAsState(initial = autoAcknowledge.get())
    val classicHome = remember { Injekt.get<UiPreferences>().classicHomeLayout() }
    val classic by remember(classicHome) { classicHome.changes() }.collectAsState(initial = classicHome.get())
    val listState = rememberSaveable(homeKey, classic, saver = LazyListState.Saver) { LazyListState() }
    val rememberWeek = rememberWeekPosition(page.key, listState, active)
    DiscoveryTab.HandleHomeReselect(listState, onCycleCategory, active)
    val updateKeys = remember(state.updates) { state.updates.map { it.inboxKey() }.toSet() }
    val hasNewUpdates = hasNewLibraryUpdateNotice(updateKeys, lastSeenAt)
    // The cinema layout keeps the personal rows immediately below the source picker and hero.
    val hasHero = if (classic) state.selected != null && !state.offline else state.hasFeaturedFeed
    val hasMissingNotice = classic && !state.initializing && state.homes.isEmpty() && !state.offline
    val updatesIndex = listOf(
        hasHero,
        state.homes.size > 1 && !state.offline,
        state.history.isNotEmpty(),
        hasMissingNotice,
    ).count { it }
    DiscoveryTab.HandleHomeUpdateRequest(listState, page.key, updatesIndex, active)
    AcknowledgeUpdateNoticeWhenVisible(
        listState,
        "personal-updates",
        updateKeys,
        active && hasNewUpdates && acknowledgeOnScroll,
        seenNotices,
        eu.kanade.presentation.discovery.LocalHomeContentInset.current,
    )
    val openUpdates: () -> Unit = {
        markLibraryUpdateNoticesSeen(seenNotices, updateKeys)
        navigator.push(MangaUpdatesScreen)
    }
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val selectedHome = state.selected
    var pendingArchiveSection by rememberSaveable { mutableStateOf<String?>(null) }
    val filterProviders = remember(state.homes, state.mixed, state.initializing, state.offline, selectedHome) {
        state.filterArchiveProviders
    }
    val choosingFilterArchive = pendingArchiveSection == SourceHomeRequest.SEARCH
    val archiveSources = remember(state.homes, state.mixed, selectedHome, pendingArchiveSection, filterProviders) {
        when (val section = pendingArchiveSection) {
            null -> emptyList()
            SourceHomeRequest.SEARCH -> filterProviders.map { it to it.search?.selections.orEmpty() }
            else -> state.activeProviders.archivesForSection(section)
        }
    }

    fun openArchive(sourceId: Long, filters: Map<String, String>, openFilters: Boolean = false) {
        navigator.push(BrowseMangaSourceScreen(sourceId, "", filters, openFilters = openFilters))
    }

    if (active && !state.offline && archiveSources.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingArchiveSection = null },
            title = { Text(stringResource(R.string.home_choose_source)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(archiveSources, key = { (source, _) -> source.key }) { (source, filters) ->
                        TextButton(
                            onClick = {
                                pendingArchiveSection = null
                                openArchive(source.id, filters, openFilters = choosingFilterArchive)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                        ) {
                            Text(
                                listOf(source.sourceName, source.language.uppercase()).filter { it.isNotBlank() }
                                    .joinToString(" · "),
                                Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingArchiveSection = null }) {
                    Text(stringResource(R.string.home_cancel))
                }
            },
        )
    }
    DisposableEffect(model, active) { onDispose { model.cancelOpening() } }
    LaunchedEffect(model, active) {
        if (!active) return@LaunchedEffect
        model.events.collectLatest { event ->
            when (event) {
                is MangaHomeScreenModel.Event.Read ->
                    context.startActivity(ReaderActivity.newIntent(context, event.mangaId, event.chapterId))
                is MangaHomeScreenModel.Event.Details -> navigator.push(MangaScreen(event.mangaId))
                is MangaHomeScreenModel.Event.Error -> snackbar.showSnackbar(event.message)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        HomeLoadingTransition(
            loading = state.initializing,
            placeholder = { HomeMangaLoadingSkeleton() },
        ) {
            MangaHomeContent(
                state = state,
                rememberWeekPosition = rememberWeek,
                onRefresh = model::refresh,
                onSelectHome = model::selectHome,
                onSelectAll = model::selectAll,
                onManga = { navigator.push(MangaScreen(it.id, fromSource = true)) },
                libraryAction = { library.manga(it) },
                suggestions = {
                    MangaSuggestions(model, active) { navigator.push(MangaScreen(it.id, fromSource = true)) }
                },
                onChapter = model::openChapter,
                onResume = model::resume,
                onExplore = { state.archiveDestination(page.homeId)?.let(navigator::push) },
                onFilters = if (filterProviders.isEmpty()) {
                    null
                } else {
                    {
                        val source = filterProviders.singleOrNull()
                        if (source == null) {
                            pendingArchiveSection = SourceHomeRequest.SEARCH
                        } else {
                            openArchive(source.id, source.search?.selections.orEmpty(), openFilters = true)
                        }
                    }
                },
                onGenre = { state.archiveDestination(page.homeId, it)?.let(navigator::push) },
                onMore = { section ->
                    val providers = if (state.mixed) state.homes else listOfNotNull(selectedHome)
                    val archives = providers.archivesForSection(section.id)
                    when {
                        state.mixed && state.rows[section.id]?.page?.hasNextPage == true ->
                            model.loadSection(section.id, next = true)
                        archives.size > 1 -> pendingArchiveSection = section.id
                        archives.size == 1 -> {
                            val (source, filters) = archives.single()
                            openArchive(source.id, filters)
                        }
                        state.rows[section.id]?.page?.hasNextPage == true ->
                            model.loadSection(section.id, next = true)
                    }
                },
                onRetry = { model.loadSection(it) },
                onEnsureSection = model::ensureSection,
                onStore = {
                    BrowseTab.showExtension()
                    navigator.push(BrowseTab)
                },
                onBrowseSources = { navigator.push(MangaHomeBrowseSourcesScreen) },
                onUpdates = openUpdates,
                onUpdate = { update ->
                    model.dismissUpdate(update)
                    context.startActivity(ReaderActivity.newIntent(context, update.mangaId, update.chapterId))
                },
                listState = listState,
                classic = classic,
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

private fun List<SourceHomeSource>.archivesForSection(sectionId: String) =
    mapNotNull { source ->
        val filters = source.sections.firstOrNull { it.id == sectionId }?.moreSelections ?: return@mapNotNull null
        source to filters
    }
