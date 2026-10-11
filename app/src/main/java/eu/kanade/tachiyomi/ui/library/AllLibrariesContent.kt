package eu.kanade.tachiyomi.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.discovery.LocalHomeContentActive
import eu.kanade.presentation.library.components.DownloadsBadge
import eu.kanade.presentation.library.components.EntryComfortableGridItem
import eu.kanade.presentation.library.components.EntryCompactGridItem
import eu.kanade.presentation.library.components.EntryListItem
import eu.kanade.presentation.library.components.LazyLibraryGrid
import eu.kanade.presentation.library.components.LibraryShelfActionsSheet
import eu.kanade.presentation.library.components.LibraryShelfItem
import eu.kanade.presentation.library.components.LibraryShelfPosition
import eu.kanade.presentation.library.components.LibraryShelfSectionHeader
import eu.kanade.presentation.library.components.UnviewedBadge
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.privacy.privacyRegion
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.theme.cinemaHairline
import eu.kanade.presentation.theme.cinemaPanel
import eu.kanade.presentation.util.animateItemFastScroll
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.library.anime.AnimeLibraryUpdateJob
import eu.kanade.tachiyomi.data.library.manga.MangaLibraryUpdateJob
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import eu.kanade.tachiyomi.ui.entries.merge.toGroupScreen
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryScreenModel
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryScreenModel
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.privacy.PrivacyArea
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import it.lorelore.nyanime.novel.NovelLibrary
import it.lorelore.nyanime.novel.NovelStore
import it.lorelore.nyanime.novel.ui.NovelReaderActivity
import it.lorelore.nyanime.novel.ui.NovelRemoveDialog
import it.lorelore.nyanime.novel.ui.NovelShelfQuery
import it.lorelore.nyanime.novel.ui.NovelShelfSnapshot
import it.lorelore.nyanime.novel.ui.rememberNovelShelf
import it.lorelore.nyanime.presentation.design.components.ActivityIndicator
import it.lorelore.nyanime.presentation.library.LibraryFilterEmpty
import it.lorelore.nyanime.presentation.library.LibraryQuickFilter
import it.lorelore.nyanime.presentation.library.LibraryQuickFilters
import it.lorelore.nyanime.presentation.library.LibraryRecovery
import it.lorelore.nyanime.presentation.library.LibraryViewCollection
import it.lorelore.nyanime.presentation.library.LibraryViewSettings
import it.lorelore.nyanime.presentation.library.SavedLibraryViewsBar
import it.lorelore.nyanime.presentation.library.UnifiedLibraryOrder
import it.lorelore.nyanime.presentation.library.UnifiedLibraryOrderChip
import it.lorelore.nyanime.presentation.library.collectionReferences
import it.lorelore.nyanime.presentation.library.libraryRecovery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.entries.merge.model.EntryMerge
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.presentation.core.util.plus
import tachiyomi.source.local.entries.anime.isLocal
import tachiyomi.source.local.entries.manga.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.random.Random
import androidx.compose.foundation.lazy.grid.items as gridItems
import tachiyomi.presentation.core.i18n.stringResource as translated

private data class LibraryDrawScope(
    val collection: String?,
    val quickFilter: LibraryQuickFilter,
    val novels: NovelShelfQuery,
)

