package eu.kanade.presentation.entries.manga

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.releases.ReleaseFollowAction
import eu.kanade.presentation.entries.DownloadAction
import eu.kanade.presentation.entries.components.EntryDownloadsSummary
import eu.kanade.presentation.entries.details.DetailAction
import eu.kanade.presentation.entries.details.DetailDownloadActions
import eu.kanade.presentation.entries.details.DetailPart
import eu.kanade.presentation.entries.details.DetailResume
import eu.kanade.presentation.entries.details.TitleDetailsIcons
import eu.kanade.presentation.entries.details.TitleDetailsScreen
import eu.kanade.presentation.entries.details.detailStatus
import eu.kanade.presentation.entries.details.rememberDetailDateFormatter
import eu.kanade.presentation.entries.manga.components.ChapterDownloadAction
import eu.kanade.presentation.entries.manga.components.ChapterDownloadIndicator
import eu.kanade.presentation.entries.manga.components.getSwipeAction
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.privacy.contentPrivacyRegion
import eu.kanade.presentation.privacy.nsfwPrivacy
import eu.kanade.presentation.share.ContentShareDialog
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.releases.ReleaseMedium
import eu.kanade.tachiyomi.data.releases.ReleaseStore
import eu.kanade.tachiyomi.data.share.ContentLink
import eu.kanade.tachiyomi.data.share.SharedMedium
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.manga.getNameForMangaInfo
import eu.kanade.tachiyomi.ui.browse.manga.extension.details.MangaSourcePreferencesScreen
import eu.kanade.tachiyomi.ui.entries.manga.ChapterList
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreenModel
import eu.kanade.tachiyomi.ui.privacy.PrivacyArea
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import me.saket.swipe.SwipeableActionsBox
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.history.manga.interactor.GetMangaHistory
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.manga.model.StubMangaSource
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import androidx.compose.ui.res.stringResource as androidStringResource
import tachiyomi.core.common.i18n.stringResource as localized

