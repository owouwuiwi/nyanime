package eu.kanade.presentation.discovery

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.discovery.LocalHomeItem
import eu.kanade.tachiyomi.data.discovery.ResumeVisibility
import kotlinx.coroutines.launch
import tachiyomi.domain.discovery.SectionState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import androidx.compose.ui.res.stringResource as androidStringResource

@Composable
fun ContinueWatchingRow(
    state: SectionState<List<LocalHomeItem>>,
    onOpen: (Long) -> Unit,
    emptyMessage: String = androidStringResource(R.string.home_resume_empty),
    compactWhenEmpty: Boolean = false,
    onPlay: (LocalHomeItem) -> Unit,
) {
    val hiddenMessage = androidStringResource(R.string.home_hidden_message)
    val undoLabel = androidStringResource(R.string.room_cancel)
    val visibility = remember { Injekt.get<ResumeVisibility>() }
    val base = remember { Injekt.get<BasePreferences>() }
    val hidden by visibility.hidden.changes().collectAsState(initial = visibility.hidden.get())
    val incognito by base.incognitoMode().changes().collectAsState(initial = base.incognitoMode().get())
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    Column {
        if (!compactWhenEmpty || !state.settledEmpty) {
            LocalAnimeRow(
                state = state,
                onOpen = { onOpen(it.anime.id) },
                emptyMessage = emptyMessage,
                onHide = { item ->
                    visibility.hide(item.anime.id)
                    scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        if (snackbar.showSnackbar(hiddenMessage, undoLabel) == SnackbarResult.ActionPerformed) {
                            visibility.restore(item.anime.id)
                        }
                    }
                },
                resume = true,
                onPlay = onPlay,
            )
        }
        SnackbarHost(snackbar)
        if (!incognito && hidden.isNotEmpty()) {
            TextButton(onClick = {
                visibility.restoreAll()
            }) { Text(androidStringResource(R.string.home_restore_hidden)) }
        }
    }
}

internal val SectionState<List<LocalHomeItem>>.settledEmpty: Boolean
    get() = !loading && data.isNullOrEmpty() && error == null

@Composable
internal fun HomeHistoryActions(onHistory: () -> Unit, onArchive: (() -> Unit)? = null) {
    val colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
    FlowRow(Modifier.padding(horizontal = 12.dp)) {
        TextButton(onClick = onHistory, colors = colors) {
            Text(androidStringResource(R.string.home_history_heading))
        }
        if (onArchive != null) {
            TextButton(onClick = onArchive, colors = colors) {
                Text(androidStringResource(R.string.source_home_editorial_archive))
            }
        }
    }
}
