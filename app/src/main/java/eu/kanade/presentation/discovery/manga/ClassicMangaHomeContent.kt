package eu.kanade.presentation.discovery.manga

import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.discovery.FeaturedCoverCarousel
import eu.kanade.presentation.discovery.FeaturedCoverSkeleton
import eu.kanade.presentation.discovery.HomeLoadingTransition
import eu.kanade.presentation.discovery.HomeMotion
import eu.kanade.presentation.discovery.HomePosterRowSkeleton
import eu.kanade.presentation.discovery.HomeSelectionChip
import eu.kanade.presentation.discovery.LocalHomeWeek
import eu.kanade.presentation.discovery.featuredCarouselAutoplay
import eu.kanade.presentation.discovery.homeWeekItem
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.privacy.nsfwPrivacy
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.discovery.MangaHomeChapter
import eu.kanade.tachiyomi.data.discovery.MangaHomeItem
import eu.kanade.tachiyomi.data.discovery.MangaHomeMerge
import eu.kanade.tachiyomi.ui.discovery.manga.MangaHomeState
import it.lorelore.nyanime.presentation.design.components.ActivityIndicator
import tachiyomi.domain.discovery.SourceHomeSection
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.history.manga.model.MangaHistoryWithRelations
import tachiyomi.domain.updates.manga.model.MangaUpdatesWithRelations
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import androidx.compose.ui.res.stringResource as androidStringResource