@Composable
internal fun rememberAllLibrariesContent(
    animeModel: AnimeLibraryScreenModel,
    mangaModel: MangaLibraryScreenModel,
): @Composable (active: Boolean) -> Unit {
    val animeState by animeModel.state.collectAsState()
    val mangaState by mangaModel.state.collectAsState()
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    var quickFilter by rememberSaveable { mutableStateOf(LibraryQuickFilter.ALL) }
    var order by rememberSaveable { mutableStateOf(UnifiedLibraryOrder.AUTOMATIC) }
    var collection by rememberSaveable { mutableStateOf<String?>(null) }
    val novelLibrary = remember { Injekt.get<NovelLibrary>() }
    var novelRequested by rememberSaveable(query, collection, quickFilter) { mutableIntStateOf(40) }
    var novelRetry by remember { mutableIntStateOf(0) }
    val novelsEnabled = (collection == null || collection == "novel") && quickFilter != LibraryQuickFilter.NEWS
    val novelShelf =
        rememberNovelShelf(
            query.orEmpty(),
            novelRequested,
            novelRetry,
            enabled = novelsEnabled,
            inProgressOnly = quickFilter == LibraryQuickFilter.CONTINUE,
        )
    val collections =
        animeState.categories.map { "anime:${it.id}" to "Anime · ${it.visualName}" } +
            mangaState.categories.map { "manga:${it.id}" to "Manga · ${it.visualName}" } +
            listOf("novel" to stringResource(R.string.novel_library))
    val portableCollections = remember(animeState.categories, mangaState.categories) {
        collectionReferences("anime", animeState.categories) +
            collectionReferences("manga", mangaState.categories) +
            ("novel" to LibraryViewCollection("novel"))
    }
    LaunchedEffect(animeState.isLoading, mangaState.isLoading, collection, collections.map { it.first }) {
        if (!animeState.isLoading &&
            !mangaState.isLoading &&
            collection != null &&
            collections.none { it.first == collection }
        ) {
            collection = null
        }
    }
    var aliasesReady by remember { mutableStateOf(false) }
    LaunchedEffect(query != null) {
        if (query != null && !aliasesReady) {
            Injekt.get<eu.kanade.tachiyomi.data.search.SmartTitleSearch>().prepareLibrary()
            aliasesReady = true
        }
    }

    // Reuse the sorted catalogue while the query changes. Novel pages already arrive filtered.
    val animeLibrary = if (query.isNullOrBlank()) animeState.unsearchedLinkedLibrary else animeState.unsearchedLibrary
    val mangaLibrary = if (query.isNullOrBlank()) mangaState.unsearchedLinkedLibrary else mangaState.unsearchedLibrary
    val selectedCollection = collection
    val catalogue by key(selectedCollection) {
        produceState<List<Pair<String, UnifiedLibraryEntry>>?>(null, animeLibrary, mangaLibrary) {
            value = withContext(Dispatchers.Default) {
                prepareAllLibraryCatalogue(animeLibrary, mangaLibrary, selectedCollection)
            }
        }
    }
    val sortedCatalogue = catalogue
    val searchQuery = query.orEmpty()
    val novels = novelShelf.entries
    val selectedQuickFilter = quickFilter
    val preparedEntries by key(selectedCollection, novelShelf.request) {
        produceState<List<UnifiedLibraryEntry>?>(
            null,
            sortedCatalogue,
            searchQuery,
            aliasesReady,
            novels,
            selectedQuickFilter,
            order,
        ) {
            if (sortedCatalogue != null) {
                value = withContext(Dispatchers.Default) {
                    prepareAllLibraryEntries(sortedCatalogue, novels, searchQuery, selectedQuickFilter, order)
                }
            }
        }
    }
    val filteredEntries = preparedEntries.orEmpty()

    return { active ->
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val playerPreferences = remember { Injekt.get<PlayerPreferences>() }
        val snackbar = remember { SnackbarHostState() }
        val displayPreference = remember { Injekt.get<LibraryPreferences>().allDisplayMode() }
        val displayMode by displayPreference.collectAsState()
        val viewedNotices = remember { Injekt.get<UiPreferences>().viewedLibraryShelfNotices() }
        val drawScope = LibraryDrawScope(selectedCollection, selectedQuickFilter, novelShelf.request)
        val visible = active && LocalHomeContentActive.current
        val currentDrawScope by rememberUpdatedState(drawScope.takeIf { visible })
        var picking by remember { mutableStateOf(false) }
        val canDraw = visible &&
            !picking &&
            preparedEntries != null &&
            !animeState.isLoading &&
            !mangaState.isLoading &&
            !novelShelf.loading &&
            !novelShelf.error &&
            (searchQuery.isBlank() || aliasesReady) &&
            (filteredEntries.isNotEmpty() || novelShelf.total > 0)

        fun openNovel(id: String) {
            context.startActivity(NovelReaderActivity.intent(context, id))
        }

        fun openEntry(entry: UnifiedLibraryEntry) {
            acknowledgeShelfNotices(viewedNotices, entry.status)
            when (entry) {
                is UnifiedLibraryEntry.Anime -> navigator.push(
                    entry.linkedGroup?.toGroupScreen() ?: AnimeScreen(entry.item.libraryAnime.id),
                )
                is UnifiedLibraryEntry.Manga -> navigator.push(
                    entry.linkedGroup?.toGroupScreen() ?: MangaScreen(entry.item.libraryManga.id),
                )
                is UnifiedLibraryEntry.Novel -> openNovel(entry.shelf.id)
            }
        }

        fun drawEntry() {
            if (!canDraw || picking) return
            val route = navigator.lastItem
            picking = true
            scope.launch {
                try {
                    val entries = withContext(Dispatchers.Default) {
                        val candidates = prepareAllLibraryCatalogue(animeLibrary, mangaLibrary, drawScope.collection)
                        prepareAllLibraryEntries(
                            candidates,
                            emptyList(),
                            drawScope.novels.query,
                            drawScope.quickFilter,
                            UnifiedLibraryOrder.TITLE,
                        ).distinctBy { it.linkedGroup?.id ?: it.key }
                    }
                    val novel = if (novelsEnabled) {
                        withContext(Dispatchers.IO) {
                            if (context.getDatabasePath(NovelStore.DATABASE_NAME).isFile) {
                                val request = drawScope.novels
                                novelLibrary.store.drawFromShelf(
                                    request.query,
                                    request.inProgressOnly,
                                    request.localFilesOnly,
                                )
                            } else {
                                null
                            }
                        }
                    } else {
                        null
                    }
                    if (currentDrawScope != drawScope || navigator.lastItem != route) return@launch
                    val count = entries.size.toLong() + (novel?.total ?: 0)
                    if (count == 0L) {
                        snackbar.showSnackbar(context.getString(R.string.library_random_empty))
                    } else {
                        val index = Random.nextLong(count)
                        if (index < entries.size) {
                            openEntry(entries[index.toInt()])
                        } else {
                            openNovel(requireNotNull(novel).bookId)
                        }
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    if (currentDrawScope == drawScope && navigator.lastItem == route) {
                        snackbar.showSnackbar(context.getString(R.string.library_random_failed))
                    }
                } finally {
                    picking = false
                }
            }
        }

        val savedViews: @Composable () -> Unit = {
            SavedLibraryViewsBar(
                medium = "all",
                capture = { LibraryViewSettings(quickFilter, order.name, collection?.let(portableCollections::get)) },
                apply = { view ->
                    val target = view.collection?.let { reference ->
                        portableCollections.entries.singleOrNull { it.value == reference }?.key
                    }
                    query = null
                    quickFilter = view.quickFilter
                    collection = target
                    order = UnifiedLibraryOrder.restore(view.order)
                    if (target == null && view.collection != null) {
                        snackbar.showSnackbar(context.getString(R.string.library_view_category_missing))
                    }
                },
                order = {
                    IconButton(onClick = ::drawEntry, enabled = canDraw) {
                        Icon(Icons.Outlined.Shuffle, translated(MR.strings.action_open_random_manga))
                    }
                    UnifiedLibraryOrderChip(order) { order = it }
                },
            )
        }

        fun refreshAll() {
            val animeStarted = AnimeLibraryUpdateJob.startNow(context, null)
            val mangaStarted = MangaLibraryUpdateJob.startNow(context, null)
            scope.launch {
                snackbar.showSnackbar(
                    context.getString(
                        if (animeStarted || mangaStarted) {
                            R.string.library_all_refresh_started
                        } else {
                            R.string.library_all_refresh_running
                        },
                    ),
                )
            }
        }

        Scaffold(
            modifier = Modifier.privacyRegion(PrivacyArea.LIBRARY),
            snackbarHost = { SnackbarHost(snackbar) },
        ) { contentPadding ->
            when {
                animeState.isLoading && mangaState.isLoading -> {
                    Box(
                        Modifier.fillMaxSize().padding(contentPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        ActivityIndicator()
                    }
                }
                filteredEntries.isEmpty() &&
                    query == null &&
                    collection == null &&
                    quickFilter == LibraryQuickFilter.ALL &&
                    preparedEntries != null &&
                    !animeState.isLoading &&
                    !mangaState.isLoading &&
                    !novelShelf.loading &&
                    !novelShelf.error -> {
                    Column(
                        Modifier.fillMaxSize().padding(contentPadding)
                            .verticalScroll(rememberScrollState()).padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            Icons.Outlined.CollectionsBookmark,
                            contentDescription = null,
                            modifier = Modifier.size(42.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.library_all_empty_title),
                            modifier = Modifier.padding(top = 16.dp),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.library_empty_hint),
                            modifier = Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        savedViews()
                    }
                }
                else -> {
                    Column(Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
                        val animeAndMangaCount = remember(filteredEntries) {
                            filteredEntries.count { it !is UnifiedLibraryEntry.Novel }
                        }
                        AllLibraryControls(
                            query = query,
                            count = animeAndMangaCount + novelShelf.total,
                            displayMode = displayMode,
                            onDisplayMode = displayPreference::set,
                            onQueryChange = { query = it },
                            onRefresh = ::refreshAll,
                            collections = collections,
                            collection = collection,
                            onCollection = { collection = it },
                        )
                        LibraryQuickFilters(quickFilter) { quickFilter = it }
                        savedViews()
                        if (filteredEntries.isEmpty() && (preparedEntries == null || novelShelf.loading)) {
                            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                ActivityIndicator(Modifier.size(24.dp))
                            }
                        } else if (filteredEntries.isEmpty() && !novelShelf.error && !novelShelf.more) {
                            libraryRecovery(quickFilter, query, collection)?.let { recovery ->
                                LibraryFilterEmpty(
                                    quickFilter = quickFilter,
                                    recovery = recovery,
                                    modifier = Modifier.padding(bottom = contentPadding.calculateBottomPadding()),
                                    onReset = {
                                        when (recovery) {
                                            LibraryRecovery.QUICK_FILTER -> quickFilter = LibraryQuickFilter.ALL
                                            LibraryRecovery.QUERY -> query = ""
                                            LibraryRecovery.COLLECTION -> collection = null
                                        }
                                    },
                                )
                            }
                        }
                        AllLibraryShelf(
                            entries = filteredEntries,
                            groupNews = quickFilter == LibraryQuickFilter.ALL && order == UnifiedLibraryOrder.AUTOMATIC,
                            displayMode = displayMode,
                            contentPadding =
                            PaddingValues(
                                bottom =
                                contentPadding.calculateBottomPadding() +
                                    eu.kanade.tachiyomi.ui.home.LocalFloatingNavigationInset
                                        .current,
                            ),
                            onOpen = ::openEntry,
                            onContinue = { entry ->
                                acknowledgeShelfNotices(viewedNotices, entry.status)
                                when (entry) {
                                    is UnifiedLibraryEntry.Anime ->
                                        scope.launchIO {
                                            val episode =
                                                animeModel.getNextUnseenEpisode(
                                                    entry.item.libraryAnime.anime,
                                                ) ?: return@launchIO
                                            MainActivity.startPlayerActivity(
                                                context,
                                                episode.animeId,
                                                episode.id,
                                                playerPreferences.alwaysUseExternalPlayer().get(),
                                            )
                                        }
                                    is UnifiedLibraryEntry.Novel ->
                                        context.startActivity(
                                            NovelReaderActivity.intent(context, entry.shelf.id),
                                        )
                                    is UnifiedLibraryEntry.Manga ->
                                        scope.launchIO {
                                            val chapter =
                                                mangaModel.getNextUnreadChapter(
                                                    entry.item.libraryManga.manga,
                                                ) ?: return@launchIO
                                            context.startActivity(
                                                ReaderActivity.newIntent(
                                                    context,
                                                    chapter.mangaId,
                                                    chapter.id,
                                                ),
                                            )
                                        }
                                }
                            },
                            onDownload = { entry ->
                                when (entry) {
                                    is UnifiedLibraryEntry.Anime -> {
                                        animeModel.downloadAllUnseen(entry.item.libraryAnime.anime)
                                    }
                                    is UnifiedLibraryEntry.Manga -> {
                                        mangaModel.downloadAllUnread(entry.item.libraryManga.manga)
                                    }
                                    is UnifiedLibraryEntry.Novel ->
                                        Unit // Local documents are already present or require
                                    // relinking.
                                }
                            },
                            onMarkViewed = { entry, viewed ->
                                when (entry) {
                                    is UnifiedLibraryEntry.Anime ->
                                        animeModel.markSeen(entry.item.libraryAnime, viewed)
                                    is UnifiedLibraryEntry.Manga ->
                                        mangaModel.markRead(entry.item.libraryManga, viewed)
                                    is UnifiedLibraryEntry.Novel ->
                                        Unit // The novel menu has structural reading actions.
                                }
                            },
                            onRemoveNovel = { entry ->
                                novelLibrary.commit {
                                    novelLibrary.store.setFavorite(entry.shelf.id, false)
                                }
                            },
                            novelFooter =
                            if (
                                novelShelf.more ||
                                novelShelf.error ||
                                novelShelf.loading &&
                                novelShelf.entries.isNotEmpty()
                            ) {
                                {
                                    NovelShelfFooter(
                                        novelShelf,
                                        { novelRequested += 40 },
                                        { novelRetry++ },
                                    )
                                }
                            } else {
                                null
                            },
                            onRefresh = { entry ->
                                when (entry) {
                                    is UnifiedLibraryEntry.Anime ->
                                        AnimeLibraryUpdateJob.startNow(context, null)
                                    is UnifiedLibraryEntry.Manga ->
                                        MangaLibraryUpdateJob.startNow(context, null)
                                    is UnifiedLibraryEntry.Novel -> novelRetry++
                                }
                            },
                        )
                    }
                }
            }
        }

        BackHandler(enabled = active && query != null) { query = null }
    }
}

