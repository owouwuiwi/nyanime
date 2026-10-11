// Modified for Nyanime.
package eu.kanade.presentation.more.settings.screen.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.WarningBanner
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.StateScreenModel
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.navigation.rememberScreenModel
import eu.kanade.presentation.navigation.screenModelScope
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.backup.BackupFileValidator
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreJob
import eu.kanade.tachiyomi.data.backup.restore.RestoreAlreadyRunningException
import eu.kanade.tachiyomi.data.backup.restore.RestoreOptions
import eu.kanade.tachiyomi.util.system.DeviceUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.LabeledCheckbox
import tachiyomi.presentation.core.components.LazyColumnWithAction
import tachiyomi.presentation.core.components.SectionCard
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

class RestoreBackupScreen(private val uri: String) : Screen() {

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        val model = rememberScreenModel {
            RestoreBackupScreenModel(context.applicationContext, uri)
        }
        val state by model.state.collectAsState()
        var confirming by remember(state.preview, state.options) { mutableStateOf(false) }
        val ready = state.canRestore && state.options.canRestore() && !state.starting && !state.enqueued
        LaunchedEffect(state.enqueued) {
            if (state.enqueued) navigator.pop()
        }
        if (confirming && ready) {
            AlertDialog(
                onDismissRequest = { confirming = false },
                title = { Text(context.getString(R.string.backup_static_restore_confirm)) },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        state.name?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
                        Text(context.getString(R.string.backup_static_restore_trust))
                        if (state.options.appSettings || state.options.sourceSettings) {
                            Text(context.getString(R.string.backup_static_restore_private))
                        }
                        if (state.options.extensions) {
                            Text(
                                context.getString(R.string.backup_static_restore_install),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirming = false }) { Text(stringResource(MR.strings.action_cancel)) }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirming = false
                            model.startRestore()
                        },
                    ) {
                        val action = if (state.options.extensions) {
                            R.string.backup_static_restore_apply_extensions
                        } else {
                            R.string.backup_static_restore_apply
                        }
                        Text(context.getString(action))
                    }
                },
            )
        }

        Scaffold(
            topBar = {
                AppBar(
                    title = stringResource(MR.strings.pref_restore_backup),
                    navigateUp = navigator::pop,
                    scrollBehavior = it,
                )
            },
        ) { contentPadding ->
            LazyColumnWithAction(
                contentPadding = contentPadding,
                actionLabel = if (state.starting) {
                    context.getString(R.string.backup_static_restore_busy)
                } else {
                    stringResource(MR.strings.action_restore)
                },
                actionEnabled = ready,
                onClickAction = { confirming = true },
            ) {
                if (state.loading) {
                    item {
                        SectionCard {
                            Text(
                                context.getString(R.string.quick_backup_checking),
                                modifier = Modifier.padding(12.dp),
                            )
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(12.dp))
                        }
                    }
                }
                state.startError?.let { message ->
                    item {
                        Text(
                            context.getString(message),
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                state.preview?.let { preview ->
                    item {
                        SectionCard {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(6.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    context.getString(R.string.backup_static_ready),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                state.name?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                Text(
                                    context.getString(
                                        R.string.quick_backup_contents,
                                        preview.animeCount,
                                        preview.mangaCount,
                                        preview.episodeCount,
                                        preview.chapterCount,
                                        preview.extensionCount,
                                    ),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                if (preview.novelCount > 0) {
                                    Text(
                                        context.getString(
                                            R.string.novel_backup_contents,
                                            preview.novelCount,
                                            preview.novelPositionCount,
                                            preview.novelAnnotationCount,
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                Text(
                                    context.getString(
                                        R.string.quick_backup_settings_contents,
                                        preview.settingCount,
                                        context.getString(
                                            if (preview.containsPrivateSettings) {
                                                R.string.quick_backup_yes
                                            } else {
                                                R.string.quick_backup_no
                                            },
                                        ),
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                if (preview.extensionCount > 0) {
                                    Text(
                                        context.getString(R.string.quick_backup_extensions_note),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                Text(
                                    context.getString(R.string.backup_static_restore_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                if (DeviceUtil.isMiui && DeviceUtil.isMiuiOptimizationDisabled()) {
                    item {
                        WarningBanner(MR.strings.restore_miui_warning)
                    }
                }

                if (state.error != null) {
                    errorMessageItem(state.error)
                }

                if (state.canRestore) {
                    item {
                        SectionCard {
                            RestoreOptions.options.forEach { option ->
                                if (option.label == MR.strings.label_extensions && state.preview?.extensionCount == 0) {
                                    return@forEach
                                }
                                LabeledCheckbox(
                                    label = stringResource(option.label),
                                    checked = option.getter(state.options),
                                    enabled = !state.starting && !state.enqueued,
                                    onCheckedChange = {
                                        model.toggle(option.setter, it)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun LazyListScope.errorMessageItem(error: Any?) {
        item {
            SectionCard {
                Column(
                    modifier = Modifier.padding(horizontal = MaterialTheme.padding.medium),
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                ) {
                    val msg = buildAnnotatedString {
                        when (error) {
                            is MissingRestoreComponents -> {
                                appendLine(stringResource(MR.strings.backup_restore_content_full))
                                if (error.sources.isNotEmpty()) {
                                    appendLine()
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                        appendLine(
                                            stringResource(
                                                MR.strings.backup_restore_missing_sources,
                                            ),
                                        )
                                    }
                                    error.sources.joinTo(
                                        this,
                                        separator = "\n- ",
                                        prefix = "- ",
                                    )
                                }
                                if (error.trackers.isNotEmpty()) {
                                    appendLine()
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                        appendLine(
                                            stringResource(
                                                MR.strings.backup_restore_missing_trackers,
                                            ),
                                        )
                                    }
                                    error.trackers.joinTo(
                                        this,
                                        separator = "\n- ",
                                        prefix = "- ",
                                    )
                                }
                            }

                            is InvalidRestore -> {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                    appendLine(stringResource(MR.strings.invalid_backup_file))
                                }
                                error.name?.let { appendLine(it) }

                                appendLine()

                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                    appendLine(stringResource(MR.strings.invalid_backup_file_error))
                                }
                                appendLine(error.message)
                                if (error.image) {
                                    appendLine()
                                    appendLine(LocalContext.current.getString(R.string.backup_static_restore_fail))
                                }
                            }

                            else -> {
                                appendLine(error.toString())
                            }
                        }
                    }

                    SelectionContainer {
                        Text(text = msg)
                    }
                }
            }
        }
    }
}

private class RestoreBackupScreenModel(
    private val context: Context,
    private val uri: String,
) : StateScreenModel<RestoreBackupScreenModel.State>(State()) {

    init {
        screenModelScope.launch { validate(uri.toUri()) }
    }

    fun toggle(setter: (RestoreOptions, Boolean) -> RestoreOptions, enabled: Boolean) {
        mutableState.update {
            it.copy(options = setter(it.options, enabled))
        }
    }

    fun startRestore() {
        val current = state.value
        val expectedSha256 = current.preview?.protobufSha256 ?: return
        if (!current.canRestore || !current.options.canRestore() || current.starting || current.enqueued) return
        mutableState.update { it.copy(starting = true, startError = null) }
        screenModelScope.launch {
            try {
                BackupRestoreJob.startTracked(context, uri.toUri(), current.options, expectedSha256)
                mutableState.update { it.copy(enqueued = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = if (e is RestoreAlreadyRunningException) {
                    R.string.backup_static_restore_already
                } else {
                    R.string.backup_static_restore_error
                }
                mutableState.update { it.copy(starting = false, startError = message) }
            }
        }
    }

    private suspend fun validate(uri: Uri) {
        // Metadata is optional. Only the validator determines whether a file can be restored.
        val name = withContext(Dispatchers.IO) {
            when (uri.scheme) {
                "file" -> uri.lastPathSegment
                "content" -> runCatching {
                    val column = OpenableColumns.DISPLAY_NAME
                    context.contentResolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(cursor.getColumnIndexOrThrow(column)) else null
                    }
                }.getOrNull()
                else -> null
            }?.take(256)
        }
        mutableState.update { it.copy(name = name) }
        val results =
            try {
                withContext(Dispatchers.IO) { BackupFileValidator(context).validate(uri) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val extension = name?.substringAfterLast('.', "")?.lowercase()
                val image = extension.orEmpty() in setOf("png", "jpg", "jpeg", "webp")
                val detail = e.cause?.localizedMessage ?: e.localizedMessage.orEmpty()
                setError(
                    error = InvalidRestore(name, image, detail),
                    canRestore = false,
                    preview = null,
                )
                return
            }

        if (results.missingSources.isNotEmpty() || results.missingTrackers.isNotEmpty()) {
            setError(
                error = MissingRestoreComponents(results.missingSources, results.missingTrackers),
                canRestore = true,
                preview = results,
            )
            return
        }

        setError(error = null, canRestore = true, preview = results)
    }

    private fun setError(error: Any?, canRestore: Boolean, preview: BackupFileValidator.Results?) {
        mutableState.update {
            it.copy(
                error = error,
                canRestore = canRestore && preview?.protobufSha256 != null,
                loading = false,
                preview = preview,
            )
        }
    }

    @Immutable
    data class State(
        val error: Any? = null,
        val name: String? = null,
        val starting: Boolean = false,
        val enqueued: Boolean = false,
        val startError: Int? = null,
        val canRestore: Boolean = false,
        val loading: Boolean = true,
        val preview: BackupFileValidator.Results? = null,
        // Neither onboarding, the local browser nor an incoming URI can preselect APK installation.
        val options: RestoreOptions = RestoreOptions(extensions = false),
    )
}

private data class MissingRestoreComponents(
    val sources: List<String>,
    val trackers: List<String>,
)

private data class InvalidRestore(
    val name: String?,
    val image: Boolean,
    val message: String,
)
