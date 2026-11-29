package eu.kanade.presentation.library.manga

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.library.components.GlobalSearchItem
import eu.kanade.presentation.library.components.LibraryShelfActionsSheet
import eu.kanade.presentation.library.components.LibraryShelfItem
import eu.kanade.presentation.library.components.LibraryShelfPosition
import eu.kanade.presentation.library.components.LibraryShelfSectionHeader
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.util.animateItemFastScroll
import eu.kanade.tachiyomi.ui.library.acknowledgeShelfNotices
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import tachiyomi.domain.entries.manga.model.MangaCover
import tachiyomi.domain.library.manga.LibraryManga
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.util.plus
import tachiyomi.source.local.entries.manga.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
internal fun MangaLibraryShelf(
    items: List<MangaLibraryItem>,
    contentPadding: PaddingValues,
    selection: List<LibraryManga>,
    onClick: (LibraryManga) -> Unit,
    onContinue: (LibraryManga) -> Unit,
    onDownload: (LibraryManga) -> Unit,
    onMarkRead: (LibraryManga, Boolean) -> Unit,
    onUpdate: () -> Unit,
    onChangeCategory: (LibraryManga) -> Unit,
    onSelect: (LibraryManga) -> Unit,
    onRemove: (LibraryManga) -> Unit,
    searchQuery: String?,
    onGlobalSearchClicked: () -> Unit,
) {
    var menuItem by remember { mutableStateOf<MangaLibraryItem?>(null) }
    var downloading by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val motion = appMotionEnabled()
    val haptic = LocalHapticFeedback.current
    val viewedNotices = remember { Injekt.get<UiPreferences>().viewedLibraryShelfNotices() }
    fun open(item: MangaLibraryItem) {
        acknowledgeShelfNotices(viewedNotices, item.shelfStatus)
        onClick(item.libraryManga)
    }
    fun continueReading(item: MangaLibraryItem) {
        acknowledgeShelfNotices(viewedNotices, item.shelfStatus)
        onContinue(item.libraryManga)
    }
    val (newsItems, shelfItems) = remember(items) { items.partition { it.shelfStatus.newReleaseCount > 0 } }
    val selectedIds = remember(selection) { selection.mapTo(hashSetOf()) { it.id } }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(60_000L - (System.currentTimeMillis() % 60_000L))
            now = System.currentTimeMillis()
        }
    }

    fun LazyListScope.shelfRows(group: List<MangaLibraryItem>) {
        itemsIndexed(
            items = group,
            key = { _, item -> "manga_entry_${item.libraryManga.id}" },
            contentType = { _, _ -> "manga_library_shelf_item" },
        ) { index, item ->
            MangaShelfRow(
                modifier = Modifier.then(if (motion) Modifier.animateItemFastScroll() else Modifier),
                item = item,
                index = index,
                groupSize = group.size,
                selected = item.libraryManga.id in selectedIds,
                downloading = item.libraryManga.id in downloading,
                now = if (item.shelfStatus.nextReleaseAt != null) now else 0L,
                onClick = { open(item) },
                onContinue = { continueReading(item) },
                onDownload = { libraryManga ->
                    downloading = downloading + libraryManga.id
                    onDownload(libraryManga)
                },
                onLongClick = { selectedItem, libraryManga ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    when {
                        !selection.isEmpty() -> onSelect(libraryManga)
                        selectedItem.linkedGroup != null -> open(selectedItem)
                        else -> menuItem = selectedItem
                    }
                },
            )
        }
    }

    FastScrollLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding + PaddingValues(horizontal = 12.dp, vertical = 7.dp),
    ) {
        if (!searchQuery.isNullOrEmpty()) {
            item(key = "global_search") {
                GlobalSearchItem(
                    modifier = Modifier.fillMaxWidth(),
                    searchQuery = searchQuery,
                    onClick = onGlobalSearchClicked,
                )
            }
        }
        if (newsItems.isNotEmpty()) {
            item(key = "manga_news_header", contentType = "library_shelf_header") {
                LibraryShelfSectionHeader(
                    title = stringResource(eu.kanade.tachiyomi.R.string.library_shelf_news),
                    count = newsItems.size,
                    isNews = true,
                )
            }
        }
        shelfRows(newsItems)
        if (newsItems.isNotEmpty() && shelfItems.isNotEmpty()) {
            item(key = "manga_shelf_header", contentType = "library_shelf_header") {
                LibraryShelfSectionHeader(
                    title = stringResource(eu.kanade.tachiyomi.R.string.library_shelf_collection),
                    count = shelfItems.size,
                    isNews = false,
                )
            }
        }
        shelfRows(shelfItems)
    }

    LaunchedEffect(downloading) {
        if (downloading.isNotEmpty()) {
            delay(1_200)
            downloading = emptySet()
        }
    }

    menuItem?.let { item ->
        val libraryManga = item.libraryManga
        LibraryShelfActionsSheet(
            title = libraryManga.manga.title,
            coverData = MangaCover(
                mangaId = libraryManga.id,
                sourceId = libraryManga.manga.source,
                isMangaFavorite = libraryManga.manga.favorite,
                url = libraryManga.manga.thumbnailUrl,
                lastModified = libraryManga.manga.coverLastModified,
            ),
            isAnime = false,
            hasUnviewed = libraryManga.unreadCount > 0,
            onDismiss = { menuItem = null },
            onOpen = { open(item) },
            onContinue = { continueReading(item) }.takeIf { libraryManga.unreadCount > 0 },
            onMarkViewed = { onMarkRead(libraryManga, true) },
            onMarkUnviewed = { onMarkRead(libraryManga, false) },
            onUpdate = onUpdate,
            onChangeCategory = { onChangeCategory(libraryManga) },
            onSelect = { onSelect(libraryManga) },
            onRemove = { onRemove(libraryManga) },
        )
    }
}

