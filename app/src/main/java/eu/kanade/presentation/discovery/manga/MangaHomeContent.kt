package eu.kanade.presentation.discovery.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.Extras
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import eu.kanade.presentation.discovery.EditorialHomeAction
import eu.kanade.presentation.discovery.EditorialHomeHero
import eu.kanade.presentation.discovery.EditorialHomeHeroSkeleton
import eu.kanade.presentation.discovery.EditorialHomeSource
import eu.kanade.presentation.discovery.EditorialHomeSourcePicker
import eu.kanade.presentation.discovery.FadingAsyncImage
import eu.kanade.presentation.discovery.HomeLayout
import eu.kanade.presentation.discovery.HomeLoadingTransition
import eu.kanade.presentation.discovery.HomePosterRowSkeleton
import eu.kanade.presentation.discovery.HomeResumeCard
import eu.kanade.presentation.discovery.HomeSelectionChip
import eu.kanade.presentation.discovery.HomeUpdateCard
import eu.kanade.presentation.discovery.LoadNotice
import eu.kanade.presentation.discovery.LocalHomeWeek
import eu.kanade.presentation.discovery.SectionHeader
import eu.kanade.presentation.discovery.SourceHomeExploreBar
import eu.kanade.presentation.discovery.featuredCaption
import eu.kanade.presentation.discovery.featuredCarouselAutoplay
import eu.kanade.presentation.discovery.homeWeekItem
import eu.kanade.presentation.motion.PosterSource
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.motion.posterSource
import eu.kanade.presentation.motion.posterSourcePlaceholder
import eu.kanade.presentation.privacy.nsfwPrivacy
import eu.kanade.presentation.privacy.privacyRegion
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.coil.MangaCoverFetcher
import eu.kanade.tachiyomi.data.discovery.MangaGenreLabels
import eu.kanade.tachiyomi.data.discovery.MangaHomeChapter
import eu.kanade.tachiyomi.data.discovery.MangaHomeFeatured
import eu.kanade.tachiyomi.data.discovery.MangaHomeItem
import eu.kanade.tachiyomi.ui.discovery.manga.MangaHomeState
import eu.kanade.tachiyomi.ui.privacy.PrivacyArea
import tachiyomi.domain.discovery.SourceHomeGroup
import tachiyomi.domain.discovery.SourceHomeSection
import tachiyomi.domain.discovery.SourceHomeSectionRole
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.MangaCover
import tachiyomi.domain.entries.manga.model.asMangaCover
import tachiyomi.domain.history.manga.model.MangaHistoryWithRelations
import tachiyomi.domain.updates.manga.model.MangaUpdatesWithRelations
import androidx.compose.ui.res.stringResource as androidStringResource