@Composable
internal fun MangaDetailsScreen(
    state: MangaScreenModel.State.Success,
    information: @Composable () -> Unit,
    repeatAction: AppBar.OverflowAction?,
    snackbarHostState: SnackbarHostState,
    nextUpdate: Instant?,
    chapterSwipeStartAction: LibraryPreferences.ChapterSwipeAction,
    chapterSwipeEndAction: LibraryPreferences.ChapterSwipeAction,
    navigateUp: () -> Unit,
    onChapterClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    onAddToLibraryClicked: () -> Unit,
    onWebViewClicked: (() -> Unit)?,
    onWebViewLongClicked: (() -> Unit)?,
    onTrackingClicked: () -> Unit,

    onFilterButtonClicked: () -> Unit,
    chapterGroupControl: (@Composable () -> Unit)?,
    onRefresh: () -> Unit,
    onSearch: (query: String, global: Boolean) -> Unit,

    // For cover dialog
    onCoverClicked: () -> Unit,

    // For top action menu
    onShareClicked: (() -> Unit)?,
    onDownloadActionClicked: ((DownloadAction) -> Unit)?,
    onEntryMerge: (() -> Unit)? = null,
    onEditCategoryClicked: (() -> Unit)?,
    onEditFetchIntervalClicked: (() -> Unit)?,
    onMigrateClicked: (() -> Unit)?,

    // For bottom action menu
    onMultiBookmarkClicked: (List<Chapter>, bookmarked: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<Chapter>, markAsRead: Boolean) -> Unit,
    onMarkPreviousAsReadClicked: (Chapter) -> Unit,
    onMultiDeleteClicked: (List<Chapter>) -> Unit,

    // For chapter swipe
    onChapterSwipe: (ChapterList.Item, LibraryPreferences.ChapterSwipeAction) -> Unit,

    // Chapter selection
) {
    val context = LocalContext.current
    val manga = state.manga
    val chapters = state.processedChapters
    val chapterById = remember(chapters) { chapters.associateBy { it.id } }
    val candidates = remember(chapters) { chapters.map { it.chapter } }
    val started = remember(state.chapters) { state.chapters.any { it.chapter.read || it.chapter.lastPageRead > 0 } }
    val useHistory = remember(started, candidates) { started && candidates.size > 1 && candidates.any { !it.read } }
    var lastReadId by remember(manga.id, candidates) { mutableStateOf<Long?>(null) }
    var resolving by remember(manga.id, candidates, useHistory) { mutableStateOf(useHistory) }
    LaunchedEffect(manga.id, candidates, useHistory) {
        if (!useHistory) return@LaunchedEffect
        lastReadId = try {
            DetailResume.latestVisibleChapter(Injekt.get<GetMangaHistory>().await(manga.id), chapterById.keys)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        resolving = false
    }
    val current = remember(candidates, lastReadId, manga.sortDescending()) {
        DetailResume.chapter(candidates, manga.sortDescending(), lastReadId)
    }
    val reread = current?.read == true
    val keepPosition = !reread || remember { Injekt.get<ReaderPreferences>().preserveReadingPosition().get() }
    var noticesReady by remember(manga.id) { mutableStateOf(false) }
    val store = remember { ReleaseStore() }
    val newIds by remember(manga.id) {
        store.noticeFlow(ReleaseMedium.MANGA).map { notices ->
            notices.filter { it.entryId == manga.id }.mapTo(mutableSetOf()) { it.itemId }
        }
            .onEach { noticesReady = true }
            .catch {
                noticesReady = true
                emit(mutableSetOf())
            }
    }.collectAsState(initial = emptySet())
    val readLabel = androidStringResource(R.string.detail_read)
    val offlineLabel = androidStringResource(R.string.detail_offline)
    val bookmarkLabel = androidStringResource(R.string.detail_bookmark)
    val dateText = rememberDetailDateFormatter()
    val parts = remember(chapters.map { it.chapter to it.isDownloaded }, newIds, manga.displayMode, dateText) {
        chapters.map { item ->
            val chapter = item.chapter
            val number = formatChapterNumber(chapter.chapterNumber).takeIf { chapter.chapterNumber >= 0 } ?: "—"
            DetailPart(
                id = item.id,
                number = number,
                title = if (manga.displayMode ==
                    Manga.CHAPTER_DISPLAY_NUMBER
                ) {
                    context.localized(MR.strings.display_mode_chapter, number)
                } else {
                    chapter.name
                },
                information = listOfNotNull(
                    if (chapter.read) {
                        readLabel
                    } else if (chapter.lastPageRead >
                        0
                    ) {
                        context.getString(R.string.detail_page, chapter.lastPageRead + 1)
                    } else {
                        dateText(chapter.dateUpload)
                    },
                    chapter.scanlator?.takeIf {
                        it.isNotBlank()
                    },
                    offlineLabel.takeIf { item.isDownloaded },
                    bookmarkLabel.takeIf { chapter.bookmark },
                ).joinToString(" · "),
                completed = chapter.read,
                bookmarked = chapter.bookmark,
                offline = item.isDownloaded,
                fresh = item.id in newIds && !chapter.read,
                sequence = chapter.chapterNumber.takeIf { it.isFinite() && it >= 0 },
                started = chapter.lastPageRead > 0 && !chapter.read,
            )
        }
    }
    val currentNumber = current?.chapterNumber?.takeIf { it >= 0 && it.isFinite() }?.let(::formatChapterNumber)
    val primary = when {
        current == null -> androidStringResource(R.string.detail_empty_parts)
        currentNumber != null -> androidStringResource(
            when {
                reread -> R.string.detail_reread
                started -> R.string.detail_resume_read
                else -> R.string.detail_start_read
            },
            currentNumber,
        )
        reread -> androidStringResource(R.string.detail_read_again)
        started -> stringResource(MR.strings.action_resume)
        else -> androidStringResource(R.string.detail_read_now)
    }
    val navigator = LocalNavigator.currentOrThrow
    val sourceSettings: (() -> Unit)? = {
        navigator.push(MangaSourcePreferencesScreen(state.source.id))
    }.takeIf { state.source is ConfigurableSource }
    val menu = buildList {
        if (state.trackingAvailable || state.hasLoggedInTrackers) {
            add(
                DetailAction(
                    androidStringResource(R.string.detail_tracking) +
                        if (state.trackingCount > 0) " · ${state.trackingCount}" else "",
                    TitleDetailsIcons.Checks,
                    onTrackingClicked,
                ),
            )
        }
        onWebViewClicked?.let {
            add(DetailAction(androidStringResource(R.string.detail_web), TitleDetailsIcons.Globe, it))
        }
        onWebViewLongClicked?.let {
            add(DetailAction(stringResource(MR.strings.action_copy_to_clipboard), TitleDetailsIcons.Share, it))
        }
        add(DetailAction(androidStringResource(R.string.detail_cover), TitleDetailsIcons.Info, onCoverClicked))
        repeatAction?.let { add(DetailAction(it.title, TitleDetailsIcons.Refresh, it.onClick)) }
        add(DetailAction(androidStringResource(R.string.detail_refresh), TitleDetailsIcons.Refresh, onRefresh))
        onEntryMerge?.let {
            add(DetailAction(androidStringResource(R.string.entry_merge_title), TitleDetailsIcons.Share, it))
        }
        onEditCategoryClicked?.let {
            add(DetailAction(stringResource(MR.strings.action_edit_categories), TitleDetailsIcons.Bookmark, it))
        }
        onEditFetchIntervalClicked?.let {
            add(DetailAction(androidStringResource(R.string.detail_update_interval), TitleDetailsIcons.Clock, it))
        }
        onMigrateClicked?.let {
            add(DetailAction(stringResource(MR.strings.action_migrate), TitleDetailsIcons.Globe, it))
        }
        sourceSettings?.let {
            add(DetailAction(stringResource(MR.strings.action_settings), TitleDetailsIcons.Filter, it))
        }
        add(
            DetailAction(androidStringResource(R.string.detail_search_title), TitleDetailsIcons.Search) {
                onSearch(manga.title, true)
            },
        )
        add(
            DetailAction(androidStringResource(R.string.detail_search_source), TitleDetailsIcons.Search) {
                onSearch(manga.title, false)
            },
        )
        addAll(DetailDownloadActions(true, onDownloadActionClicked))
    }
    TitleDetailsScreen(
        entryId = manga.id, manga = true, title = manga.title,
        kicker =
        androidStringResource(R.string.detail_manga) + " · " + detailStatus(manga.status),
        subtitle = state.source.getNameForMangaInfo(), artwork = manga, parts = parts, currentId = current?.id,
        primaryText = primary,
        primaryLoading = resolving || (state.isRefreshingData && current == null),
        primaryInformation = current?.let {
            val page = if (keepPosition) it.lastPageRead.coerceAtLeast(0) + 1 else 1L
            listOfNotNull(
                androidStringResource(R.string.detail_page, page),
                it.name.takeIf { name -> currentNumber == null && name.isNotBlank() },
            ).joinToString(" · ")
        }.orEmpty(),
        totalCount = state.chapters.size, completedCount = state.chapters.count { it.chapter.read },
        noticeLoading = !noticesReady,
        favorite = manga.favorite, refreshing = state.isRefreshingData,
        sourceAvailable = state.source !is StubMangaSource, hasFilters = state.filterActive,
        unfilteredPartCount = maxOf(state.chapters.size, state.availableScanlators.values.sum()),
        partControls = if (onDownloadChapter != null || chapterGroupControl != null) {
            {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (onDownloadChapter != null) EntryDownloadsSummary(state.downloadCounts, manga = true)
                    chapterGroupControl?.invoke()
                }
            }
        } else {
            null
        },
        filterKey = Triple(manga.chapterFlags, state.excludedScanlators, state.includedScanlators),
        modifier = Modifier.contentPrivacyRegion(PrivacyArea.DETAILS, manga).nsfwPrivacy(manga),
        snackbar = snackbarHostState,
        onBack = navigateUp,
        onContinue = { current?.let(onChapterClicked) },
        onLibrary = onAddToLibraryClicked,
        onCover = onCoverClicked, onFilter = onFilterButtonClicked, onRefresh = onRefresh,
        onShare = onShareClicked, onEditCategories = onEditCategoryClicked,
        onTracking = onTrackingClicked,
        showInformationAction = true,
        trackingSubject = it.lorelore.nyanime.tracking.TrackingSubject(
            it.lorelore.nyanime.tracking.TrackingMedium.MANGA,
            manga.source,
            manga.url,
        ),
        onSource = onWebViewClicked,
        onOpenPart = { id -> chapterById[id]?.let { onChapterClicked(it.chapter) } },
        follow = {
            ReleaseFollowAction(
                ReleaseMedium.MANGA,
                manga.id,
                manga.favorite ||
                    state.trackingCount > 0 ||
                    started,
                detailsStyle = true,
            )
        },
        details = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { information() }
        },
        actions = menu,
        partActions = { ids, clear ->
            val selected = chapters.filter { it.id in ids }
            val selectedChapters = selected.map { it.chapter }
            buildList {
                if (selected.isNotEmpty()) {
                    if (onDownloadChapter !=
                        null
                    ) {
                        add(
                            DetailAction(
                                androidStringResource(R.string.detail_download),
                                TitleDetailsIcons.Download,
                            ) {
                                clear()
                                onDownloadChapter(selected, ChapterDownloadAction.START)
                            },
                        )
                    }
                    add(
                        DetailAction(androidStringResource(R.string.detail_mark_read), TitleDetailsIcons.Checks) {
                            clear()
                            onMultiMarkAsReadClicked(selectedChapters, true)
                        },
                    )
                    add(
                        DetailAction(androidStringResource(R.string.detail_bookmark), TitleDetailsIcons.Bookmark) {
                            clear()
                            onMultiBookmarkClicked(selectedChapters, true)
                        },
                    )
                    add(
                        DetailAction(stringResource(MR.strings.action_mark_as_unread), TitleDetailsIcons.Refresh) {
                            clear()
                            onMultiMarkAsReadClicked(selectedChapters, false)
                        },
                    )
                    add(
                        DetailAction(stringResource(MR.strings.action_remove_bookmark), TitleDetailsIcons.Bookmark) {
                            clear()
                            onMultiBookmarkClicked(selectedChapters, false)
                        },
                    )
                    if (selected.any {
                            it.isDownloaded
                        }
                    ) {
                        add(
                            DetailAction(stringResource(MR.strings.action_delete), TitleDetailsIcons.Trash) {
                                clear()
                                onMultiDeleteClicked(selectedChapters)
                            },
                        )
                    }
                    if (selected.size == 1) {
                        val chapter = selected.single().chapter
                        add(
                            DetailAction(
                                androidStringResource(R.string.detail_previous_read),
                                TitleDetailsIcons.Checks,
                            ) {
                                clear()
                                onMarkPreviousAsReadClicked(chapter)
                            },
                        )
                        if (onShareClicked !=
                            null
                        ) {
                            add(
                                DetailAction(stringResource(MR.strings.action_share), TitleDetailsIcons.Share) {
                                    ContentShareDialog.show(
                                        context,
                                        ContentLink(
                                            medium = SharedMedium.MANGA,
                                            sourceId = manga.source,
                                            sourceName = state.source.name,
                                            entryUrl = manga.url,
                                            title = manga.title,
                                            itemUrl = chapter.url,
                                            itemTitle = chapter.name,
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        },
        download = { id ->
            chapterById[id]?.let { item ->
                onDownloadChapter?.let { onDownload ->
                    ChapterDownloadIndicator(
                        detailsStyle = true,
                        enabled = true,
                        downloadStateProvider = {
                            item.downloadState
                        },
                        downloadProgressProvider = { item.downloadProgress },
                        download = item.download,
                        onClick = { onDownload(listOf(item), it) },
                    )
                }
            }
        },
        swipe = { part, content ->
            val item = chapterById[part.id]
            if (item == null) {
                content()
            } else {
                SwipeableActionsBox(
                    startActions = listOfNotNull(
                        getSwipeAction(
                            chapterSwipeStartAction,
                            item.chapter.read,
                            item.chapter.bookmark,
                            item.downloadState,
                            MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            onChapterSwipe(item, chapterSwipeStartAction)
                        },
                    ),
                    endActions = listOfNotNull(
                        getSwipeAction(
                            chapterSwipeEndAction,
                            item.chapter.read,
                            item.chapter.bookmark,
                            item.downloadState,
                            MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            onChapterSwipe(item, chapterSwipeEndAction)
                        },
                    ),
                    swipeThreshold = 56.dp,
                    backgroundUntilSwipeThreshold = MaterialTheme.colorScheme.background,
                ) { content() }
            }
        },
    )
}
