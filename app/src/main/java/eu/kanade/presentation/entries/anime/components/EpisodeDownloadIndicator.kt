// Modified for Nyanime.
package eu.kanade.presentation.entries.anime.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource as androidStringResource
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.components.IndicatorSize
import eu.kanade.presentation.components.commonClickable
import eu.kanade.presentation.entries.components.EntryTransferIndicator
import eu.kanade.presentation.entries.details.TitleDetailsIcons
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.download.anime.model.AnimeDownload
import eu.kanade.tachiyomi.data.download.transfer.TransferPhase
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.IconButtonTokens
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.secondaryItemAlpha

enum class EpisodeDownloadAction {
    START,
    START_NOW,
    RETRY,
    CANCEL,
    DELETE,
    SHOW_QUALITIES,
}

@Composable
fun EpisodeDownloadIndicator(
    enabled: Boolean,
    downloadStateProvider: () -> AnimeDownload.State,
    downloadProgressProvider: () -> Int,
    onClick: (EpisodeDownloadAction) -> Unit,
    modifier: Modifier = Modifier,
    detailsStyle: Boolean = false,
    download: AnimeDownload? = null,
) {
    when (val downloadState = downloadStateProvider()) {
        AnimeDownload.State.NOT_DOWNLOADED -> NotDownloadedIndicator(
            detailsStyle = detailsStyle,
            enabled = enabled,
            modifier = modifier,
            onClick = onClick,
        )
        AnimeDownload.State.QUEUE, AnimeDownload.State.DOWNLOADING, AnimeDownload.State.ERROR ->
            EntryTransferIndicator(
                hint = when (downloadState) {
                    AnimeDownload.State.QUEUE -> TransferPhase.QUEUED
                    AnimeDownload.State.ERROR -> TransferPhase.FAILED
                    else -> TransferPhase.TRANSFERRING
                },
                telemetry = download?.transfer?.state,
                percentage = download?.progressFlow,
                initialProgress = { download?.progress ?: downloadProgressProvider() },
                enabled = enabled,
                onPrioritize = { onClick(EpisodeDownloadAction.START_NOW) },
                onRetry = { onClick(EpisodeDownloadAction.RETRY) },
                onCancel = { onClick(EpisodeDownloadAction.CANCEL) },
                modifier = modifier,
            )
        AnimeDownload.State.DOWNLOADED -> DownloadedIndicator(
            detailsStyle = detailsStyle,
            enabled = enabled,
            modifier = modifier,
            onClick = onClick,
        )
    }
}

@Composable
private fun NotDownloadedIndicator(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: (EpisodeDownloadAction) -> Unit,
    detailsStyle: Boolean,
) {
    Box(
        modifier = modifier
            .size(IconButtonTokens.StateLayerSize)
            .commonClickable(
                enabled = enabled,
                hapticFeedback = LocalHapticFeedback.current,
                onLongClick = { onClick(EpisodeDownloadAction.SHOW_QUALITIES) },
                onClick = { onClick(EpisodeDownloadAction.START) },
            )
            .secondaryItemAlpha(),
        contentAlignment = Alignment.Center,
    ) {
        if (detailsStyle) {
            Icon(
                TitleDetailsIcons.Download,
                stringResource(MR.strings.manga_download),
                modifier = Modifier.size(21.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_download_item_24dp),
                contentDescription = stringResource(MR.strings.manga_download),
                modifier = Modifier.size(IndicatorSize),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DownloadedIndicator(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: (EpisodeDownloadAction) -> Unit,
    detailsStyle: Boolean,
) {
    var isMenuExpanded by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .size(IconButtonTokens.StateLayerSize)
            .commonClickable(
                enabled = enabled,
                hapticFeedback = LocalHapticFeedback.current,
                onLongClick = { isMenuExpanded = true },
                onClick = { isMenuExpanded = true },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (detailsStyle) TitleDetailsIcons.Check else Icons.Filled.CheckCircle,
            contentDescription = androidStringResource(R.string.entry_downloads_offline),
            modifier = Modifier.size(IndicatorSize),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        DropdownMenu(expanded = isMenuExpanded, onDismissRequest = { isMenuExpanded = false }) {
            DropdownMenuItem(
                text = { Text(text = stringResource(MR.strings.action_delete)) },
                onClick = {
                    onClick(EpisodeDownloadAction.DELETE)
                    isMenuExpanded = false
                },
            )
        }
    }
}
