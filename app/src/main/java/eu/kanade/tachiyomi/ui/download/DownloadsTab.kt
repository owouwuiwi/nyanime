// Modified by the Nyanime contributors for the Nyanime download queue and media selector.
package eu.kanade.tachiyomi.ui.download

import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.components.MediaSelector
import eu.kanade.presentation.components.NestedMenuItem
import eu.kanade.presentation.more.settings.widget.UltraQueueContent
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.LocalTabNavigator
import eu.kanade.presentation.navigation.TabOptions
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.theme.LocalNyanimeStyle
import eu.kanade.presentation.theme.nyanimePageBackdrop
import eu.kanade.presentation.util.Screen
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import eu.kanade.tachiyomi.ui.storage.StorageTab
import it.lorelore.nyanime.navigation.FloatingNavigationItem
import it.lorelore.nyanime.novel.ui.NovelDownloadsQueueContent
import it.lorelore.nyanime.presentation.design.components.CenteredActivityIndicator
import it.lorelore.nyanime.presentation.main.MediaSelectorPalette
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import androidx.compose.ui.res.stringResource as androidStringResource

data object DownloadsTab : Tab {
    override val options: TabOptions
        @Composable
        get() {
            val active = LocalTabNavigator.current.current.key == key
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_history_enter)
            return TabOptions(
                index = 6u,
                title = androidStringResource(R.string.download_hub_title),
                icon = rememberAnimatedVectorPainter(image, active),
            )
        }

    @Composable
    override fun Content() = DownloadsHub(initialPage = 0)
}

internal class DownloadQueueRoute(private val initialPage: Int) : Screen() {
    @Composable
    override fun Content() = DownloadsHub(initialPage)
}

