package eu.kanade.tachiyomi.ui.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.discovery.ContinueWatchingRow
import eu.kanade.presentation.discovery.EditorialHomeAction
import eu.kanade.presentation.discovery.EditorialHomeSource
import eu.kanade.presentation.discovery.EditorialHomeSourcePicker
import eu.kanade.presentation.discovery.FeaturedCoverSkeleton
import eu.kanade.presentation.discovery.HomeHistoryActions
import eu.kanade.presentation.discovery.HomeLoadingSkeleton
import eu.kanade.presentation.discovery.HomeLoadingTransition
import eu.kanade.presentation.discovery.HomePosterRowSkeleton
import eu.kanade.presentation.discovery.HomeSelectionChip
import eu.kanade.presentation.discovery.LoadNotice
import eu.kanade.presentation.discovery.LocalAnimeRow
import eu.kanade.presentation.discovery.LocalSourceHomeArtworkMotion
import eu.kanade.presentation.discovery.SectionHeader
import eu.kanade.presentation.discovery.SourceFeaturedCarousel
import eu.kanade.presentation.discovery.SourceFeaturedSection
import eu.kanade.presentation.discovery.SourceHomeChoiceDialog
import eu.kanade.presentation.discovery.SourceHomeDateSelector
import eu.kanade.presentation.discovery.SourceHomeExploreBar
import eu.kanade.presentation.discovery.SourceHomePosterCard
import eu.kanade.presentation.discovery.SourceHomeRankingCard
import eu.kanade.presentation.discovery.awaitingContent
import eu.kanade.presentation.discovery.featuredCarouselAutoplay
import eu.kanade.presentation.discovery.settledEmpty
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.privacy.nsfwSourcePrivacy
import eu.kanade.presentation.theme.LocalNyanimeStyle
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.discovery.SourceHomeSourceChoice
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.privacy.PrivacyMedia
import eu.kanade.tachiyomi.ui.updates.AcknowledgeUpdateNoticeWhenVisible
import eu.kanade.tachiyomi.ui.updates.UpdatesTab
import eu.kanade.tachiyomi.ui.updates.dismissLibraryUpdate
import eu.kanade.tachiyomi.ui.updates.hasNewLibraryUpdateNotice
import eu.kanade.tachiyomi.ui.updates.markLibraryUpdateNoticesSeen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import tachiyomi.domain.discovery.SectionState
import tachiyomi.domain.discovery.SourceHomeGroup
import tachiyomi.domain.discovery.SourceHomePage
import tachiyomi.domain.discovery.SourceHomeRequest
import tachiyomi.domain.discovery.SourceHomeSectionRole
import tachiyomi.domain.discovery.homeItemKey
import tachiyomi.domain.discovery.homePresentation
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.presentation.core.components.material.PullRefresh
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
internal fun DiscoveryTab.SourceHomeContent(
    page: DiscoveryHomePage.Source,
    active: Boolean,
    onCycleCategory: () -> Unit,
    classicHome: Boolean,
) {
    val model = page.model
    val screenState = remember(model) {
        model.state.map { it.copy(sections = emptyMap()) }.distinctUntilChanged()
    }
    val state by screenState.collectAsStateWithLifecycle(
        initialValue = model.state.value.copy(sections = emptyMap()),
    )
    HomeLoadingTransition(
        loading = state.access.loading,
        modifier = Modifier.fillMaxSize(),
        placeholder = { HomeLoadingSkeleton(withSourceAction = true) },
    ) {
        CompositionLocalProvider(LocalSourceHomeArtworkMotion provides false) {
            SourceHomeReadyContent(page, state, active, onCycleCategory, classicHome)
        }
    }
}