@Composable
internal fun MangaHomeContent(
    state: MangaHomeState,
    rememberWeekPosition: () -> Unit,
    onRefresh: () -> Unit,
    onSelectHome: (String) -> Unit,
    onSelectAll: () -> Unit,
    onManga: (Manga) -> Unit,
    libraryAction: @Composable (Manga) -> EditorialHomeAction,
    suggestions: @Composable () -> Unit,
    onChapter: (MangaHomeItem, MangaHomeChapter) -> Unit,
    onResume: (MangaHistoryWithRelations) -> Unit,
    onExplore: () -> Unit,
    onFilters: (() -> Unit)?,
    onGenre: (String) -> Unit,
    onMore: (SourceHomeSection) -> Unit,
    onRetry: (String) -> Unit,
    onEnsureSection: (String) -> Unit,
    onStore: () -> Unit,
    onBrowseSources: () -> Unit,
    onUpdates: () -> Unit,
    onUpdate: (MangaUpdatesWithRelations) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    classic: Boolean = false,
) {
    if (classic) {
        ClassicMangaHomeContent(
            state = state,
            rememberWeekPosition = rememberWeekPosition,
            onRefresh = onRefresh,
            onSelectHome = onSelectHome,
            onSelectAll = onSelectAll,
            onManga = onManga,
            onChapter = onChapter,
            onResume = onResume,
            onExplore = onExplore,
            onFilters = onFilters,
            onMore = onMore,
            onRetry = onRetry,
            onEnsureSection = onEnsureSection,
            onStore = onStore,
            onBrowseSources = onBrowseSources,
            onUpdates = onUpdates,
            onUpdate = onUpdate,
            modifier = modifier,
            listState = listState,
        )
        return
    }
    val home = state.selected
    val week = LocalHomeWeek.current
    val providers = remember(state.mixed, state.homes, home) { state.activeProviders }
    val sections = remember(providers) { providers.flatMap { it.sections } }
    val uniqueSections = remember(sections) { sections.distinctBy { it.id } }
    val featuredSections = remember(uniqueSections) {
        uniqueSections.filter { it.editorialRole == SourceHomeSectionRole.FEATURED }
    }
    val featuredRows = remember(featuredSections, state.rows) {
        buildMap {
            featuredSections.forEach { section ->
                state.rows[section.id]?.let { put(section.id, it) }
            }
        }
    }
    val featured =
        remember(featuredSections, featuredRows) { MangaHomeFeatured.collect(featuredSections, featuredRows) }
    val groups = remember(uniqueSections) {
        mangaEditorialGroups(uniqueSections.filter { it.editorialRole != SourceHomeSectionRole.FEATURED })
    }
    val currentSourceKey = if (state.mixed) null else home?.key
    var selectedSections by rememberSaveable(currentSourceKey) { mutableStateOf(HashMap<String, String>()) }
    var expandedSections by rememberSaveable(currentSourceKey) { mutableStateOf(ArrayList<String>()) }
    val categories = remember(providers, home, state.mixed) {
        val searchable = providers.filter { it.search != null }
        val available = if (state.mixed && searchable.isNotEmpty()) searchable else listOfNotNull(home)
        MangaGenreLabels.distinct(available.flatMap { it.categories }.map { it.title }).map {
            SourceHomeGroup.Section(MangaGenreLabels.key(it), it)
        }
    }
    val sourceLabels = remember(providers) { providers.associate { it.id to it.sourceName } }
    val availableSourceIds = remember(state.homes) { state.homes.mapTo(hashSetOf()) { it.id } }
    val archiveSections = remember(sections) {
        sections.asSequence().filter { it.moreSelections != null }.map { it.id }.toSet()
    }
    val sourceChoices = remember(state.homes) {
        state.homes.map { source ->
            val label = listOf(source.sourceName, source.language.uppercase()).filter { it.isNotBlank() }
                .joinToString(" · ")
            EditorialHomeSource(source.key, label, source.branding)
        }
    }
    var sourceSheetOpen by remember { mutableStateOf(false) }
    val refreshing = remember(state.rows) { state.rows.values.any { it.loading } }
    val rotateFeatured = featuredCarouselAutoplay(listState, "hero") && !sourceSheetOpen && !refreshing
    val awaitingFeatured = featured.loading
    val opening = state.opening
    var displayedSourceKey by rememberSaveable { mutableStateOf(currentSourceKey) }
    LaunchedEffect(currentSourceKey) {
        if (displayedSourceKey != currentSourceKey) {
            listState.scrollToItem(0)
            displayedSourceKey = currentSourceKey
        }
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val viewportWidth = maxWidth
        val columns = when {
            maxWidth >= 960.dp -> 3
            maxWidth >= 660.dp -> 2
            else -> 1
        }
        tachiyomi.presentation.core.components.material.PullRefresh(
            refreshing = refreshing,
            enabled = !state.offline,
            onRefresh = onRefresh,
            indicatorOnGestureOnly = true,
            indicatorPadding = PaddingValues(top = eu.kanade.presentation.discovery.LocalHomeContentInset.current),
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = eu.kanade.presentation.discovery.LocalHomeContentInset.current,
                    bottom =
                    24.dp + eu.kanade.tachiyomi.ui.home.LocalFloatingNavigationInset.current,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (sourceChoices.size > 1 && !state.offline) {
                    item("sources", contentType = "sources") {
                        EditorialHomeSourcePicker(
                            choices = sourceChoices,
                            selectedId = if (state.mixed) null else home?.key,
                            onSelect = { key ->
                                if (key == null) onSelectAll() else onSelectHome(key)
                            },
                        )
                    }
                }
                if (state.hasFeaturedFeed) {
                    item("hero", contentType = "featured") {
                        val heading = featuredSections.singleOrNull()?.title
                            ?: androidStringResource(R.string.home_content_featured)
                        val expandable = remember(featuredSections, archiveSections, featuredRows) {
                            featuredSections.filter { section ->
                                section.id in archiveSections || featuredRows[section.id]?.page?.hasNextPage == true
                            }
                        }
                        val openingLabel = androidStringResource(R.string.reading_home_opening)
                        Column(Modifier.fillMaxWidth()) {
                            HomeLoadingTransition(
                                loading = awaitingFeatured,
                                modifier = Modifier.clipToBounds(),
                                placeholder = { EditorialHomeHeroSkeleton() },
                            ) {
                                EditorialHomeHero(
                                    items = featured.items,
                                    itemKey = { it.key },
                                    title = { it.manga.title },
                                    metadata = {
                                        featuredCaption(
                                            badges = it.presentation?.badges.orEmpty(),
                                            genres = it.manga.genre.orEmpty(),
                                            details = it.presentation?.details.orEmpty(),
                                        )
                                    },
                                    artworkData = { it.manga.copy(favorite = false) },
                                    privacyModifier = { Modifier.nsfwPrivacy(it.manga) },
                                    heading = heading,
                                    autoplay = rotateFeatured,
                                    onOpen = { onManga(it.manga) },
                                    secondaryAction = { libraryAction(it.manga) },
                                    synopsis = { it.manga.description },
                                    primaryAction = { item ->
                                        item.presentation?.chapters?.firstOrNull()?.let { chapter ->
                                            EditorialHomeAction(
                                                if (state.opening == chapter.url) openingLabel else chapter.label,
                                                { onChapter(item, chapter) },
                                                enabled = state.opening == null,
                                                icon = Icons.AutoMirrored.Filled.MenuBook,
                                            )
                                        }
                                    },
                                    selectorDetail = { item ->
                                        item.presentation?.let { presentation ->
                                            presentation.chapters.firstOrNull()?.label
                                                ?: presentation.details.lastOrNull()
                                                ?: presentation.badges.lastOrNull()
                                        }
                                    },
                                    actions = { item ->
                                        expandable.singleOrNull()?.let { section ->
                                            IconButton(
                                                onClick = { onMore(section) },
                                                enabled = featuredRows[section.id]?.loading != true,
                                                colors = IconButtonDefaults.iconButtonColors(
                                                    containerColor = Color.Black.copy(alpha = .56f),
                                                    contentColor = Color.White,
                                                ),
                                            ) {
                                                Icon(
                                                    Icons.Outlined.GridView,
                                                    androidStringResource(R.string.home_show_section, section.title),
                                                    Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                        MangaSourceAction(
                                            item,
                                            onOpen = onManga,
                                            onExpandedChange = { sourceSheetOpen = it },
                                        )
                                    },
                                ) { item, modifier, poster ->
                                    Artwork(item.manga.copy(favorite = false), null, modifier, poster, true)
                                }
                            }
                            if (!awaitingFeatured) {
                                if (expandable.size > 1 || featured.items.isEmpty()) {
                                    expandable.forEach { section ->
                                        TextButton(
                                            onClick = { onMore(section) },
                                            modifier = Modifier.padding(horizontal = 20.dp),
                                            enabled = featuredRows[section.id]?.loading != true,
                                        ) {
                                            Text(androidStringResource(R.string.home_show_section, section.title))
                                        }
                                    }
                                }
                                if (featured.items.isEmpty()) {
                                    featuredSections.forEach { section ->
                                        val error = featuredRows[section.id]?.error ?: return@forEach
                                        LoadNotice(false, error, showLoadingIndicator = false) { onRetry(section.id) }
                                    }
                                }
                            }
                        }
                    }
                }
                mangaLocalHomeRows(state.history, state.updates, viewportWidth, onResume, onUpdates, onUpdate)
                homeWeekItem(week, rememberWeekPosition)
                if (!state.offline) {
                    item("suggestions", contentType = "home_suggestions") { suggestions() }
                }
                if (home != null && !state.offline) {
                    item("explore", contentType = "explore") {
                        Column {
                            if (state.hasBrowseSources) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        androidStringResource(R.string.manga_editorial_explore),
                                        Modifier.weight(1f).semantics { heading() },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    TextButton(onClick = onBrowseSources) {
                                        Text(androidStringResource(R.string.manga_editorial_browse_sources))
                                    }
                                }
                            } else {
                                SectionHeader(androidStringResource(R.string.manga_editorial_explore))
                            }
                            SourceHomeExploreBar(
                                categories,
                                onBrowse = onExplore,
                                browseLabel = androidStringResource(R.string.manga_editorial_archive),
                                onFilters = onFilters,
                                onCategory = { onGenre(it.title) },
                            )
                        }
                    }
                }
                if (!state.initializing && state.homes.isEmpty() && !state.offline) {
                    item("missing-source", contentType = "notice") {
                        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val browseAvailable = state.hasBrowseSources
                            Text(
                                androidStringResource(
                                    if (browseAvailable) {
                                        R.string.manga_editorial_sources_ready
                                    } else {
                                        R.string.home_no_extensions_title
                                    },
                                ),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                androidStringResource(
                                    if (browseAvailable) {
                                        R.string.manga_editorial_sources_hint
                                    } else {
                                        R.string.home_no_extensions_summary
                                    },
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = if (browseAvailable) onBrowseSources else onStore) {
                                Text(
                                    androidStringResource(
                                        if (browseAvailable) {
                                            R.string.manga_editorial_browse_sources
                                        } else {
                                            R.string.home_no_extensions_store
                                        },
                                    ),
                                )
                            }
                        }
                    }
                }
                if (state.offline) {
                    item("offline", contentType = "notice") {
                        Text(
                            androidStringResource(R.string.home_downloaded_manga_hint),
                            Modifier.padding(20.dp),
                        )
                    }
                } else if (home != null) {
                    groups.forEach { group ->
                        val section = group.variants.firstOrNull { it.id == selectedSections[group.key] }
                            ?: group.variants.first()
                        val row = state.rows[section.id]
                        val entries = row?.page?.items.orEmpty()
                        val hasMore = row?.page?.hasNextPage == true
                        val hasArchive = section.id in archiveSections
                        val awaitingContent = row?.page == null && row?.error == null && row?.loading != false
                        item("heading:" + group.key, contentType = "heading") {
                            LaunchedEffect(section.id) { onEnsureSection(section.id) }
                            Column {
                                SectionHeader(
                                    group.title,
                                    more = if ((hasArchive || hasMore) && row?.loading != true) {
                                        { onMore(section) }
                                    } else {
                                        null
                                    },
                                )
                                if (group.variants.size > 1) {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(group.variants, key = { it.id }) { variant ->
                                            HomeSelectionChip(
                                                variant.group?.tab ?: variant.title,
                                                variant.id == section.id,
                                            ) {
                                                selectedSections =
                                                    HashMap(selectedSections).apply { put(group.key, variant.id) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (awaitingContent) {
                            item("loading:" + section.id, contentType = "loading") {
                                HomePosterRowSkeleton()
                            }
                        }
                        if (row?.error != null && entries.isEmpty()) {
                            item("error:" + section.id, contentType = "error") {
                                LoadNotice(false, row.error, showLoadingIndicator = false) { onRetry(section.id) }
                            }
                        }
                        if (entries.isEmpty() && row?.page != null && row.error == null && !row.loading) {
                            item("empty:" + section.id, contentType = "notice") {
                                Text(
                                    androidStringResource(R.string.home_section_empty),
                                    Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        val showChapters = section.editorialRole == SourceHomeSectionRole.RECENT
                        val expanded = section.id in expandedSections
                        val visibleCount = recentTitleCount(entries.size, columns, expanded)
                        if (showChapters) {
                            items(
                                count = (visibleCount + columns - 1) / columns,
                                key = { section.id + ":" + entries[it * columns].key },
                                contentType = { "manga_editorial_updates" },
                            ) { rowIndex ->
                                val first = rowIndex * columns
                                val end = minOf(first + columns, visibleCount)
                                if (columns == 1) {
                                    val entry = entries[first]
                                    MangaEditorialUpdateCard(
                                        entry,
                                        sourceLabels[entry.manga.source].orEmpty(),
                                        availableSourceIds,
                                        opening,
                                        onManga,
                                        onChapter = { onChapter(entry, it) },
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                } else {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        for (index in first until end) {
                                            val entry = entries[index]
                                            key(entry.key) {
                                                MangaEditorialUpdateCard(
                                                    entry,
                                                    sourceLabels[entry.manga.source].orEmpty(),
                                                    availableSourceIds,
                                                    opening,
                                                    onManga,
                                                    onChapter = { onChapter(entry, it) },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }
                                        repeat(first + columns - end) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                            val hiddenCount = entries.size - recentTitleCount(entries.size, columns, false)
                            if (hiddenCount > 0) {
                                item("expand:" + section.id, contentType = "recent_toggle") {
                                    TextButton(
                                        onClick = {
                                            expandedSections = ArrayList(expandedSections).apply {
                                                if (expanded) remove(section.id) else add(section.id)
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                        colors = ButtonDefaults.textButtonColors(
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                        ),
                                    ) {
                                        Text(
                                            if (expanded) {
                                                androidStringResource(R.string.home_recent_less)
                                            } else {
                                                pluralStringResource(
                                                    R.plurals.home_recent_more,
                                                    hiddenCount,
                                                    hiddenCount,
                                                )
                                            },
                                        )
                                        Icon(
                                            if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                            null,
                                            Modifier.padding(start = 4.dp).size(18.dp),
                                        )
                                    }
                                }
                            }
                        } else if (entries.isNotEmpty()) {
                            item("shelf:" + section.id, contentType = "manga_editorial_shelf") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(entries, key = { it.key }, contentType = { "manga_poster" }) { entry ->
                                        MangaEditorialShelfCard(
                                            entry,
                                            onManga,
                                            ranking = section.editorialRole == SourceHomeSectionRole.RANKING,
                                            sourceLabel = sourceLabels[entry.manga.source].orEmpty(),
                                        )
                                    }
                                }
                            }
                        }
                        if (hasMore && entries.isNotEmpty() && (!showChapters || visibleCount == entries.size)) {
                            item("next:" + section.id, contentType = "pagination") {
                                TextButton(
                                    onClick = { onMore(section) },
                                    enabled = !row.loading,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        if (row.loading) {
                                            androidStringResource(
                                                R.string.home_loading,
                                            )
                                        } else {
                                            androidStringResource(R.string.home_more)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.mangaLocalHomeRows(
    history: List<MangaHistoryWithRelations>,
    updates: List<MangaUpdatesWithRelations>,
    viewportWidth: Dp,
    onResume: (MangaHistoryWithRelations) -> Unit,
    onUpdates: () -> Unit,
    onUpdate: (MangaUpdatesWithRelations) -> Unit,
) {
    if (history.isNotEmpty()) {
        item("continue", contentType = "resume") {
            Column(Modifier.privacyRegion(PrivacyArea.RESUME)) {
                SectionHeader(androidStringResource(R.string.home_continue_reading))
                val inset = if (LocalCinemaGlass.current) 16.dp else 20.dp
                val pageWidth = (viewportWidth - inset * 2).coerceAtLeast(0.dp)
                val pages = remember(history) { history.chunked(3) }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = inset),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(pages, key = { it.first().mangaId }, contentType = { "resume_page" }) { group ->
                        Column(
                            Modifier.width(pageWidth),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            group.forEach { history ->
                                key(history.mangaId) {
                                    HomeResumeCard(
                                        title = history.title,
                                        subtitle = if (history.chapterNumber >= 0) {
                                            androidStringResource(
                                                R.string.home_content_read_chapter,
                                                formatChapterNumber(history.chapterNumber),
                                            )
                                        } else {
                                            androidStringResource(R.string.home_resume_action)
                                        },
                                        onResume = { onResume(history) },
                                        modifier = Modifier.nsfwPrivacy(history.coverData),
                                        manga = true,
                                    ) { imageModifier ->
                                        Artwork(history.coverData, null, imageModifier, animated = false)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (updates.isNotEmpty()) {
        item("personal-updates", contentType = "personal_updates") {
            Column {
                SectionHeader(androidStringResource(R.string.home_your_updates), onUpdates)
                val cinema = LocalCinemaGlass.current
                val scale = LocalDensity.current.fontScale
                val cardWidth = if (cinema) {
                    HomeLayout.updateWidth(viewportWidth, updates.size, scale)
                } else {
                    ((viewportWidth - 52.dp) / 2).coerceAtLeast(150.dp * scale.coerceAtMost(1.4f))
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = if (cinema) 16.dp else 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(updates, key = {
                        it.chapterId
                    }, contentType = { "personal_update" }) { update ->
                        HomeUpdateCard(
                            title = update.mangaTitle,
                            subtitle = update.chapterName,
                            onOpen = { onUpdate(update) },
                            modifier = Modifier.width(cardWidth).nsfwPrivacy(update.coverData),
                            manga = true,
                        ) { imageModifier ->
                            Artwork(update.coverData, null, imageModifier, animated = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Artwork(
    data: Any,
    title: String?,
    modifier: Modifier = Modifier,
    poster: PosterSource? = null,
    fillFrame: Boolean = false,
    animated: Boolean = true,
) {
    val context = LocalContext.current
    val artwork = remember(data) { if (data is Manga) data.asMangaCover() else data }
    var failed by remember(artwork) { mutableStateOf(false) }
    var retry by remember(artwork) { mutableIntStateOf(0) }
    val useCustomCover = data is MangaCover
    val request = remember(artwork, useCustomCover, retry, context) {
        ImageRequest.Builder(context).data(artwork)
            .crossfade(false)
            .apply {
                extras[MangaCoverFetcher.USE_CUSTOM_COVER_KEY] = useCustomCover
                extras[ArtworkRetryKey] = retry
            }
            .build()
    }
    Box(
        modifier.then(if (fillFrame) Modifier else Modifier.aspectRatio(2f / 3f))
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        if (fillFrame || !failed) {
            Icon(
                Icons.AutoMirrored.Outlined.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .25f),
                modifier = Modifier.align(Alignment.Center).size(32.dp),
            )
        }
        val imageLoader = SingletonImageLoader.get(context)
        if (animated) {
            var previous by remember { mutableStateOf<Painter?>(null) }
            FadingAsyncImage(
                model = request,
                imageLoader = imageLoader,
                contentDescription = title,
                previousPainter = previous ?: posterSourcePlaceholder(poster),
                reduceMotion = !appMotionEnabled(),
                onSuccess = {
                    previous = it.painter
                    poster?.painter = it.painter
                    failed = false
                },
                onError = { failed = true },
                modifier = Modifier.fillMaxSize().posterSource(poster),
            )
        } else {
            AsyncImage(
                model = request,
                contentDescription = title,
                imageLoader = imageLoader,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onSuccess = { failed = false },
                onError = { failed = true },
            )
        }
        if (failed) {
            IconButton(onClick = {
                failed = false
                retry++
            }, modifier = Modifier.align(Alignment.Center)) {
                Icon(Icons.Outlined.Refresh, contentDescription = androidStringResource(R.string.home_reload_cover))
            }
        }
    }
}

private val ArtworkRetryKey = Extras.Key(0)
