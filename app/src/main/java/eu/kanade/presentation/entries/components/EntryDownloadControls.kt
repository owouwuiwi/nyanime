package eu.kanade.presentation.entries.components

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.lorelore.nyanime.presentation.design.components.ActivityIndicator
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.theme.NyanimeFloatingSurface
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.download.transfer.EntryDownloadCounts
import eu.kanade.tachiyomi.data.download.transfer.TransferPhase
import eu.kanade.tachiyomi.data.download.transfer.TransferSnapshot
import eu.kanade.tachiyomi.data.download.transfer.label
import eu.kanade.tachiyomi.ui.download.DownloadQueueRoute
import eu.kanade.tachiyomi.ui.storage.OfflineDownloadsRoute
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource as mokoStringResource

@Composable
internal fun EntryTransferIndicator(
    hint: TransferPhase,
    telemetry: StateFlow<TransferSnapshot>?,
    percentage: Flow<Int>?,
    initialProgress: () -> Int,
    enabled: Boolean,
    onPrioritize: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = telemetry?.collectAsStateWithLifecycle()?.value ?: TransferSnapshot(hint)
    val phase = if (hint == TransferPhase.FAILED) hint else snapshot.phase
    val context = LocalContext.current
    val percent = if (phase == TransferPhase.TRANSFERRING || phase == TransferPhase.WAITING) {
        val fallback = if (hint == TransferPhase.TRANSFERRING) {
            percentage?.collectAsStateWithLifecycle(initialValue = initialProgress())?.value ?: initialProgress()
        } else {
            initialProgress()
        }
        when {
            snapshot.total > 0 -> (snapshot.bytes.toDouble() / snapshot.total * 100).toInt().coerceIn(0, 99)
            fallback > 0 -> fallback.coerceAtMost(99)
            else -> null
        }
    } else {
        null
    }
    val measure = when {
        percent != null -> stringResource(R.string.entry_downloads_progress, percent)
        snapshot.bytes > 0 && phase == TransferPhase.TRANSFERRING -> Formatter.formatShortFileSize(context, snapshot.bytes)
        else -> null
    }
    val label = when (phase) {
        TransferPhase.QUEUED -> stringResource(R.string.entry_downloads_queued)
        TransferPhase.TRANSFERRING -> stringResource(R.string.entry_downloads_transferring)
        TransferPhase.WAITING -> snapshot.wait?.label(context) ?: stringResource(R.string.entry_downloads_waiting)
        TransferPhase.COMPLETE -> stringResource(R.string.entry_downloads_offline)
        else -> snapshot.copy(phase = phase).label(context, "")
    }
    val retry = phase == TransferPhase.FAILED
    var showMenu by remember { mutableStateOf(false) }
    val action = if (retry) mokoStringResource(MR.strings.action_retry) else stringResource(R.string.entry_downloads_title)
    val tint = if (retry) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Box(modifier) {
        NyanimeFloatingSurface(
            Modifier.sizeIn(minHeight = 48.dp, maxWidth = 156.dp)
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = action) {
                    if (retry) onRetry() else showMenu = true
                },
            MaterialTheme.shapes.medium,
        ) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Column(
                    Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (measure != null) {
                        Text(measure, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
                    }
                    if (percent != null && phase == TransferPhase.TRANSFERRING) {
                        LinearProgressIndicator(
                            progress = { percent / 100f },
                            modifier = Modifier.size(width = 62.dp, height = 3.dp),
                            color = tint,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                        )
                    } else if (phase == TransferPhase.TRANSFERRING || phase == TransferPhase.PREPARING) {
                        ActivityIndicator(Modifier.size(14.dp), color = tint)
                    }
                }
                Icon(
                    if (retry) Icons.Outlined.Refresh else Icons.Outlined.MoreHoriz,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            if (phase == TransferPhase.QUEUED) {
                DropdownMenuItem(
                    text = { Text(mokoStringResource(MR.strings.action_start_downloading_now)) },
                    onClick = {
                        showMenu = false
                        onPrioritize()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(mokoStringResource(MR.strings.action_cancel)) },
                onClick = {
                    showMenu = false
                    onCancel()
                },
            )
        }
    }
}

@Composable
internal fun EntryDownloadsSummary(
    counts: EntryDownloadCounts,
    manga: Boolean,
    modifier: Modifier = Modifier,
) {
    val (pending, failed, offline) = counts
    if (pending == 0 && failed == 0 && offline == 0) return
    val navigator = LocalNavigator.currentOrThrow
    val active = pending > 0 || failed > 0
    val initialPage = if (manga) 1 else 0
    val count = listOfNotNull(
        if (pending > 0) pluralStringResource(R.plurals.entry_downloads_pending_count, pending, pending) else null,
        if (failed > 0) pluralStringResource(R.plurals.entry_downloads_error_count, failed, failed) else null,
        if (offline > 0) pluralStringResource(R.plurals.entry_downloads_offline_count, offline, offline) else null,
    ).joinToString(" · ")
    NyanimeFloatingSurface(
        modifier.fillMaxWidth().clickable(
            role = Role.Button,
            onClickLabel = stringResource(if (active) R.string.entry_downloads_manage else R.string.entry_downloads_storage),
        ) {
            navigator.push(if (active) DownloadQueueRoute(initialPage) else OfflineDownloadsRoute(initialPage))
        },
        MaterialTheme.shapes.large,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.Download, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.entry_downloads_title), style = MaterialTheme.typography.labelLarge)
                Text(count, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
