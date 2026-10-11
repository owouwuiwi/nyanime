package eu.kanade.presentation.entries.anime.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import eu.kanade.tachiyomi.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import androidx.compose.ui.res.stringResource as androidStringResource

@Composable
internal fun EpisodeTitleEditor(episode: Episode, onDismiss: () -> Unit) {
    var draft by rememberSaveable(episode.id) { mutableStateOf(episode.displayName) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun save(title: String?) {
        saving = true
        failed = false
        scope.launch {
            try {
                withIOContext { Injekt.get<UpdateEpisode>().customTitle(episode.id, title) }
                onDismiss()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            } finally {
                saving = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(androidStringResource(R.string.entry_episode_edit_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(androidStringResource(R.string.entry_episode_title)) },
                    singleLine = true,
                    enabled = !saving,
                    isError = failed,
                    supportingText = if (failed) {
                        { Text(androidStringResource(R.string.entry_episode_title_save_failed)) }
                    } else {
                        null
                    },
                )
                if (episode.customTitle != null) {
                    TextButton(onClick = { save(null) }, enabled = !saving) {
                        Text(androidStringResource(R.string.entry_episode_reset_title))
                    }
                }
            }
        },
        confirmButton = {
            val title = draft.trim()
            TextButton(
                onClick = { save(title.takeIf { it.isNotEmpty() && it != episode.name }) },
                enabled = !saving && (failed || title != episode.displayName),
            ) { Text(stringResource(MR.strings.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(stringResource(MR.strings.action_cancel))
            }
        },
    )
}
