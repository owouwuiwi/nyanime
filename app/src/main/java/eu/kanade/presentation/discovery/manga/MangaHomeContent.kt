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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.Extras
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import eu.kanade.presentation.discovery.EditorialHomeAction
import eu.kanade.presentation.discovery.EditorialHomeHero
import eu.kanade.presentation.discovery.EditorialHomeHeroSkeleton
import eu.kanade.presentation.discovery.EditorialHomeSource
import eu.kanade.presentation.discovery.EditorialHomeSourcePicker
import eu.kanade.presentation.discovery.FadingAsyncImage
import eu.kanade.presentation.discovery.HomeLoadingTransition
import eu.kanade.presentation.discovery.HomePosterRowSkeleton
import eu.kanade.presentation.discovery.HomeResumeCard
import eu.kanade.presentation.discovery.HomeSelectionChip
import eu.kanade.presentation.discovery.HomeUpdateCard
import eu.kanade.presentation.discovery.LoadNotice
import eu.kanade.presentation.discovery.SectionHeader
import eu.kanade.presentation.discovery.SourceHomeExploreBar
import eu.kanade.presentation.discovery.featuredCarouselAutoplay
import eu.kanade.presentation.motion.PosterSource
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.motion.posterSource
import eu.kanade.presentation.motion.posterSourcePlaceholder
import eu.kanade.presentation.privacy.nsfwPrivacy
import eu.kanade.presentation.privacy.privacyRegion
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
import tachiyomi.domain.entries.manga.model.asMangaCover
import tachiyomi.domain.history.manga.model.MangaHistoryWithRelations
import tachiyomi.domain.updates.manga.model.MangaUpdatesWithRelations
import androidx.compose.ui.res.stringResource as androidStringResource

