package eu.kanade.presentation.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.discovery.LocalHomeItem
import eu.kanade.tachiyomi.data.discovery.ResumeVisibility
import kotlinx.coroutines.launch
import tachiyomi.domain.discovery.SectionState
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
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
    val undoLabel = stringResource(MR.strings.action_undo)
    val visibility = remember { Injekt.get<ResumeVisibility>() }
    val base = remember { Injekt.get<BasePreferences>() }
    val hidden by visibility.hidden.changes().collectAsState(initial = visibility.hidden.get())
    val incognito by base.incognitoMode().changes().collectAsState(initial = base.incognitoMode().get())
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(incognito, hidden.isEmpty()) {
        if (incognito || hidden.isEmpty()) snackbar.currentSnackbarData?.dismiss()
    }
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
                        val result = snackbar.showSnackbar(hiddenMessage, undoLabel, duration = SnackbarDuration.Long)
                        if (result == SnackbarResult.ActionPerformed) {
                            visibility.restore(item.anime.id)
                        }
                    }
                },
                resume = true,
                onPlay = onPlay,
            )
        }
        if (!incognito) SnackbarHost(snackbar)
        if (!incognito && hidden.isNotEmpty()) {
            TextButton(onClick = {
                snackbar.currentSnackbarData?.dismiss()
                visibility.restoreAll()
            }) { Text(androidStringResource(R.string.home_restore_hidden)) }
        }
    }
}

internal val SectionState<List<LocalHomeItem>>.settledEmpty: Boolean
    get() = !loading && data.isNullOrEmpty() && error == null

@Composable
internal fun HomeHistoryActions(onHistory: () -> Unit, onArchive: (() -> Unit)? = null) {
    FlowRow(
        Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HistoryShortcut(Icons.Outlined.History, androidStringResource(R.string.home_history_heading), onHistory)
        if (onArchive != null) {
            HistoryShortcut(
                Icons.Outlined.Search,
                androidStringResource(R.string.source_home_editorial_archive),
                onArchive,
            )
        }
    }
}

@Composable
private fun HistoryShortcut(icon: ImageVector, label: String, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    AssistChip(
        onClick = onClick,
        shape = CircleShape,
        label = { Text(label) },
        leadingIcon = { Icon(icon, null, Modifier.size(17.dp)) },
        border = null,
        colors = AssistChipDefaults.assistChipColors(
            containerColor = ink.copy(alpha = .09f),
            labelColor = ink,
            leadingIconContentColor = ink,
        ),
    )
}
