package it.lorelore.nyanime.settings.meaning

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import androidx.compose.ui.res.stringResource as androidStringResource

internal object SettingsMeaningSearchScreen : Screen() {
    @Composable
    override fun Content() {
        val context = LocalContext.current
        val search = remember(context) { SettingsMeaningSearch.get(context) }
        val scope = rememberCoroutineScope()
        val desired by search.preference.collectAsState()
        val workState by search.gemmaWork.collectAsState(initial = null)
        val work = workState.orEmpty()
        val active = work.activeGemmaDownload()
        val failed = work.lastOrNull { it.state == WorkInfo.State.FAILED }
        val progress = active?.progress?.getInt(GemmaModelDownload.PROGRESS, -1) ?: -1
        var refresh by remember { mutableStateOf(0) }
        val installed = remember(work, refresh) { search.gemmaInstalled() }
        val mode = MeaningSearchMode.resolve(desired, installed || active != null)
        var confirmation by rememberSaveable { mutableStateOf<GemmaAction?>(null) }
        var removalFailed by remember { mutableStateOf(false) }
        var removing by remember { mutableStateOf(false) }
        var hasData by remember { mutableStateOf(false) }
        LaunchedEffect(workState, refresh) {
            hasData = workState != null && search.hasGemmaData(work)
        }
        val canChangeFiles = workState != null && active == null && !removing
        val back = LocalBackPress.current
        val modelSize = Formatter.formatFileSize(context, GemmaModelDownload.MODEL_BYTES)
        val gemmaSupported = GemmaModelDownload.supported()
        val searchTitle = stringResource(MR.strings.settings_meaning_title)

        Scaffold(
            topBar = { AppBar(searchTitle, navigateUp = back?.let { it::invoke }) },
        ) { padding ->
            Column(
                Modifier
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    androidStringResource(R.string.settings_meaning_privacy),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(Modifier.selectableGroup()) {
                    MeaningSearchMode.entries.forEach { option ->
                        if (!gemmaSupported && option == MeaningSearchMode.GEMMA) return@forEach
                        val selected = mode == option
                        Row(
                            Modifier.fillMaxWidth()
                                .selectable(
                                    selected = selected,
                                    enabled = workState != null && !removing,
                                    role = Role.RadioButton,
                                ) {
                                    if (option == MeaningSearchMode.GEMMA && !installed && active == null) {
                                        confirmation = GemmaAction.DOWNLOAD
                                    } else {
                                        search.select(option)
                                    }
                                }
                                .padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = selected, onClick = null)
                            Text(androidStringResource(option.label))
                        }
                    }
                }
                Text(
                    androidStringResource(R.string.settings_meaning_gemma),
                    style = MaterialTheme.typography.titleMedium,
                )
                when {
                    !gemmaSupported -> Text(androidStringResource(R.string.settings_meaning_unavailable))
                    workState == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    active != null -> {
                        if (progress in 0..99) {
                            LinearProgressIndicator({ progress / 100f }, Modifier.fillMaxWidth())
                            Text(androidStringResource(R.string.settings_meaning_progress, progress))
                        } else {
                            val status = if (progress == 100) {
                                R.string.settings_meaning_verifying
                            } else {
                                R.string.settings_meaning_queued
                            }
                            Text(androidStringResource(status))
                        }
                        TextButton(onClick = search::cancelGemma) { Text(stringResource(MR.strings.action_cancel)) }
                    }
                    installed -> Text(androidStringResource(R.string.settings_meaning_ready))
                    else -> {
                        if (failed != null) {
                            val message = when (failed.outputData.getString(GemmaModelDownload.ERROR)) {
                                GemmaModelDownload.STORAGE -> R.string.settings_meaning_space_error
                                GemmaModelDownload.INTEGRITY -> R.string.settings_meaning_integrity_error
                                else -> R.string.settings_meaning_download_error
                            }
                            Text(androidStringResource(message), color = MaterialTheme.colorScheme.error)
                        }
                        Button(enabled = canChangeFiles, onClick = { confirmation = GemmaAction.DOWNLOAD }) {
                            Text(androidStringResource(R.string.settings_meaning_download_size, modelSize))
                        }
                    }
                }
                if (active == null && (installed || hasData || removalFailed)) {
                    TextButton(enabled = canChangeFiles, onClick = { confirmation = GemmaAction.REMOVE }) {
                        Text(androidStringResource(R.string.settings_meaning_remove))
                    }
                }
                if (removalFailed) Text(androidStringResource(R.string.settings_meaning_remove_error))
            }
        }
        confirmation?.let { action ->
            val remove = action == GemmaAction.REMOVE
            val label =
                androidStringResource(
                    if (remove) R.string.settings_meaning_remove else R.string.settings_meaning_download,
                )
            AlertDialog(
                onDismissRequest = { confirmation = null },
                title = { Text(label) },
                text = {
                    Text(
                        if (remove) {
                            androidStringResource(R.string.settings_meaning_remove_summary)
                        } else {
                            androidStringResource(R.string.settings_meaning_download_summary, modelSize)
                        },
                    )
                },
                confirmButton = {
                    TextButton(enabled = canChangeFiles, onClick = {
                        confirmation = null
                        removalFailed = false
                        if (remove) {
                            removing = true
                            scope.launch {
                                try {
                                    removalFailed = !search.removeGemma()
                                    if (!removalFailed) hasData = false
                                    refresh++
                                } finally {
                                    removing = false
                                }
                            }
                        } else {
                            search.select(MeaningSearchMode.GEMMA)
                            search.downloadGemma()
                        }
                    }) { Text(label) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmation = null }) { Text(stringResource(MR.strings.action_cancel)) }
                },
            )
        }
    }

    private enum class GemmaAction { DOWNLOAD, REMOVE }
}

private val MeaningSearchMode.label: Int
    get() = when (this) {
        MeaningSearchMode.TEXT -> R.string.settings_meaning_text
        MeaningSearchMode.GEMMA -> R.string.settings_meaning_gemma
    }