@Composable
private fun DownloadsHub(initialPage: Int) {
    val navigator = LocalNavigator.currentOrThrow
    val scope = rememberCoroutineScope()
    val modern = LocalNyanimeStyle.current
    val animate = appMotionEnabled()
    val animeManager = remember { Injekt.get<AnimeDownloadManager>() }
    val mangaManager = remember { Injekt.get<MangaDownloadManager>() }
    val anime by animeManager.queueState.collectAsStateWithLifecycle()
    val manga by mangaManager.queueState.collectAsStateWithLifecycle()
    val animeReady by produceState(false, animeManager) {
        animeManager.awaitReady()
        value = true
    }
    val mangaReady by produceState(false, mangaManager) {
        mangaManager.awaitReady()
        value = true
    }
    val animeQueue = remember(anime) { anime.map { DownloadQueueEntry.Video(it) } }
    val mangaQueue = remember(manga) { manga.map { DownloadQueueEntry.Chapter(it) } }
    val pager = rememberPagerState(initialPage = initialPage) { 4 }

    Scaffold(
        topBar = { scrollBehavior ->
            AppBar(
                title = androidStringResource(R.string.download_hub_title),
                navigateUp = navigator::pop,
                scrollBehavior = scrollBehavior,
                actions = {
                    val storage = AppBar.Action(
                        title = androidStringResource(R.string.download_hub_storage),
                        icon = Icons.Outlined.FolderOpen,
                        onClick = { navigator.push(StorageTab) },
                    )
                    when (pager.currentPage) {
                        0 -> DownloadQueueActions(
                            animeQueue,
                            stringResource(AYMR.strings.action_order_by_episode_number),
                            storage,
                            onSort = { sorted ->
                                animeManager.reorderQueue(sorted.map(DownloadQueueEntry.Video::download))
                            },
                            onCancel = { selected ->
                                animeManager.cancelQueuedDownloads(selected.map(DownloadQueueEntry.Video::download))
                            },
                        )
                        1 -> DownloadQueueActions(
                            mangaQueue,
                            stringResource(MR.strings.action_order_by_chapter_number),
                            storage,
                            onSort = { sorted ->
                                mangaManager.reorderQueue(sorted.map(DownloadQueueEntry.Chapter::download))
                            },
                            onCancel = { selected ->
                                mangaManager.cancelQueuedDownloads(selected.map(DownloadQueueEntry.Chapter::download))
                            },
                        )
                        else -> AppBarActions(persistentListOf(storage))
                    }
                },
            )
        },
    ) { contentPadding ->
        val direction = LocalLayoutDirection.current
        Column(
            Modifier.fillMaxSize().nyanimePageBackdrop().padding(
                top = contentPadding.calculateTopPadding(),
                start = contentPadding.calculateStartPadding(direction),
                end = contentPadding.calculateEndPadding(direction),
            ),
        ) {
            DownloadMediaTabs(pager.targetPage, anime.size, manga.size, modern) {
                scope.launch {
                    if (animate) pager.animateScrollToPage(it) else pager.scrollToPage(it)
                }
            }
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) { page ->
                val bottom = contentPadding.calculateBottomPadding()
                when (page) {
                    0 -> {
                        if (!animeReady) {
                            DownloadQueueLoading()
                            return@HorizontalPager
                        }
                        val running by animeManager.queueScheduled.collectAsStateWithLifecycle(initialValue = false)
                        val paused by animeManager.manuallyPaused.collectAsStateWithLifecycle(initialValue = false)
                        StandardDownloadQueue(
                            animeQueue,
                            running && !paused,
                            onStart = { animeManager.startDownloads() },
                            onPause = animeManager::pauseDownloads,
                            onReorder = { ordered ->
                                animeManager.reorderQueue(ordered.map(DownloadQueueEntry.Video::download))
                            },
                            onCancel = { cancelled ->
                                animeManager.cancelQueuedDownloads(cancelled.map(DownloadQueueEntry.Video::download))
                            },
                            onRetry = { animeManager.retryDownload(it) },
                            contentPadding = PaddingValues(bottom = bottom),
                        )
                    }
                    1 -> {
                        if (!mangaReady) {
                            DownloadQueueLoading()
                            return@HorizontalPager
                        }
                        val running by mangaManager.queueScheduled.collectAsStateWithLifecycle(initialValue = false)
                        val paused by mangaManager.manuallyPaused.collectAsStateWithLifecycle(initialValue = false)
                        StandardDownloadQueue(
                            mangaQueue,
                            running && !paused,
                            onStart = { mangaManager.startDownloads() },
                            onPause = mangaManager::pauseDownloads,
                            onReorder = { ordered ->
                                mangaManager.reorderQueue(ordered.map(DownloadQueueEntry.Chapter::download))
                            },
                            onCancel = { cancelled ->
                                mangaManager.cancelQueuedDownloads(cancelled.map(DownloadQueueEntry.Chapter::download))
                            },
                            onRetry = { mangaManager.retryDownload(it) },
                            contentPadding = PaddingValues(bottom = bottom),
                        )
                    }
                    2 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        UltraQueueContent(
                            modifier = Modifier.widthIn(max = DownloadQueueMaxWidth).padding(bottom = bottom),
                            inDownloadHub = true,
                        )
                    }
                    3 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.widthIn(max = DownloadQueueMaxWidth)) {
                            NovelDownloadsQueueContent(PaddingValues(top = 12.dp, bottom = bottom + 20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DownloadQueueLoading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CenteredActivityIndicator(Modifier.widthIn(max = 240.dp).fillMaxWidth())
    }
}

@Composable
private fun DownloadMediaTabs(
    selected: Int,
    animeCount: Int,
    mangaCount: Int,
    modern: Boolean,
    onSelect: (Int) -> Unit,
) {
    val names = listOf(
        stringResource(AYMR.strings.label_anime),
        stringResource(AYMR.strings.label_manga),
        androidStringResource(R.string.download_hub_ultra),
        androidStringResource(R.string.novel_library),
    )
    val counts = listOf(animeCount, mangaCount, 0, 0)
    val labels = names.zip(counts).map { (name, count) ->
        if (count > 0) androidStringResource(R.string.download_hub_media_count, name, count) else name
    }
    if (modern) {
        val tints =
            listOf(
                MediaSelectorPalette.anime,
                MediaSelectorPalette.manga,
                MediaSelectorPalette.all,
                MediaSelectorPalette.novel,
            )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            MediaSelector(
                items = labels.mapIndexed { index, label ->
                    FloatingNavigationItem(
                        label = label,
                        testTag = "download_medium_$index",
                        tint = tints[index],
                        onClick = { onSelect(index) },
                    )
                },
                selectedIndex = selected,
                modifier = Modifier.widthIn(max = 560.dp).padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
    } else {
        PrimaryScrollableTabRow(selectedTabIndex = selected) {
            labels.forEachIndexed { index, label ->
                Tab(selected = selected == index, onClick = { onSelect(index) }, text = { Text(label) })
            }
        }
    }
}

@Composable
private fun <T : DownloadQueueEntry> DownloadQueueActions(
    queue: List<T>,
    numberLabel: String,
    storage: AppBar.Action,
    onSort: (List<T>) -> Unit,
    onCancel: (List<T>) -> Unit,
) {
    var sorting by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<DownloadCancellation?>(null) }
    if (queue.size > 1) {
        val sort = stringResource(MR.strings.action_sort)
        Box {
            IconButton(onClick = { sorting = true }) { Icon(Icons.AutoMirrored.Outlined.Sort, sort) }
            DropdownMenu(expanded = sorting, onDismissRequest = { sorting = false }) {
                NestedMenuItem(
                    text = { Text(stringResource(MR.strings.action_order_by_upload_date)) },
                    children = { close ->
                        DropdownMenuItem(
                            text = { Text(stringResource(MR.strings.action_newest)) },
                            onClick = {
                                onSort(queue.sortedByDescending(DownloadQueueEntry::date))
                                close()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(MR.strings.action_oldest)) },
                            onClick = {
                                onSort(queue.sortedBy(DownloadQueueEntry::date))
                                close()
                            },
                        )
                    },
                )
                NestedMenuItem(
                    text = { Text(numberLabel) },
                    children = { close ->
                        DropdownMenuItem(
                            text = { Text(stringResource(MR.strings.action_asc)) },
                            onClick = {
                                onSort(queue.sortedBy(DownloadQueueEntry::number))
                                close()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(MR.strings.action_desc)) },
                            onClick = {
                                onSort(queue.sortedByDescending(DownloadQueueEntry::number))
                                close()
                            },
                        )
                    },
                )
            }
        }
    }
    val cancelLabel = stringResource(MR.strings.action_cancel_all)
    AppBarActions(
        if (queue.isEmpty()) {
            persistentListOf(storage)
        } else {
            persistentListOf(
                storage,
                AppBar.OverflowAction(title = cancelLabel, onClick = { pending = DownloadCancellation.all(queue) }),
            )
        },
    )
    DownloadQueueCancelDialog(pending, queue, onDismiss = { pending = null }, onCancel = onCancel)
}