@Composable
private fun AllLibraryControls(
    query: String?,
    count: Int,
    displayMode: LibraryDisplayMode,
    onDisplayMode: (LibraryDisplayMode) -> Unit,
    onQueryChange: (String?) -> Unit,
    onRefresh: () -> Unit,
    collections: List<Pair<String, String>>,
    collection: String?,
    onCollection: (String?) -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var focusOnSearch by remember { mutableStateOf(false) }
    var displayMenu by remember { mutableStateOf(false) }
    var collectionMenu by remember { mutableStateOf(false) }
    val cinema = LocalCinemaGlass.current
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = if (cinema) 16.dp else 12.dp, vertical = 5.dp),
        shape = RoundedCornerShape(20.dp),
        color = if (cinema) colors.cinemaPanel else colors.surfaceContainerLow,
        border = if (cinema) colors.cinemaHairline else BorderStroke(1.dp, colors.outlineVariant),
    ) {
        if (query == null) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val compact = maxWidth < 360.dp || LocalDensity.current.fontScale > 1.15f
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = if (compact) 2.dp else 14.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!compact) {
                        Icon(
                            Icons.Outlined.CollectionsBookmark,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        androidx.compose.material3.TextButton(onClick = { collectionMenu = true }) {
                            Text(
                                collections.find { it.first == collection }?.second
                                    ?: stringResource(R.string.library_filter_all_titles),
                                modifier = Modifier.weight(1f, fill = false),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Icon(Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        DropdownMenu(
                            expanded = collectionMenu,
                            onDismissRequest = { collectionMenu = false },
                        ) {
                            DropdownMenuItem(
                                modifier = Modifier.semantics { selected = collection == null },
                                text = {
                                    Text(stringResource(R.string.library_all_categories))
                                },
                                onClick = {
                                    onCollection(null)
                                    collectionMenu = false
                                },
                            )
                            collections.forEach { (key, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    modifier = Modifier.semantics { selected = collection == key },
                                    trailingIcon = if (collection == key) {
                                        { Icon(Icons.Outlined.Check, null) }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        onCollection(key)
                                        collectionMenu = false
                                    },
                                )
                            }
                        }
                    }
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box {
                        IconButton(onClick = { displayMenu = true }) {
                            Icon(Icons.Outlined.ViewModule, translated(MR.strings.action_display_mode))
                        }
                        DropdownMenu(
                            expanded = displayMenu,
                            onDismissRequest = { displayMenu = false },
                        ) {
                            allLibraryDisplayModes.forEach { (mode, label) ->
                                DropdownMenuItem(
                                    text = { Text(translated(label)) },
                                    modifier = Modifier.semantics { selected = displayMode == mode },
                                    onClick = {
                                        onDisplayMode(mode)
                                        displayMenu = false
                                    },
                                    leadingIcon =
                                    if (displayMode == mode) {
                                        { Icon(Icons.Outlined.Check, null) }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = {
                        focusOnSearch = true
                        onQueryChange("")
                    }) {
                        Icon(Icons.Outlined.Search, stringResource(R.string.library_search_action))
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Outlined.Refresh, stringResource(R.string.library_all_refresh))
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        focusManager.clearFocus()
                        onQueryChange(null)
                    },
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.library_close_search))
                }
                TextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                    placeholder = {
                        Text(
                            collections.firstOrNull { it.first == collection }?.second
                                ?: stringResource(R.string.library_search_action),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    singleLine = true,
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = {
                                onQueryChange("")
                                focusRequester.requestFocus()
                            }) {
                                Icon(Icons.Outlined.Close, stringResource(R.string.library_clear_query))
                            }
                        }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    colors =
                    TextFieldDefaults.colors(
                        focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedContainerColor =
                        androidx.compose.ui.graphics.Color.Transparent,
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor =
                        androidx.compose.ui.graphics.Color.Transparent,
                    ),
                )
                if (query.isNotBlank()) {
                    Text(
                        text = count.toString(),
                        modifier = Modifier.padding(end = 14.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LaunchedEffect(focusOnSearch) {
                if (focusOnSearch) {
                    focusRequester.requestFocus()
                    focusOnSearch = false
                }
            }
        }
    }
}

private val allLibraryDisplayModes =
    listOf(
        LibraryDisplayMode.CompactGrid to MR.strings.action_display_grid,
        LibraryDisplayMode.ComfortableGrid to MR.strings.action_display_comfortable_grid,
        LibraryDisplayMode.CoverOnlyGrid to MR.strings.action_display_cover_only_grid,
        LibraryDisplayMode.List to MR.strings.action_display_list,
        LibraryDisplayMode.Shelf to MR.strings.action_display_shelf,
    )

@Composable
private fun AllLibraryShelf(
    entries: List<UnifiedLibraryEntry>,
    groupNews: Boolean,
    displayMode: LibraryDisplayMode,
    contentPadding: PaddingValues,
    onOpen: (UnifiedLibraryEntry) -> Unit,
    onContinue: (UnifiedLibraryEntry) -> Unit,
    onDownload: (UnifiedLibraryEntry) -> Unit,
    onMarkViewed: (UnifiedLibraryEntry, Boolean) -> Unit,
    onRefresh: (UnifiedLibraryEntry) -> Unit,
    onRemoveNovel: (UnifiedLibraryEntry.Novel) -> Unit,
    novelFooter: (@Composable () -> Unit)?,
) {
    var menuEntry by remember { mutableStateOf<UnifiedLibraryEntry?>(null) }
    var downloading by remember { mutableStateOf<Set<String>>(emptySet()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val haptic = LocalHapticFeedback.current
    val motion = appMotionEnabled()

    val needsClock = displayMode == LibraryDisplayMode.Shelf &&
        remember(entries) {
            entries.any { it.status.nextReleaseAt != null }
        }
    LaunchedEffect(needsClock) {
        if (!needsClock) return@LaunchedEffect
        now = System.currentTimeMillis()
        while (isActive) {
            delay(60_000L - (System.currentTimeMillis() % 60_000L))
            now = System.currentTimeMillis()
        }
    }
    LaunchedEffect(downloading) {
        if (downloading.isNotEmpty()) {
            delay(1_200)
            downloading = emptySet()
        }
    }

    fun LazyListScope.shelfRows(group: List<UnifiedLibraryEntry>) {
        itemsIndexed(
            items = group,
            key = { _, entry -> "all_entry_${entry.key}" },
            contentType = { _, _ -> "all_library_shelf_item" },
        ) { index, entry ->
            UnifiedShelfRow(
                modifier =
                Modifier.then(
                    if (motion) Modifier.animateItemFastScroll() else Modifier,
                ),
                entry = entry,
                index = index,
                groupSize = group.size,
                now = if (entry.status.nextReleaseAt != null) now else 0L,
                downloading = entry.key in downloading,
                onOpen = { onOpen(entry) },
                onContinue = { onContinue(entry) },
                onDownload = {
                    downloading = downloading + entry.key
                    onDownload(entry)
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (entry.linkedGroup != null) onOpen(entry) else menuEntry = entry
                },
            )
        }
    }

    if (displayMode == LibraryDisplayMode.Shelf) {
        val (news, library) = remember(entries, groupNews) {
            if (groupNews) {
                entries.partition { it.status.newReleaseCount > 0 }
            } else {
                emptyList<UnifiedLibraryEntry>() to entries
            }
        }
        FastScrollLazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding + PaddingValues(horizontal = 12.dp, vertical = 7.dp),
        ) {
            if (news.isNotEmpty()) {
                item(key = "all_news_header", contentType = "library_shelf_header") {
                    LibraryShelfSectionHeader(
                        title = stringResource(R.string.library_shelf_news),
                        count = news.size,
                        isNews = true,
                    )
                }
            }
            shelfRows(news)
            if (news.isNotEmpty() && library.isNotEmpty()) {
                item(key = "all_library_header", contentType = "library_shelf_header") {
                    LibraryShelfSectionHeader(
                        title = stringResource(R.string.library_shelf_collection),
                        count = library.size,
                        isNews = false,
                    )
                }
            }
            shelfRows(library)
            novelFooter?.let { footer ->
                item(key = "all_novel_more", contentType = "novel_more") { footer() }
            }
        }
    } else {
        AllLibraryGridOrList(
            entries = entries,
            displayMode = displayMode,
            contentPadding = contentPadding,
            onOpen = onOpen,
            onContinue = onContinue,
            onLongClick = { if (it.linkedGroup != null) onOpen(it) else menuEntry = it },
            novelFooter = novelFooter,
        )
    }

    menuEntry?.let { entry ->
        if (entry is UnifiedLibraryEntry.Novel) {
            NovelRemoveDialog(
                book = entry.shelf.item.book,
                onDismiss = { menuEntry = null },
                onRemove = {
                    onRemoveNovel(entry)
                    menuEntry = null
                },
            )
            return@let
        }
        LibraryShelfActionsSheet(
            title = entry.title,
            coverData = entry.cover,
            isAnime = entry is UnifiedLibraryEntry.Anime,
            hasUnviewed = entry.unviewedCount > 0,
            onDismiss = { menuEntry = null },
            onOpen = { onOpen(entry) },
            onContinue = { onContinue(entry) }.takeIf { entry.canContinue },
            onMarkViewed = { onMarkViewed(entry, true) },
            onMarkUnviewed = { onMarkViewed(entry, false) },
            onUpdate = { onRefresh(entry) },
            onChangeCategory = null,
            onSelect = null,
            onRemove = null,
        )
    }
}

@Composable
private fun AllLibraryGridOrList(
    entries: List<UnifiedLibraryEntry>,
    displayMode: LibraryDisplayMode,
    contentPadding: PaddingValues,
    onOpen: (UnifiedLibraryEntry) -> Unit,
    onContinue: (UnifiedLibraryEntry) -> Unit,
    onLongClick: (UnifiedLibraryEntry) -> Unit,
    novelFooter: (@Composable () -> Unit)?,
) {
    if (displayMode == LibraryDisplayMode.List) {
        FastScrollLazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding + PaddingValues(vertical = 8.dp),
        ) {
            items(entries, key = { it.key }, contentType = { "all_library_list_item" }) { entry ->
                EntryListItem(
                    title = entry.title,
                    coverData = entry.cover,
                    contentLabels = entry.contentLabels,
                    libraryStyle = true,
                    onClick = { onOpen(entry) },
                    onLongClick = { onLongClick(entry) },
                    onClickContinueViewing = { onContinue(entry) }.takeIf { entry.canContinue },
                    badge = {
                        DownloadsBadge(count = entry.downloadCount)
                        UnviewedBadge(count = entry.unviewedCount)
                    },
                )
            }
            novelFooter?.let { footer ->
                item(key = "all_novel_more", contentType = "novel_more") { footer() }
            }
        }
    } else {
        LazyLibraryGrid(
            modifier = Modifier.fillMaxSize(),
            columns = 0,
            contentPadding = contentPadding,
            showTitle = displayMode != LibraryDisplayMode.CoverOnlyGrid,
        ) {
            gridItems(entries, key = { it.key }, contentType = { "all_library_grid_item" }) { entry ->
                val onOpenEntry = { onOpen(entry) }
                val onLongClickEntry = { onLongClick(entry) }
                val onContinueEntry = { onContinue(entry) }.takeIf { entry.canContinue }
                if (displayMode == LibraryDisplayMode.ComfortableGrid) {
                    EntryComfortableGridItem(
                        title = entry.title,
                        coverData = entry.cover,
                        contentLabels = entry.contentLabels,
                        libraryStyle = true,
                        onClick = onOpenEntry,
                        onLongClick = onLongClickEntry,
                        onClickContinueViewing = onContinueEntry,
                        coverBadgeStart = {
                            DownloadsBadge(count = entry.downloadCount)
                            UnviewedBadge(count = entry.unviewedCount)
                        },
                    )
                } else {
                    EntryCompactGridItem(
                        title =
                        entry.title.takeIf { displayMode == LibraryDisplayMode.CompactGrid },
                        coverOnlyTitle = entry.title,
                        coverData = entry.cover,
                        contentLabels = entry.contentLabels,
                        libraryStyle = true,
                        onClick = onOpenEntry,
                        onLongClick = onLongClickEntry,
                        onClickContinueViewing = onContinueEntry,
                        coverBadgeStart = {
                            DownloadsBadge(count = entry.downloadCount)
                            UnviewedBadge(count = entry.unviewedCount)
                        },
                    )
                }
            }
            novelFooter?.let { footer ->
                item(key = "all_novel_more", span = { GridItemSpan(maxLineSpan) }) { footer() }
            }
        }
    }
}

@Composable
private fun UnifiedShelfRow(
    modifier: Modifier,
    entry: UnifiedLibraryEntry,
    index: Int,
    groupSize: Int,
    now: Long,
    downloading: Boolean,
    onOpen: () -> Unit,
    onContinue: () -> Unit,
    onDownload: () -> Unit,
    onLongClick: () -> Unit,
) {
    if (entry is UnifiedLibraryEntry.Novel) {
        it.lorelore.nyanime.presentation.library.LibraryEntryRow(
            title = entry.title,
            cover = entry.cover,
            progress = entry.progressText(),
            fraction = entry.progressFraction,
            status =
            entry.shelf.item.book.authors.joinToString().ifBlank {
                entry.shelf.item.book.format.name
            },
            news = false,
            manga = true,
            downloads = 0,
            downloading = false,
            selected = false,
            labels = null,
            onOpen = onOpen,
            onLongClick = onLongClick,
            onContinue = onContinue,
            onDownload = null,
            modifier = modifier.padding(vertical = 1.dp),
            mediumLabel = stringResource(R.string.novel_library),
            posterTransition = false,
        )
        return
    }
    val position =
        when {
            groupSize == 1 -> LibraryShelfPosition.Only
            index == 0 -> LibraryShelfPosition.First
            index == groupSize - 1 -> LibraryShelfPosition.Last
            else -> LibraryShelfPosition.Middle
        }
    LibraryShelfItem(
        title = entry.title,
        coverData = entry.cover,
        status = entry.status,
        progressText = entry.progressText(),
        progressFraction = entry.progressFraction,
        unviewedCount = entry.unviewedCount,
        downloadCount = entry.downloadCount,
        isAnime = entry is UnifiedLibraryEntry.Anime,
        isLocal = entry.isLocal,
        selected = false,
        now = now,
        downloading = downloading,
        position = position,
        onClick = onOpen,
        onLongClick = onLongClick,
        onContinue = onContinue.takeIf { entry.canContinue },
        onDownload = onDownload.takeIf { !entry.isLocal && entry.unviewedCount > 0 && entry.linkedGroup == null },
        contentLabels = entry.contentLabels,
        modifier = modifier.padding(vertical = 1.dp),
    )
}

@Composable
private fun UnifiedLibraryEntry.progressText(): String =
    when (this) {
        is UnifiedLibraryEntry.Novel ->
            shelf.fraction?.let {
                stringResource(R.string.novel_percent_read, (it * 100).toInt())
            }
                ?: stringResource(
                    if (shelf.item.position == null) {
                        R.string.novel_ready_to_read
                    } else {
                        R.string.novel_saved_position
                    },
                )
        is UnifiedLibraryEntry.Anime ->
            stringResource(
                R.string.library_shelf_episode_progress,
                item.libraryAnime.seenCount,
                item.libraryAnime.totalCount,
            )
        is UnifiedLibraryEntry.Manga ->
            stringResource(
                R.string.library_shelf_chapter_progress,
                item.libraryManga.readCount,
                item.libraryManga.totalChapters,
            )
    }

@Composable
private fun NovelShelfFooter(state: NovelShelfSnapshot, onMore: () -> Unit, onRetry: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.loading) {
            ActivityIndicator(Modifier.size(20.dp))
        } else if (state.error || state.more) {
            androidx.compose.material3.TextButton(if (state.error) onRetry else onMore) {
                Text(
                    stringResource(
                        if (state.error) R.string.novel_retry else R.string.novel_load_more,
                    ),
                )
            }
        }
    }
}