@Composable
private fun DiscoveryTab.SourceHomeReadyContent(
    page: DiscoveryHomePage.Source,
    state: SourceHomeScreenModel.State,
    active: Boolean,
    onCycleCategory: () -> Unit,
    classicHome: Boolean,
) {
    val homeKey = page.homeKey
    val model = page.model
    val navigator = LocalNavigator.currentOrThrow
    val context = LocalContext.current
    val dismissedUpdates = remember { Injekt.get<UiPreferences>().dismissedLibraryUpdates() }
    val seenNotices = remember { Injekt.get<UiPreferences>().lastSeenAnimeUpdateNotice() }
    val lastSeenAt by seenNotices.changes().collectAsState(initial = seenNotices.get())
    val autoAcknowledge = remember { Injekt.get<UiPreferences>().autoAcknowledgeHomeUpdates() }
    val acknowledgeOnScroll by autoAcknowledge.changes().collectAsState(initial = autoAcknowledge.get())
    val updateKeys = remember(state.updates.data) { state.updates.data.orEmpty().mapNotNull { it.updateKey }.toSet() }
    val scope = rememberCoroutineScope()
    val providerKey = state.access.selectedProviderKey
    val listState = rememberSaveable(homeKey, providerKey, classicHome, saver = LazyListState.Saver) { LazyListState() }
    val access = state.access
    val source = access.group
    if (source == null) {
        Text(
            "Questa Home non è disponibile",
            Modifier.padding(top = eu.kanade.presentation.discovery.LocalHomeContentInset.current).padding(16.dp),
        )
        return
    }
    HandleHomeReselect(listState, onCycleCategory, active)
    var pendingChoice by remember(providerKey) { mutableStateOf<Pair<Anime, Boolean>?>(null) }
    val openCard: (Anime, Boolean) -> Unit = { anime, playEpisode ->
        val id = SourceHomeSourceChoice.preferredAnimeId(context, anime)
        navigator.push(AnimeScreen(id, true, SourceHomeSourceChoice.episodeTarget(anime, id).takeIf { playEpisode }))
    }
    pendingChoice?.takeIf { active }?.let { (anime, playEpisode) ->
        SourceHomeChoiceDialog(
            anime,
            source,
            SourceHomeSourceChoice.preferredAnimeId(context, anime),
            { pendingChoice = null },
        ) { id, remember ->
            if (remember) SourceHomeSourceChoice.remember(context, anime, id)
            pendingChoice = null
            navigator.push(
                AnimeScreen(
                    id,
                    true,
                    SourceHomeSourceChoice.episodeTarget(anime, id).takeIf {
                        playEpisode
                    },
                ),
            )
        }
    }
    val chooseSource: (Anime, Boolean) -> Unit = { anime, play -> pendingChoice = anime to play }
    val openEpisode: (Anime) -> Unit = { anime ->
        anime.editorialEpisodeTarget()?.let { target ->
            navigator.push(AnimeScreen(anime.id, true, target))
        }
    }
    val artworkRefreshKey = state.artworkRefreshKey
    val rows = remember(source) { source.rows }
    val sourceIds = remember(source) { source.sourceIds }
    val nyanimeStyle = LocalNyanimeStyle.current
    val editorial = nyanimeStyle && !classicHome
    val viewing = rememberHomeViewingSignals(state.resume.data, editorial)
    KeepDiscoveryStartVisible(listState, viewing.resumeFirst)
    val classicFeaturedRow = remember(rows, classicHome, nyanimeStyle) {
        if (classicHome && nyanimeStyle) {
            rows.firstOrNull { row ->
                row.sections.singleOrNull()?.let { it.layout == "featured" && !it.supportsDate } == true
            }
        } else {
            null
        }
    }
    val heroSection = remember(rows, editorial, classicFeaturedRow, nyanimeStyle) {
        when {
            editorial -> {
                val eligible = rows.flatMap { it.sections }.filterNot { it.supportsDate }
                eligible.firstOrNull { it.editorialRole == SourceHomeSectionRole.FEATURED }
                    ?: eligible.firstOrNull {
                        it.layout == "posters" && it.editorialRole != SourceHomeSectionRole.RANKING
                    }
            }
            nyanimeStyle -> classicFeaturedRow?.sections?.single() ?: rows.firstOrNull()?.sections?.firstOrNull()
            else -> null
        }
    }
    val rotateFeatured = heroSection != null &&
        featuredCarouselAutoplay(listState, "hero:" + source.id, active) &&
        pendingChoice == null
    val rankings = stringResource(R.string.source_home_editorial_ranking)
    val browseRows = remember(rows, heroSection, editorial, classicFeaturedRow, rankings) {
        if (editorial) {
            val remaining = rows.filterNot {
                heroSection?.editorialRole == SourceHomeSectionRole.FEATURED &&
                    it.sections.singleOrNull() == heroSection
            }
            groupEditorialRankingPeriods(remaining, rankings).sortedBy { it.editorialRole.ordinal }
        } else {
            rows.filterNot { it.id == classicFeaturedRow?.id }
        }
    }
    val showArchive = editorial && !access.offline && source.searchable
    val compactHistory = editorial && state.resume.settledEmpty
    val categories = remember(source) { source.categories }
    val archiveWithHistory = showArchive && compactHistory && categories.isEmpty()
    val archive = stringResource(R.string.source_home_editorial_archive)
    val openArchive: () -> Unit = {
        navigator.push(SourceHomeListScreen(homeKey, SourceHomeRequest.SEARCH, archive, providerKey = providerKey))
    }
    val providers = remember(state.availableProviders) {
        state.availableProviders.map {
            val label = listOf(it.sourceName, it.language.uppercase()).filter(String::isNotBlank).joinToString(" · ")
            EditorialHomeSource(it.key, label.ifBlank { it.title }, it.branding)
        }
    }
    val showSourcePicker = providers.size > 1
    val refreshingState = remember(model) {
        model.state.map { state -> state.sections.values.any { it.loading } }.distinctUntilChanged()
    }
    val refreshing by refreshingState.collectAsStateWithLifecycle(
        initialValue = model.state.value.sections.values.any { it.loading },
    )
    val hasNewUpdates = hasNewLibraryUpdateNotice(updateKeys, lastSeenAt)
    val updatesSectionKey = "updates:" + source.id
    val updatesIndex = (if (!access.offline && heroSection != null) 1 else 0) +
        (if (showSourcePicker) 1 else 0) +
        1
    HandleHomeUpdateRequest(listState, page.key, updatesIndex, active)
    AcknowledgeUpdateNoticeWhenVisible(
        listState,
        updatesSectionKey,
        updateKeys,
        active && hasNewUpdates && acknowledgeOnScroll,
        seenNotices,
        eu.kanade.presentation.discovery.LocalHomeContentInset.current,
    )
    val openUpdatesScreen: () -> Unit = {
        markLibraryUpdateNoticesSeen(seenNotices, updateKeys)
        navigator.push(UpdatesTab)
    }
    LifecycleStartEffect(access, active) {
        if (active) model.onResume()
        onStopOrDispose { if (active) model.onPause() }
    }
    Box(Modifier.fillMaxSize()) {
        PullRefresh(
            indicatorOnGestureOnly = true,
            indicatorPadding = PaddingValues(top = eu.kanade.presentation.discovery.LocalHomeContentInset.current),
            refreshing = refreshing,
            enabled = !access.offline,
            onRefresh = model::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                modifier = Modifier.nsfwSourcePrivacy(PrivacyMedia.VIDEO, sourceIds),
                state = listState,
                contentPadding = PaddingValues(
                    top = eu.kanade.presentation.discovery.LocalHomeContentInset.current,
                    bottom =
                    24.dp + eu.kanade.tachiyomi.ui.home.LocalFloatingNavigationInset.current,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (showSourcePicker) {
                    item(key = "sources:" + source.id, contentType = "source_home_picker") {
                        EditorialHomeSourcePicker(providers, providerKey, model::selectProvider)
                    }
                }
                for (lead in discoveryLeadOrder(viewing.resumeFirst)) {
                    when (lead) {
                        DiscoveryLead.FEATURED -> {
                            if (!access.offline && heroSection != null) {
                                item(key = "hero:" + source.id, contentType = "source_home_hero") {
                                    LaunchedEffect(access, heroSection.id, active) {
                                        if (active) model.load(heroSection.id)
                                    }
                                    val featured =
                                        sourceHomeSectionState(model, heroSection.id, source, providerKey, sourceIds)
                                    val items = featured.data?.items.orEmpty()
                                    val ordered = remember(viewing, items) {
                                        viewing.rankFeatured(items) { it.genre.orEmpty() }
                                    }
                                    val hero = featured.copy(data = featured.data?.copy(items = ordered))
                                    val playEpisode = stringResource(R.string.source_home_editorial_play_episode)
                                    key(homeKey, providerKey, sourceIds, heroSection.id) {
                                        SourceFeaturedSection(
                                            state = hero,
                                            title = heroSection.title,
                                            refreshKey = state.artworkRefreshKey,
                                            autoplay = rotateFeatured,
                                            limit = CLASSIC_FALLBACK_HERO_LIMIT.takeIf {
                                                !editorial &&
                                                    classicFeaturedRow == null
                                            },
                                            onRetry = { model.load(heroSection.id, true) },
                                            onOpen = { openCard(it, false) },
                                            onSources = { pendingChoice = it to false },
                                            editorial = editorial,
                                            primaryAction = { anime ->
                                                if (anime.editorialEpisodeTarget() != null) {
                                                    EditorialHomeAction(playEpisode, { openEpisode(anime) })
                                                } else {
                                                    null
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        DiscoveryLead.RESUME -> {
                            // Local playback never depends on a successful remote feed or a featured row.
                            item(key = "resume:" + source.id, contentType = "source_home_resume") {
                                val openHistory: () -> Unit = {
                                    navigator.push(SourceHomeHistoryScreen(homeKey, providerKey))
                                }
                                if (compactHistory) {
                                    HomeHistoryActions(openHistory, openArchive.takeIf { archiveWithHistory })
                                } else {
                                    SectionHeader(stringResource(R.string.home_resume_heading), openHistory)
                                }
                                ContinueWatchingRow(
                                    state.resume.copy(data = state.resume.data?.let(viewing::rankResume)),
                                    onOpen = { navigator.push(AnimeScreen(it)) },
                                    emptyMessage = stringResource(R.string.home_resume_empty),
                                    compactWhenEmpty = editorial,
                                ) { item ->
                                    scope.launch {
                                        context.playDiscoveryEpisode(item.episode, item.forcedStartPositionMs)
                                    }
                                }
                            }
                        }
                    }
                }
                if (state.updates.data?.isNotEmpty() == true) {
                    item(key = updatesSectionKey, contentType = "source_home_updates") {
                        SectionHeader("Le tue novità", openUpdatesScreen)
                        LocalAnimeRow(
                            state.updates,
                            onOpen = { item ->
                                item.updateKey?.let { dismissLibraryUpdate(dismissedUpdates, it) }
                                navigator.push(AnimeScreen(item.anime.id))
                            },
                        ) { item ->
                            item.updateKey?.let { dismissLibraryUpdate(dismissedUpdates, it) }
                            scope.launch { context.playDiscoveryEpisode(item.episode) }
                        }
                    }
                }
                if (showArchive && !archiveWithHistory) {
                    item(key = "archive:" + source.id, contentType = "source_home_archive") {
                        SectionHeader(archive, openArchive.takeIf { categories.isEmpty() })
                        if (categories.isNotEmpty()) {
                            SourceHomeExploreBar(
                                categories,
                                onBrowse = openArchive,
                                onCategory = { category ->
                                    navigator.push(
                                        SourceHomeListScreen(
                                            homeKey,
                                            category.id,
                                            category.title,
                                            providerKey = providerKey,
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }
                if (access.offline) {
                    item(key = "offline", contentType = "source_home_notice") {
                        Text("Solo download · nessuna richiesta alle fonti", Modifier.padding(horizontal = 16.dp))
                    }
                }
                if (!access.offline) {
                    items(
                        browseRows,
                        key = { it.id },
                        contentType = { "source_home_row" },
                    ) { row ->
                        SourceHomeSectionRow(
                            model,
                            homeKey,
                            providerKey,
                            source,
                            sourceIds,
                            row,
                            active,
                            artworkRefreshKey,
                            editorial,
                            openCard,
                            chooseSource,
                            openEpisode,
                        )
                    }
                    if (source.sections.isEmpty()) {
                        item(key = "empty:" + source.id, contentType = "source_home_notice") {
                            Text(
                                "Aggiorna l’estensione per usare le sezioni della Home",
                                Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Each row observes only its own payload; another feed or playback update keeps its cells intact. */
@Composable
private fun SourceHomeSectionRow(
    model: SourceHomeScreenModel,
    homeKey: String,
    providerKey: String?,
    source: SourceHomeGroup,
    sourceIds: Set<Long>,
    row: SourceHomeGroup.Row,
    active: Boolean,
    refreshKey: Int,
    editorial: Boolean,
    onOpen: (Anime, Boolean) -> Unit,
    onChoice: (Anime, Boolean) -> Unit,
    onEpisode: (Anime) -> Unit,
) {
    val navigator = LocalNavigator.currentOrThrow
    var selection by rememberSaveable(homeKey, providerKey, row.id) { mutableStateOf<String?>(null) }
    val variantStates = rememberSaveableStateHolder()
    val section = row.selected(selection)
    val editorialRole = section.editorialRole
        .takeUnless { it == SourceHomeSectionRole.DEFAULT }
        .let { it ?: row.editorialRole }
        .takeIf { editorial }
    val compactEntries = editorialRole == SourceHomeSectionRole.RECENT || editorialRole == SourceHomeSectionRole.RANKING
    val singleRankingFeed = remember(source, section.id, editorialRole) {
        editorialRole == SourceHomeSectionRole.RANKING &&
            source.providers.count { provider -> provider.sections.any { it.id == section.id } } == 1
    }
    var date by rememberSaveable(homeKey, providerKey, section.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(source, section.id, date, active) {
        if (active) model.load(section.id, date = date)
    }
    val value = sourceHomeSectionState(model, section.id, source, providerKey, sourceIds)
    Column {
        SectionHeader(value.data?.title?.takeIf { row.sections.size == 1 } ?: row.title) {
            navigator.push(SourceHomeListScreen(homeKey, section.id, section.title, date, providerKey))
        }
        if (row.sections.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(row.sections, key = { it.id }) { variant ->
                    val period = SourceHomeRankingPeriod.forSection(variant.id)
                        .takeIf { row.id == EDITORIAL_RANKING_PERIODS_ROW }
                    HomeSelectionChip(
                        period?.let { stringResource(it.label) } ?: variant.group?.tab ?: variant.title,
                        variant.id == section.id,
                    ) {
                        selection = variant.id
                    }
                }
            }
        }
        if (section.supportsDate) SourceHomeDateSelector(date) { date = it }
        LoadNotice(value.loading, value.error, value.stale, showLoadingIndicator = false) {
            model.load(section.id, true, date)
        }
        if (value.data?.items?.isEmpty() == true && !value.loading && value.error == null) {
            Text(stringResource(R.string.home_section_empty), Modifier.padding(horizontal = 16.dp))
        }
        // Each variant owns its scroll state; switching never reuses another tab's offset.
        variantStates.SaveableStateProvider(section.id) {
            HomeLoadingTransition(
                loading = value.awaitingContent,
                placeholder = {
                    when {
                        compactEntries -> SourceHomeEditorialPlaceholder(EDITORIAL_LIST_PREVIEW)
                        section.layout == "featured" -> FeaturedCoverSkeleton()
                        else -> HomePosterRowSkeleton()
                    }
                },
            ) {
                if (compactEntries) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        value.data?.items.orEmpty().take(EDITORIAL_LIST_PREVIEW).forEachIndexed { index, anime ->
                            key(anime.homeItemKey) {
                                val presentation = remember(anime.memo) { anime.homePresentation }
                                SourceHomeEditorialEntry(
                                    anime,
                                    source.sourceLabel(anime.source),
                                    onOpen = { onOpen(anime, false) },
                                    modifier = Modifier.fillMaxWidth(),
                                    refreshKey = refreshKey,
                                    rank = if (editorialRole == SourceHomeSectionRole.RANKING) {
                                        presentation?.rank ?: (index + 1).takeIf { singleRankingFeed }
                                    } else {
                                        null
                                    },
                                    onEpisode = if (
                                        editorialRole == SourceHomeSectionRole.RECENT &&
                                        anime.editorialEpisodeTarget() != null
                                    ) {
                                        { onEpisode(anime) }
                                    } else {
                                        null
                                    },
                                    onSources = if (presentation?.choices.orEmpty().size > 1) {
                                        { onChoice(anime, false) }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                } else if (section.layout == "featured") {
                    key(homeKey, providerKey, sourceIds) {
                        SourceFeaturedCarousel(
                            value.data?.items.orEmpty(),
                            refreshKey,
                            title = "",
                            onSources = { onChoice(it, false) },
                        ) { anime ->
                            onOpen(anime, false)
                        }
                    }
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(value.data?.items.orEmpty(), key = { _, anime ->
                            anime.homeItemKey
                        }, contentType = { _, _ -> section.layout }) { index, anime ->
                            val openLinkedEpisode = !editorial
                            if (section.layout == "ranking") {
                                val position = index + 1
                                SourceHomeRankingCard(
                                    anime,
                                    position,
                                    source.sourceLabel(anime.source),
                                    { onOpen(anime, openLinkedEpisode) },
                                    { onChoice(anime, openLinkedEpisode) },
                                )
                            } else {
                                SourceHomePosterCard(
                                    anime,
                                    source.sourceLabel(
                                        anime.source,
                                    ),
                                    {
                                        onOpen(anime, openLinkedEpisode)
                                    },
                                    refreshKey = refreshKey,
                                    onSources = { onChoice(anime, openLinkedEpisode) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val EDITORIAL_LIST_PREVIEW = 4
private const val CLASSIC_FALLBACK_HERO_LIMIT = 8

@Composable
private fun sourceHomeSectionState(
    model: SourceHomeScreenModel,
    id: String,
    source: SourceHomeGroup,
    providerKey: String?,
    sourceIds: Set<Long>,
): SectionState<SourceHomePage> = key(model, id, providerKey, sourceIds) {
    val readSection = remember(id, source, providerKey) {
        val empty = SectionState<SourceHomePage>()
        val read: (SourceHomeScreenModel.State) -> SectionState<SourceHomePage> = { state ->
            state.sections[id]?.takeIf {
                state.access.selectedProviderKey == providerKey && state.access.group == source
            } ?: empty
        }
        read
    }
    val state = remember(model, readSection) {
        model.state.map(readSection).distinctUntilChanged()
    }
    state.collectAsStateWithLifecycle(
        initialValue = readSection(model.state.value),
    ).value
}
