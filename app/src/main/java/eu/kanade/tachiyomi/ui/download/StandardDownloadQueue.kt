package eu.kanade.tachiyomi.ui.download

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.entries.components.ItemCover
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.privacy.nsfwPrivacy
import eu.kanade.presentation.theme.LocalNyanimeStyle
import eu.kanade.presentation.theme.NyanimeFloatingSurface
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.download.transfer.TransferPhase
import eu.kanade.tachiyomi.data.download.transfer.TransferRuntime
import eu.kanade.tachiyomi.data.download.transfer.TransferSnapshot
import eu.kanade.tachiyomi.data.download.transfer.label
import it.lorelore.nyanime.presentation.design.components.ActivityIndicator
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource as mokoStringResource

internal val DownloadQueueMaxWidth = 720.dp

@Composable
internal fun <T : DownloadQueueEntry> StandardDownloadQueue(
    entries: List<T>,
    running: Boolean,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onReorder: (List<T>) -> Unit,
    onCancel: (List<T>) -> Unit,
    onRetry: (Long) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    if (entries.isEmpty()) {
        DownloadQueueEmpty(
            stringResource(R.string.download_hub_empty),
            stringResource(R.string.download_hub_empty_hint),
            modifier.padding(contentPadding),
        )
        return
    }
    val navigator = LocalNavigator.currentOrThrow
    val animate = appMotionEnabled()
    var draft by remember { mutableStateOf<List<TransferRuntime>?>(null) }
    val titleCounts = remember(entries) { entries.groupingBy(DownloadQueueEntry::titleId).eachCount() }
    // A map keyed by ID compares equal across pure reorders. Key the projection on the list.
    val visibleEntries = remember(entries, draft) { downloadOrder(entries, draft) }
    val liveQueue by rememberUpdatedState(entries)
    val lazyListState = rememberLazyListState()
    val listPadding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = 8.dp,
        bottom = contentPadding.calculateBottomPadding() + 20.dp,
    )
    val reorderState = rememberReorderableLazyListState(lazyListState, listPadding) { from, to ->
        val fromId = from.key as? Long ?: return@rememberReorderableLazyListState
        val toId = to.key as? Long ?: return@rememberReorderableLazyListState
        val current = downloadOrder(liveQueue, draft)
        val start = current.indexOfFirst { it.id == fromId }
        val end = current.indexOfFirst { it.id == toId }
        if (start >= 0 && end >= 0 && start != end) {
            val next = current.map(DownloadQueueEntry::runtime).toMutableList()
            next.add(end, next.removeAt(start))
            draft = next
        }
    }
    var pending by remember { mutableStateOf<DownloadCancellation?>(null) }
    DownloadQueueCancelDialog(pending, entries, onDismiss = { pending = null }, onCancel = onCancel)
    Box(
        modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = DownloadQueueMaxWidth).fillMaxWidth()) {
            QueueOverview(
                count = entries.size,
                running = running,
                onToggle = if (running) onPause else onStart,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                state = lazyListState,
                contentPadding = listPadding,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(visibleEntries, key = DownloadQueueEntry::id) { entry ->
                    ReorderableItem(reorderState, entry.id) {
                        DownloadQueueRow(
                            entry = entry,
                            onOpen = { navigator.push(entry.details()) },
                            onRetry = { onRetry(entry.id) },
                            canReorder = entries.size > 1,
                            multipleForTitle = titleCounts.getValue(entry.titleId) > 1,
                            onMove = { moveTitle, toStart ->
                                val (selected, remaining) = entries.partition {
                                    if (moveTitle) it.titleId == entry.titleId else it.id == entry.id
                                }
                                onReorder(if (toStart) selected + remaining else remaining + selected)
                            },
                            onCancel = { pending = DownloadCancellation.item(entry) },
                            onCancelTitle = { pending = DownloadCancellation.title(entries, entry) },
                            dragHandle = if (entries.size > 1) {
                                Modifier.draggableHandle(
                                    onDragStopped = {
                                        val order = downloadOrder(liveQueue, draft)
                                        draft = null
                                        if (order != liveQueue) onReorder(order)
                                    },
                                )
                            } else {
                                null
                            },
                            modifier = if (animate) Modifier.animateItem() else Modifier,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueOverview(count: Int, running: Boolean, onToggle: () -> Unit, modifier: Modifier) {
    DownloadQueueCard(modifier, highlighted = true) {
        val label = pluralStringResource(R.plurals.download_hub_count, count, count)
        val action: @Composable (Modifier) -> Unit = { bounds ->
            Button(onClick = onToggle, modifier = bounds) {
                Icon(if (running) Icons.Outlined.Pause else Icons.Filled.PlayArrow, contentDescription = null)
                Text(
                    mokoStringResource(if (running) MR.strings.action_pause else MR.strings.action_resume),
                    Modifier.padding(start = 4.dp),
                )
            }
        }
        val bounds = Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
        if (LocalDensity.current.fontScale > 1.3f || LocalConfiguration.current.screenWidthDp < 340) {
            Column(bounds, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                action(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                bounds,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                action(Modifier)
            }
        }
    }
}

@Composable
internal fun DownloadQueueCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    if (highlighted && LocalNyanimeStyle.current) {
        NyanimeFloatingSurface(modifier.fillMaxWidth(), shape, content)
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Box(content = content)
        }
    }
}

@Composable
internal fun DownloadQueueEmpty(title: String, hint: String, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        DownloadQueueCard(Modifier.widthIn(max = 360.dp), highlighted = true) {
            Column(
                Modifier.fillMaxWidth().padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    Icons.Outlined.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
                Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(hint, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun DownloadQueueRow(
    entry: DownloadQueueEntry,
    onOpen: () -> Unit,
    onRetry: () -> Unit,
    canReorder: Boolean,
    multipleForTitle: Boolean,
    onMove: (wholeTitle: Boolean, toStart: Boolean) -> Unit,
    onCancel: () -> Unit,
    onCancelTitle: () -> Unit,
    dragHandle: Modifier?,
    modifier: Modifier,
) {
    val snapshot = entry.runtime.state.collectAsStateWithLifecycle()
    val phase by remember(snapshot) { derivedStateOf { snapshot.value.phase } }
    val failed = phase == TransferPhase.FAILED
    DownloadQueueCard(
        modifier.nsfwPrivacy(entry.cover, entry.contentLabels).testTag("download_queue_item_${entry.id}"),
        highlighted = phase == TransferPhase.TRANSFERRING,
    ) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).clickable(
                        onClickLabel = stringResource(R.string.download_hub_open_details),
                        role = Role.Button,
                        onClick = onOpen,
                    ).padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ItemCover.Book(entry.cover, Modifier.width(42.dp), crossfade = false)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            entry.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            entry.part,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            entry.source,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (failed) {
                    IconButton(onClick = onRetry) {
                        Icon(Icons.Outlined.Refresh, mokoStringResource(MR.strings.action_retry))
                    }
                }
                QueueRowMenu(
                    canReorder = canReorder,
                    multipleForTitle = multipleForTitle,
                    onMove = onMove,
                    onCancel = onCancel,
                    onCancelTitle = onCancelTitle,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) { QueueProgress(entry, snapshot) }
                if (dragHandle != null) {
                    Box(dragHandle.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Outlined.DragHandle,
                            contentDescription = stringResource(R.string.download_hub_reorder),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueProgress(entry: DownloadQueueEntry, snapshot: State<TransferSnapshot>) {
    val context = LocalContext.current
    val transfer = snapshot.value
    val phase = transfer.phase
    var pageLabel: String? = null
    val rawPercent = when (entry) {
        is DownloadQueueEntry.Video -> {
            if (transfer.total > 0) {
                (100.0 * transfer.bytes / transfer.total).toInt()
            } else {
                val progress by entry.download.progressFlow.collectAsStateWithLifecycle()
                progress.takeIf { it > 0 }
            }
        }
        is DownloadQueueEntry.Chapter -> {
            val download = entry.download
            val progress = if (phase == TransferPhase.PREPARING || phase == TransferPhase.TRANSFERRING) {
                download.progressFlow.collectAsStateWithLifecycle(initialValue = download.progress).value
            } else {
                download.progress
            }
            val pageCount = download.pages?.size ?: 0
            if (pageCount > 0) {
                pageLabel = stringResource(R.string.download_hub_pages, download.downloadedImages, pageCount)
                progress
            } else {
                null
            }
        }
    }
    val percent = when (phase) {
        TransferPhase.COMPLETE -> 100
        TransferPhase.PROCESSING, TransferPhase.SAVING -> null
        else -> rawPercent?.coerceIn(0, 99)
    }
    val phaseLabel = when (phase) {
        TransferPhase.QUEUED -> stringResource(R.string.download_hub_queued)
        TransferPhase.TRANSFERRING -> stringResource(R.string.download_hub_in_progress)
        TransferPhase.COMPLETE -> stringResource(R.string.download_hub_complete)
        else -> transfer.label(context, stringResource(R.string.download_hub_waiting))
    }
    val statusColor = if (phase == TransferPhase.FAILED) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }
    val metrics = buildList {
        pageLabel?.let(::add)
        if (transfer.bytes > 0 || transfer.total > 0) {
            val received = Formatter.formatShortFileSize(context, transfer.bytes)
            add(
                if (transfer.total > 0) {
                    stringResource(
                        R.string.download_hub_bytes_of,
                        received,
                        Formatter.formatShortFileSize(context, transfer.total),
                    )
                } else {
                    received
                },
            )
        }
        if (phase == TransferPhase.TRANSFERRING && transfer.bytesPerSecond > 0) {
            add(
                stringResource(
                    R.string.download_hub_rate,
                    Formatter.formatShortFileSize(context, transfer.bytesPerSecond),
                ),
            )
            transfer.secondsRemaining?.let {
                add(stringResource(R.string.download_hub_eta, DateUtils.formatElapsedTime(it)))
            }
        }
    }
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(phaseLabel, Modifier.weight(1f), color = statusColor, style = MaterialTheme.typography.labelLarge)
            if (percent != null) {
                Text(
                    stringResource(R.string.download_hub_percent, percent),
                    style = MaterialTheme.typography.labelLarge,
                )
            } else if (phase in activePhases) {
                ActivityIndicator(Modifier.size(16.dp), color = statusColor)
            }
        }
        if (percent != null) {
            LinearProgressIndicator(
                progress = { percent / 100f },
                modifier = Modifier.fillMaxWidth().height(5.dp),
                color = statusColor,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        }
        if (metrics.isNotEmpty()) {
            Text(
                metrics.joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val activePhases = setOf(
    TransferPhase.PREPARING,
    TransferPhase.TRANSFERRING,
    TransferPhase.SAVING,
    TransferPhase.PROCESSING,
)

@Composable
private fun QueueRowMenu(
    canReorder: Boolean,
    multipleForTitle: Boolean,
    onMove: (Boolean, Boolean) -> Unit,
    onCancel: () -> Unit,
    onCancelTitle: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Outlined.MoreVert, stringResource(R.string.download_hub_item_actions))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val moves = buildList {
                if (canReorder) {
                    add(MR.strings.action_move_to_top to { onMove(false, true) })
                    add(MR.strings.action_move_to_bottom to { onMove(false, false) })
                }
                if (multipleForTitle) {
                    add(MR.strings.action_move_to_top_all_for_series to { onMove(true, true) })
                    add(MR.strings.action_move_to_bottom_all_for_series to { onMove(true, false) })
                }
            }
            moves.forEach { (label, action) ->
                DropdownMenuItem(
                    text = { Text(mokoStringResource(label)) },
                    onClick = {
                        expanded = false
                        action()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.download_hub_cancel_item)) },
                onClick = {
                    expanded = false
                    onCancel()
                },
            )
            if (multipleForTitle) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.download_hub_cancel_title)) },
                    onClick = {
                        expanded = false
                        onCancelTitle()
                    },
                )
            }
        }
    }
}

@Composable
internal fun <T : DownloadQueueEntry> DownloadQueueCancelDialog(
    pending: DownloadCancellation?,
    queue: List<T>,
    onDismiss: () -> Unit,
    onCancel: (List<T>) -> Unit,
) {
    if (pending == null) return
    val selected = remember(pending, queue) { pending.remaining(queue) }
    if (selected.isEmpty()) {
        LaunchedEffect(pending) { onDismiss() }
        return
    }
    val count = selected.size
    val cancelLabel = when (pending.scope) {
        DownloadCancellation.Scope.ITEM -> stringResource(R.string.download_hub_cancel_item)
        DownloadCancellation.Scope.TITLE -> stringResource(R.string.download_hub_cancel_title)
        DownloadCancellation.Scope.QUEUE -> mokoStringResource(MR.strings.action_cancel_all)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(cancelLabel) },
        text = { Text(pluralStringResource(R.plurals.download_hub_cancel_message, count, count)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onCancel(selected)
                    onDismiss()
                },
            ) { Text(cancelLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.download_hub_keep_downloads)) }
        },
    )
}