@Composable
private fun MangaShelfRow(
    modifier: Modifier,
    item: MangaLibraryItem,
    index: Int,
    groupSize: Int,
    selected: Boolean,
    downloading: Boolean,
    now: Long,
    onClick: (LibraryManga) -> Unit,
    onContinue: (LibraryManga) -> Unit,
    onDownload: (LibraryManga) -> Unit,
    onLongClick: (MangaLibraryItem, LibraryManga) -> Unit,
) {
    val libraryManga = item.libraryManga
    val position = when {
        groupSize == 1 -> LibraryShelfPosition.Only
        index == 0 -> LibraryShelfPosition.First
        index == groupSize - 1 -> LibraryShelfPosition.Last
        else -> LibraryShelfPosition.Middle
    }
    LibraryShelfItem(
        modifier = modifier
            .padding(vertical = 1.dp)
            .fillMaxWidth(),
        title = libraryManga.manga.title,
        coverData = MangaCover(
            mangaId = libraryManga.id,
            sourceId = libraryManga.manga.source,
            isMangaFavorite = libraryManga.manga.favorite,
            url = libraryManga.manga.thumbnailUrl,
            lastModified = libraryManga.manga.coverLastModified,
        ),
        status = item.shelfStatus,
        progressText = stringResource(
            eu.kanade.tachiyomi.R.string.library_shelf_chapter_progress,
            libraryManga.readCount,
            libraryManga.totalChapters,
        ),
        progressFraction = libraryManga.totalChapters.takeIf { it > 0 }?.let { libraryManga.readCount.toFloat() / it },
        unviewedCount = libraryManga.unreadCount,
        downloadCount = item.downloadCount,
        isAnime = false,
        isLocal = libraryManga.manga.isLocal(),
        selected = selected,
        now = now,
        downloading = downloading,
        position = position,
        onClick = { onClick(libraryManga) },
        onLongClick = { onLongClick(item, libraryManga) },
        onContinue = { onContinue(libraryManga) }.takeIf { libraryManga.unreadCount > 0 && item.linkedGroup == null },
        onDownload = { onDownload(libraryManga) }.takeIf { libraryManga.unreadCount > 0 && item.linkedGroup == null },
        contentLabels = libraryManga.manga.genre,
    )
}
