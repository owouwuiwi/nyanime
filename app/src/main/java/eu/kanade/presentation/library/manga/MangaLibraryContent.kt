// Modified for Nyanime.
package eu.kanade.presentation.library.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalLayoutDirection
import eu.kanade.core.preference.PreferenceMutableState
import eu.kanade.presentation.library.components.LibraryTabs
import eu.kanade.presentation.theme.LocalNyanimeStyle
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryItem
import it.lorelore.nyanime.presentation.library.LibraryFilterEmpty
import it.lorelore.nyanime.presentation.library.LibraryQuickFilter
import it.lorelore.nyanime.presentation.library.LibraryQuickFilters
import it.lorelore.nyanime.presentation.library.LibraryRecovery
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.manga.LibraryManga
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.presentation.core.components.material.PullRefresh
import kotlin.time.Duration.Companion.seconds

@Composable
fun MangaLibraryContent(
    categories: List<Category>,
    searchQuery: String?,
    selection: List<LibraryManga>,
    contentPadding: PaddingValues,
    currentPage: () -> Int,
    hasActiveFilters: Boolean,
    showPageTabs: Boolean,
    onChangeCurrentPage: (Int) -> Unit,
    onMangaClicked: (Long) -> Unit,
    onContinueReadingClicked: ((LibraryManga) -> Unit)?,
    onShelfContinueReading: (LibraryManga) -> Unit,
    onShelfDownload: (LibraryManga) -> Unit,
    onShelfMarkRead: (LibraryManga, Boolean) -> Unit,
    onShelfChangeCategory: (LibraryManga) -> Unit,
    onShelfRemove: (LibraryManga) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenFilter: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenRandomEntry: () -> Unit,
    onToggleSelection: (LibraryManga) -> Unit,
    onToggleRangeSelection: (LibraryManga) -> Unit,
    onRefresh: (Category?) -> Boolean,
    onGlobalSearchClicked: () -> Unit,
    getNumberOfMangaForCategory: (Category) -> Int?,
    getDisplayMode: (Int) -> PreferenceMutableState<LibraryDisplayMode>,
    getColumnsForOrientation: (Boolean) -> PreferenceMutableState<Int>,
    getLibraryForPage: (Int) -> List<MangaLibraryItem>,
) {
    var quickFilter by rememberSaveable { mutableStateOf(LibraryQuickFilter.ALL) }
    val modern = LocalNyanimeStyle.current
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .padding(
                top = contentPadding.calculateTopPadding(),
                start = contentPadding.calculateStartPadding(LocalLayoutDirection.current),
                end = contentPadding.calculateEndPadding(LocalLayoutDirection.current),
            )
            .fillMaxSize()
            .then(
                if (modern) {
                    Modifier.background(Brush.verticalGradient(listOf(colors.surface, colors.surfaceContainerLowest)))
                } else {
                    Modifier
                },
            ),
    ) {
        val coercedCurrentPage = remember { currentPage().coerceAtMost(categories.lastIndex) }
        val pagerState = rememberPagerState(coercedCurrentPage) { categories.size }

        val scope = rememberCoroutineScope()
        var isRefreshing by remember(pagerState.currentPage) { mutableStateOf(false) }

        val showModernControls = modern && selection.isEmpty() && searchQuery == null
        if (showModernControls || (!modern && showPageTabs && categories.size > 1)) {
            LaunchedEffect(categories) {
                if (categories.size <= pagerState.currentPage) {
                    pagerState.scrollToPage(categories.size - 1)
                }
            }
            LibraryTabs(
                categories = categories,
                pagerState = pagerState,
                getNumberOfItemsForCategory = getNumberOfMangaForCategory,
                hasActiveFilters = hasActiveFilters,
                onSearch = onOpenSearch,
                onFilter = onOpenFilter,
                onUpdates = onOpenUpdates,
                onRefreshCategory = { onRefresh(categories[pagerState.currentPage]) },
                onRefreshLibrary = { onRefresh(null) },
                onOpenRandomEntry = onOpenRandomEntry,
            ) { scope.launch { pagerState.animateScrollToPage(it) } }
        }

        val showQuickFilters = modern && selection.isEmpty()
        if (showQuickFilters) LibraryQuickFilters(quickFilter) { quickFilter = it }
        val filtering = showQuickFilters && quickFilter != LibraryQuickFilter.ALL

        val notSelectionMode = selection.isEmpty()
        val onClickManga = { manga: LibraryManga ->
            if (notSelectionMode) {
                onMangaClicked(manga.manga.id)
            } else {
                onToggleSelection(manga)
            }
        }

        PullRefresh(
            refreshing = isRefreshing,
            onRefresh = {
                val started = onRefresh(categories[currentPage()])
                if (!started) return@PullRefresh
                scope.launch {
                    // Fake refresh status but hide it after a second as it's a long running task
                    isRefreshing = true
                    delay(1.seconds)
                    isRefreshing = false
                }
            },
            enabled = notSelectionMode,
        ) {
            MangaLibraryPager(
                state = pagerState,
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                hasActiveFilters = hasActiveFilters || filtering,
                selectedManga = selection,
                searchQuery = searchQuery,
                onGlobalSearchClicked = onGlobalSearchClicked,
                getDisplayMode = getDisplayMode,
                getColumnsForOrientation = getColumnsForOrientation,
                getLibraryForPage = { page ->
                    val rows = getLibraryForPage(page)
                    if (!filtering) {
                        rows
                    } else {
                        rows.filter { row ->
                            val entry = row.libraryManga
                            quickFilter.includes(
                                entry.unreadCount,
                                entry.readCount,
                                entry.lastRead,
                                row.shelfStatus.newReleaseCount,
                            )
                        }
                    }
                },
                onClickManga = onClickManga,
                onLongClickManga = onToggleRangeSelection,
                onClickContinueReading = onContinueReadingClicked,
                onShelfContinueReading = onShelfContinueReading,
                onShelfDownload = onShelfDownload,
                onShelfMarkRead = onShelfMarkRead,
                onShelfUpdate = { onRefresh(categories[pagerState.currentPage]) },
                onShelfChangeCategory = onShelfChangeCategory,
                onShelfSelect = onToggleSelection,
                onShelfRemove = onShelfRemove,
                emptyQuickFilter = if (filtering) {
                    {
                        LibraryFilterEmpty(
                            quickFilter = quickFilter,
                            recovery = LibraryRecovery.QUICK_FILTER,
                            onReset = { quickFilter = LibraryQuickFilter.ALL },
                        )
                    }
                } else {
                    null
                },
            )
        }

        LaunchedEffect(pagerState.currentPage) {
            onChangeCurrentPage(pagerState.currentPage)
        }
    }
}
