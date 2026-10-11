package eu.kanade.presentation.entries.anime.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.download.anime.EpisodeImportCandidate
import eu.kanade.tachiyomi.data.download.anime.EpisodeImportStatus

@Composable
internal fun ImportEpisodesDialog(
    files: List<EpisodeImportCandidate>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val ready = files.count { it.status == EpisodeImportStatus.Ready }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.episode_import_action)) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (files.isEmpty()) {
                    item { Text(stringResource(R.string.episode_import_read_error)) }
                }
                items(files, key = { it.uri.toString() }) { file ->
                    Column {
                        Text(
                            text = file.fileName.ifBlank { stringResource(R.string.episode_import_unknown_file) },
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = when (file.status) {
                                EpisodeImportStatus.Ready -> checkNotNull(file.episode).name
                                EpisodeImportStatus.Exists -> stringResource(R.string.episode_import_exists)
                                EpisodeImportStatus.Unmatched -> stringResource(R.string.episode_import_unmatched)
                                EpisodeImportStatus.Unsupported -> stringResource(R.string.episode_import_unsupported)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = ready > 0) {
                Text(stringResource(R.string.episode_import_confirm, ready))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}