@Composable
internal fun MangaHomeContent(
    state: MangaHomeState,
    onRefresh: () -> Unit,
    onSelectHome: (String) -> Unit,
    onSelectAll: () -> Unit,
    onManga: (Manga) -> Unit,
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
) {
    val home = state.selected
    val providers = remember(state.mixed, state.homes, home) { state.activeProviders }
    val sections = remember(providers) { providers.flatMap { it.sections } }
    val uniqueSections = remember(sections) { sections.distinctBy { it.id } }
    val featuredSections = remember(uniqueSections) {
        uniqueSections.filter { it.editorialRole == SourceHomeSectionRole.FEATURED }
    }
    val featured = remember(featuredSections, state.rows) { MangaHomeFeatured.collect(featuredSections, state.rows) }
    val groups = remember(uniqueSections) {
        mangaEditorialGroups(uniqueSections.filter { it.editorialRole != SourceHomeSectionRole.FEATURED })
    }
    val currentSourceKey = if (state.mixed) null else home?.key
    var selectedSections by rememberSaveable(currentSourceKey) { mutableStateOf(HashMap<String, String>()) }
    val categories = remember(providers, home, state.mixed) {
        val searchable = providers.filter { it.search != null }
        val available = if (state.mixed && searchable.isNotEmpty()) searchable else listOfNotNull(home)
        MangaGenreLabels.distinct(available.flatMap { it.categories }.map { it.title }).map {
            SourceHomeGroup.Section(MangaGenreLabels.key(it), it)
        }
    }
    val sourceLabels = remember(providers) { providers.associate { it.id to it.sourceName } }
    val sourceChoices = remember(state.homes) {
        state.homes.map { source ->
            val label = listOf(source.sourceName, source.language.uppercase()).filter { it.isNotBlank() }
                .joinToString(" · ")
            EditorialHomeSource(source.key, label)
        }
    }
    var sourceSheetOpen by remember { mutableStateOf(false) }
    val refreshing = remember(state.rows) { state.rows.values.any { it.loading } }
    val rotateFeatured = featuredCarouselAutoplay(listState, "hero") && !sourceSheetOpen && !refreshing
    val awaitingFeatured = featured.loading
    val personalUpdates = state.updates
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
                verticalArrangement = Arrangement.spacedBy(16.dp),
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
                        val expandable = remember(featuredSections, providers, state.rows) {
                            featuredSections.filter { section ->
                                providers.any { provider ->
                                    provider.sections.any { it.id == section.id && it.moreSelections != null }
                                } || state.rows[section.id]?.page?.hasNextPage == true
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
                                        (it.presentation?.badges.orEmpty() + it.presentation?.details.orEmpty()).take(3)
                                            .joinToString(" · ")
                                    },
                                    artworkData = { it.manga.copy(favorite = false) },
                                    privacyModifier = { Modifier.nsfwPrivacy(it.manga) },
                                    heading = heading,
                                    autoplay = rotateFeatured,
                                    onOpen = { onManga(it.manga) },
                                    primaryAction = { item ->
                                        item.presentation?.chapters?.firstOrNull()?.let { chapter ->
                                            EditorialHomeAction(
                                                if (state.opening == chapter.url) openingLabel else chapter.label,
                                                { onChapter(item, chapter) },
                                                enabled = state.opening == null,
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
                                expandable.forEach { section ->
                                    TextButton(
                                        onClick = { onMore(section) },
                                        modifier = Modifier.padding(horizontal = 20.dp),
                                        enabled = state.rows[section.id]?.loading != true,
                                    ) {
                                        Text(androidStringResource(R.string.home_show_section, section.title))
                                    }
                                }
                                if (featured.items.isEmpty()) {
                                    featuredSections.forEach { section ->
                                        val error = state.rows[section.id]?.error ?: return@forEach
                                        LoadNotice(false, error, showLoadingIndicator = false) { onRetry(section.id) }
                                    }
                                }
                            }
                        }
                    }
                }
                if (home != null && !state.offline) {
                    item("explore", contentType = "explore") {
                        Column {
                            if (state.hasBrowseSources) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        androidStringResource(R.string.manga_editorial_explore),
                                        Modifier.weight(1f).semantics { heading() },
                                        style = MaterialTheme.typography.titleMedium,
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
                        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                if (state.history.isNotEmpty()) {
                    item("continue", contentType = "resume") {
                        Column(Modifier.privacyRegion(PrivacyArea.RESUME)) {
                            SectionHeader(androidStringResource(R.string.home_continue_reading))
                            val pageWidth = (viewportWidth - 40.dp).coerceAtLeast(0.dp)
                            val pages = remember(state.history) { state.history.chunked(3) }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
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
                                                    Artwork(history.coverData, history.title, imageModifier)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (personalUpdates.isNotEmpty()) {
                    item("personal-updates", contentType = "personal_updates") {
                        Column {
                            SectionHeader(androidStringResource(R.string.home_your_updates), onUpdates)
                            val cardWidth = ((viewportWidth - 52.dp) / 2).coerceAtLeast(
                                150.dp * LocalDensity.current.fontScale.coerceAtMost(1.4f),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(personalUpdates, key = {
                                    it.chapterId
                                }, contentType = { "personal_update" }) { update ->
                                    HomeUpdateCard(
                                        title = update.mangaTitle,
                                        subtitle = update.chapterName,
                                        onOpen = { onUpdate(update) },
                                        modifier = Modifier.width(cardWidth).nsfwPrivacy(update.coverData),
                                        manga = true,
                                    ) { imageModifier -> Artwork(update.coverData, update.mangaTitle, imageModifier) }
                                }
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
                        val hasArchive = providers.any { provider ->
                            provider.sections.any { it.id == section.id && it.moreSelections != null }
                        }
                        val awaitingContent = row?.page == null && row?.error == null && row?.loading != false
                        item("heading:" + group.key, contentType = "heading") {
                            LaunchedEffect(section.id) { onEnsureSection(section.id) }
                            Column {
                                SectionHeader(group.title, more = if ((hasArchive || hasMore) && row?.loading != true) {
                                    { onMore(section) }
                                } else {
                                    null
                                })
                                if (group.variants.size > 1) {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(group.variants, key = { it.id }) { variant ->
                                            HomeSelectionChip(variant.group?.tab ?: variant.title, variant.id == section.id) {
                                                selectedSections = HashMap(selectedSections).apply { put(group.key, variant.id) }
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
                                    Modifier.padding(horizontal = 20.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        val showChapters = section.editorialRole == SourceHomeSectionRole.RECENT
                        if (showChapters) {
                            items(
                                entries.chunked(columns),
                                key = { section.id + ":" + it.first().key },
                                contentType = { "manga_editorial_updates" },
                            ) { batch ->
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    batch.forEach { entry ->
                                        key(entry.key) {
                                            MangaEditorialUpdateCard(
                                                entry,
                                                sourceLabels[entry.manga.source].orEmpty(),
                                                state.opening,
                                                onManga,
                                                onChapter = { onChapter(entry, it) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                    repeat(columns - batch.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        } else if (entries.isNotEmpty()) {
                            item("shelf:" + section.id, contentType = "manga_editorial_shelf") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(entries, key = { it.key }, contentType = { "manga_poster" }) { entry ->
                                        MangaEditorialShelfCard(
                                            entry,
                                            onManga,
                                            modifier = Modifier.width(144.dp),
                                            ranking = section.editorialRole == SourceHomeSectionRole.RANKING,
                                            sourceLabel = sourceLabels[entry.manga.source].orEmpty(),
                                        )
                                    }
                                }
                            }
                        }
                        if (hasMore && entries.isNotEmpty()) {
                            item("next:" + section.id, contentType = "pagination") {
                                TextButton(
                                    onClick = { onMore(section) },
                                    enabled = row?.loading != true,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        if (row?.loading == true) {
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

@Composable
internal fun Artwork(
    data: Any,
    title: String?,
    modifier: Modifier = Modifier,
    poster: PosterSource? = null,
    fillFrame: Boolean = false,
) {
    val context = LocalContext.current
    val artwork = if (data is Manga) data.asMangaCover() else data
    var previous by remember { mutableStateOf<Painter?>(null) }
    var failed by remember(artwork) { mutableStateOf(false) }
    var retry by remember(artwork) { mutableIntStateOf(0) }
    val request = remember(artwork, retry, context) {
        ImageRequest.Builder(context).data(artwork)
            .apply {
                extras[MangaCoverFetcher.USE_CUSTOM_COVER_KEY] =
                    data is tachiyomi.domain.entries.manga.model.MangaCover
                extras[ArtworkRetryKey] = retry
            }
            .build()
    }
    Box(
        modifier.then(if (fillFrame) Modifier else Modifier.aspectRatio(2f / 3f))
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Icon(
            Icons.AutoMirrored.Outlined.MenuBook,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .25f),
            modifier = Modifier.align(Alignment.Center).size(32.dp),
        )
        FadingAsyncImage(
            model = request,
            imageLoader = SingletonImageLoader.get(context),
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