@Composable
internal fun ClassicMangaHomeContent(
    state: MangaHomeState,
    rememberWeekPosition: () -> Unit,
    onRefresh: () -> Unit,
    onSelectHome: (String) -> Unit,
    onSelectAll: () -> Unit,
    onManga: (Manga) -> Unit,
    onChapter: (MangaHomeItem, MangaHomeChapter) -> Unit,
    onResume: (MangaHistoryWithRelations) -> Unit,
    onExplore: () -> Unit,
    onFilters: (() -> Unit)?,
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
    val motionDuration = if (appMotionEnabled()) HomeMotion.CONTENT_MILLIS else 0
    val home = state.selected
    val week = LocalHomeWeek.current
    val declarations = remember(state.mixed, state.homes, home) { state.activeProviders.flatMap { it.sections } }
    val sections = remember(declarations) { declarations.distinctBy { it.id } }
    val archiveSections = remember(declarations) {
        declarations.asSequence().filter { it.moreSelections != null }.map { it.id }.toSet()
    }
    val sources = remember(state.homes) { state.homes.associate { it.id to it.sourceName } }
    val heroSections = remember(sections) {
        sections.filter { it.layout == "featured" }.ifEmpty { sections.take(1) }
    }
    val heroRows = remember(heroSections, state.rows) {
        buildMap { heroSections.forEach { section -> state.rows[section.id]?.let { put(section.id, it) } } }
    }
    val featuredItems = remember(heroSections, heroRows) {
        val items = MangaHomeMerge.merge(heroSections.mapNotNull { heroRows[it.id]?.page }).items
        if (heroSections.firstOrNull()?.layout == "featured") items else items.take(8)
    }
    var sourceSheetOpen by remember { mutableStateOf(false) }
    val refreshing = remember(state.rows) { state.rows.values.any { it.loading } }
    val rotateFeatured = featuredCarouselAutoplay(listState, "hero") && !sourceSheetOpen && !refreshing
    val awaitingFeatured = featuredItems.isEmpty() &&
        heroSections.any { section ->
            val row = heroRows[section.id]
            row?.page == null && row?.error == null && row?.loading != false
        }
    var displayedSourceKey by rememberSaveable { mutableStateOf(home?.key) }
    LaunchedEffect(home?.key) {
        if (displayedSourceKey != home?.key) {
            listState.scrollToItem(0)
            displayedSourceKey = home?.key
        }
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val viewportWidth = maxWidth
        val columns = when {
            maxWidth >= 900.dp -> 3
            maxWidth >= 600.dp -> 2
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
                if (home != null && !state.offline) {
                    item("hero", contentType = "featured") {
                        LaunchedEffect(heroSections) { heroSections.forEach { onEnsureSection(it.id) } }
                        HomeLoadingTransition(
                            loading = awaitingFeatured,
                            placeholder = { FeaturedCoverSkeleton() },
                        ) {
                            FeaturedCoverCarousel(
                                items = featuredItems,
                                itemKey = { it.key },
                                title = { it.manga.title },
                                metadata = {
                                    (it.presentation?.badges.orEmpty() + it.presentation?.details.orEmpty())
                                        .joinToString(" · ")
                                },
                                artworkData = { it.manga.copy(favorite = false) },
                                privacyModifier = { Modifier.nsfwPrivacy(it.manga) },
                                autoplay = rotateFeatured,
                                onOpen = { onManga(it.manga) },
                                actions = { item ->
                                    MangaSourceAction(
                                        item,
                                        compact = true,
                                        onOpen = onManga,
                                        onExpandedChange = { sourceSheetOpen = it },
                                    )
                                },
                            ) { item, modifier, poster ->
                                Artwork(item.manga.copy(favorite = false), item.manga.title, modifier, poster, true)
                            }
                        }
                    }
                }
                if (!state.initializing && state.homes.isEmpty() && !state.offline) {
                    item("missing-source", contentType = "notice") {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            val browseAvailable = state.hasBrowseSources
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
                            TextButton(onClick = if (browseAvailable) onBrowseSources else onStore) {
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
                if (state.homes.size > 1 && !state.offline) {
                    item("sources", contentType = "sources") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item(key = "all", contentType = "source_chip") {
                                HomeSelectionChip("Per te", state.mixed, onSelectAll)
                            }
                            items(state.homes, key = { it.key }, contentType = { "source_chip" }) {
                                HomeSelectionChip(it.sourceName, !state.mixed && it.key == home?.key) {
                                    onSelectHome(it.key)
                                }
                            }
                        }
                    }
                }
                mangaLocalHomeRows(state.history, state.updates, viewportWidth, onResume, onUpdates, onUpdate)
                homeWeekItem(week, rememberWeekPosition)
                if (home != null && !state.offline) {
                    item("classic-archive", contentType = "archive") {
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp)) {
                            item("browse-archive") {
                                TextButton(onClick = onExplore) {
                                    Text(androidStringResource(R.string.manga_editorial_archive))
                                }
                            }
                            if (onFilters != null) {
                                item("archive-filters") {
                                    TextButton(onClick = onFilters) {
                                        Text(stringResource(MR.strings.action_filter))
                                    }
                                }
                            }
                            if (state.hasBrowseSources) {
                                item("browse-sources") {
                                    TextButton(onClick = onBrowseSources) {
                                        Text(androidStringResource(R.string.manga_editorial_browse_sources))
                                    }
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
                    sections.forEach { section ->
                        val row = state.rows[section.id]
                        val rail =
                            section.layout == "chapters" || section.layout == "featured" || section.layout == "posters"
                        val awaitingContent = row?.page == null && row?.error == null && row?.loading != false
                        item("heading:" + section.id, contentType = "heading") {
                            LaunchedEffect(section.id) { onEnsureSection(section.id) }
                            Row(
                                Modifier.fillMaxWidth().padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SectionTitle(section.title, Modifier.weight(1f))
                                if (section.id in archiveSections || row?.page?.hasNextPage == true) {
                                    IconButton(onClick = { onMore(section) }, enabled = row?.loading != true) {
                                        Icon(
                                            Icons.AutoMirrored.Outlined.ArrowForward,
                                            contentDescription = "Mostra altri: " + section.title,
                                        )
                                    }
                                }
                            }
                        }
                        if (!rail && awaitingContent) {
                            item("loading:" + section.id, contentType = "loading") {
                                HomePosterRowSkeleton(
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(motionDuration),
                                        fadeOutSpec = tween(motionDuration),
                                        placementSpec = tween(motionDuration),
                                    ),
                                )
                            }
                        }
                        if (row?.error != null) {
                            item("error:" + section.id, contentType = "error") {
                                Column(Modifier.padding(horizontal = 20.dp)) {
                                    Text(row.error, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    OutlinedButton(onClick = {
                                        onRetry(section.id)
                                    }) { Text(androidStringResource(R.string.room_retry)) }
                                }
                            }
                        }
                        val entries = row?.page?.items.orEmpty()
                        if (entries.isEmpty() && row?.page != null && row.error == null) {
                            item("empty:" + section.id, contentType = "notice") {
                                Text(
                                    androidStringResource(R.string.home_section_empty),
                                    Modifier.padding(horizontal = 20.dp),
                                )
                            }
                        }
                        if (rail) {
                            item("rail:" + section.id, contentType = "rail") {
                                HomeLoadingTransition(
                                    loading = awaitingContent,
                                    placeholder = { HomePosterRowSkeleton() },
                                ) {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        items(entries, key = { it.key }, contentType = { "manga_card" }) { entry ->
                                            Column(
                                                Modifier.width(152.dp).nsfwPrivacy(entry.manga),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Artwork(
                                                    entry.manga.copy(favorite = false),
                                                    entry.manga.title,
                                                    Modifier.fillMaxWidth().clickable { onManga(entry.manga) },
                                                    animated = false,
                                                )
                                                Text(
                                                    entry.manga.title,
                                                    Modifier.clickable { onManga(entry.manga) },
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                MangaKnownSourceAction(
                                                    entry,
                                                    sources[entry.manga.source].orEmpty(),
                                                    sources.keys,
                                                    compact = true,
                                                    onOpen = onManga,
                                                )
                                                entry.presentation?.chapters.orEmpty().forEach { chapter ->
                                                    ChapterButton(
                                                        chapter,
                                                        state.opening == chapter.url,
                                                    ) {
                                                        onChapter(
                                                            entry,
                                                            chapter,
                                                        )
                                                    }
                                                }
                                                entry.presentation?.details.orEmpty().forEach {
                                                    Text(
                                                        it,
                                                        style = MaterialTheme.typography.bodySmall,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            items(
                                count = (entries.size + columns - 1) / columns,
                                key = { section.id + ":" + entries[it * columns].key },
                                contentType = { section.layout },
                            ) { rowIndex ->
                                val first = rowIndex * columns
                                val end = minOf(first + columns, entries.size)
                                Row(
                                    Modifier.animateItem(
                                        fadeInSpec = tween(motionDuration),
                                        fadeOutSpec = tween(motionDuration),
                                        placementSpec = tween(motionDuration),
                                    ).fillMaxWidth().padding(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    for (index in first until end) {
                                        val entry = entries[index]
                                        ClassicMangaUpdateCard(
                                            entry,
                                            state.opening,
                                            onManga,
                                            sources,
                                            Modifier.weight(1f),
                                            onChapter = { onChapter(entry, it) },
                                        )
                                    }
                                    repeat(first + columns - end) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                        if (row?.page?.hasNextPage == true && entries.isNotEmpty()) {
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

@Composable
private fun SectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        modifier.padding(horizontal = 20.dp),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ClassicMangaUpdateCard(
    item: MangaHomeItem,
    opening: String?,
    onTitle: (Manga) -> Unit,
    sources: Map<Long, String>,
    modifier: Modifier = Modifier,
    onChapter: (MangaHomeChapter) -> Unit,
) {
    val onManga = { onTitle(item.manga) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .4f)),
        modifier = modifier.fillMaxWidth().nsfwPrivacy(item.manga),
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.width(100.dp)) {
                Artwork(
                    item.manga.copy(favorite = false),
                    item.manga.title,
                    Modifier.fillMaxWidth().clickable(onClick = onManga),
                    animated = false,
                )
                item.presentation?.rank?.let { rank ->
                    Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(bottomEnd = 10.dp)) {
                        Text(
                            rank.toString(),
                            Modifier.padding(
                                horizontal = 10.dp,
                                vertical = 6.dp,
                            ),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    item.manga.title,
                    Modifier.clickable(onClick = onManga),
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                MangaKnownSourceAction(
                    item,
                    sources[item.manga.source].orEmpty(),
                    sources.keys,
                    compact = true,
                    onOpen = onTitle,
                )
                item.presentation?.badges?.takeIf { it.isNotEmpty() }?.let {
                    Text(
                        it.joinToString(" · "),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                item.presentation?.details.orEmpty().forEach {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item.presentation?.chapters.orEmpty().forEach { chapter ->
                    ChapterButton(chapter, opening == chapter.url) { onChapter(chapter) }
                }
                if (item.presentation?.chapters.isNullOrEmpty()) {
                    TextButton(
                        onClick = onManga,
                        contentPadding = PaddingValues(horizontal = 0.dp),
                    ) { Text(androidStringResource(R.string.reading_home_open_title)) }
                }
            }
        }
    }
}

@Composable
private fun ChapterButton(chapter: MangaHomeChapter, loading: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = !loading,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            if (chapter.isNew) {
                MaterialTheme.colorScheme.primary.copy(alpha = .35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f)
            },
        ),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Box {
            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    if (loading) androidStringResource(R.string.reading_home_opening) else chapter.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (chapter.isNew || !chapter.date.isNullOrBlank()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (chapter.isNew) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    androidStringResource(R.string.reading_home_new),
                                    Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        chapter.date?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (loading) {
                ActivityIndicator(Modifier.align(Alignment.BottomEnd).padding(6.dp).size(16.dp))
            }
        }
    }
}
