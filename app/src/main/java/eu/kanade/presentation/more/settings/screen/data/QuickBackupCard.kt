// Modified for Nyanime.
package eu.kanade.presentation.more.settings.screen.data

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.work.WorkInfo
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.backup.BackupExportStore
import eu.kanade.tachiyomi.data.backup.BackupFormat
import eu.kanade.tachiyomi.data.backup.create.BackupCreateJob
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreJob
import eu.kanade.tachiyomi.util.storage.getUriCompat
import it.noire342.beyondcode.BeyondCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.i18n.MR
import java.io.File
import tachiyomi.presentation.core.i18n.stringResource as localized

@Composable
fun QuickBackupCard(
    onViewBackups: () -> Unit,
    onRestoreBackup: (Uri) -> Unit,
    onCustomize: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val export = rememberBackupExport(BackupOptions.complete())
    val work = export.work
    var share by remember { mutableStateOf<Uri?>(null) }
    val resultUri = work?.takeIf { it.state == WorkInfo.State.SUCCEEDED }
        ?.outputData?.getString(BackupCreateJob.RESULT_URI)?.toUri()
    // A provider can move or delete the export while Nyanime is in the background.
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val details by produceState<SavedFile?>(null, resultUri, refresh) {
        value = resultUri?.let { withContext(Dispatchers.IO) { readSavedFile(context, it) } }
    }
    val file = details?.takeIf { it.uri == resultUri && !export.busy }
    val completed = file?.takeIf { it.available }?.uri
    val artworkId = work?.outputData?.getInt(BackupCreateJob.RESULT_ARTWORK, -1) ?: -1
    val png = completed?.takeIf { artworkId >= 0 }
    val status = when {
        export.restoring -> stringResource(R.string.backup_static_restore_busy)
        export.starting || work?.state == WorkInfo.State.ENQUEUED || work?.state == WorkInfo.State.BLOCKED ->
            stringResource(R.string.quick_backup_waiting)
        work?.state == WorkInfo.State.RUNNING -> when (work.progress.getString(BackupCreateJob.PROGRESS_PHASE)) {
            "saving" -> stringResource(R.string.quick_backup_saving)
            "verifying" -> stringResource(R.string.quick_backup_verifying)
            else -> stringResource(R.string.quick_backup_preparing)
        }
        png != null -> stringResource(R.string.backup_static_ready)
        completed != null -> stringResource(R.string.backup_static_archive_saved)
        file?.available == false -> stringResource(R.string.backup_static_file_missing)
        work?.state == WorkInfo.State.CANCELLED -> stringResource(R.string.backup_static_cancelled)
        work?.state == WorkInfo.State.FAILED ->
            work.outputData.getString(BackupCreateJob.RESULT_ERROR)?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.backup_static_failed)
        else -> null
    }

    QuickBackupContent(
        modifier = modifier,
        status = status,
        failed = !export.busy && (work?.state == WorkInfo.State.FAILED || file?.available == false),
        busy = export.busy,
        restoreChanged = export.restoreChanged,
        png = png,
        optical = work?.outputData?.getBoolean(BackupCreateJob.RESULT_OPTICAL, false),
        fileDetails = file?.takeIf { it.available }?.label(context),
        onExport = export.start,
        onViewBackups = onViewBackups,
        onCustomize = onCustomize,
        onShare = completed?.let { uri -> { share = uri } },
        onRestore = completed?.let { uri -> { onRestoreBackup(uri) } },
    )
    share?.let { ShareBackupDialog(it, onDismiss = { share = null }) }
}

private data class SavedFile(val uri: Uri, val available: Boolean, val name: String? = null, val bytes: Long = -1) {
    fun label(context: Context): String = listOfNotNull(
        bytes.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) },
        name,
    ).joinToString(" · ")
}

private fun readSavedFile(context: Context, uri: Uri): SavedFile {
    val resolver = context.contentResolver
    val bytes = runCatching { resolver.openFileDescriptor(uri, "r")?.use { it.statSize } }.getOrNull()
    if (bytes == null || bytes == 0L) return SavedFile(uri, available = false)
    val name = if (uri.scheme == "file") {
        uri.lastPathSegment
    } else {
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
            }
        }.getOrNull()
    }
    return SavedFile(uri, available = true, name = name?.take(256), bytes = bytes)
}

@Composable
internal fun QuickBackupContent(
    onExport: (BackupFormat) -> Unit,
    onViewBackups: () -> Unit,
    onCustomize: (() -> Unit)?,
    modifier: Modifier = Modifier,
    status: String? = null,
    failed: Boolean = false,
    busy: Boolean = false,
    restoreChanged: Boolean = false,
    png: Uri? = null,
    optical: Boolean? = null,
    fileDetails: String? = null,
    onShare: (() -> Unit)? = null,
    onRestore: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (fileDetails == null) BackupArtwork(modifier = Modifier.size(76.dp))
                Column(modifier = Modifier.weight(1f)) {
                    val title = if (fileDetails != null && png == null) {
                        stringResource(R.string.backup_static_legacy_name)
                    } else {
                        "Beyond Code"
                    }
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    val subtitle = fileDetails ?: stringResource(R.string.backup_static_save_where)
                    if (subtitle.isNotBlank()) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (png != null) {
                BeyondBackupPreview(
                    uri = png,
                    modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().align(Alignment.CenterHorizontally),
                    optical = optical,
                )
            } else if (fileDetails == null) {
                Text(stringResource(R.string.backup_static_overview), style = MaterialTheme.typography.bodyMedium)
            }
            if (status != null) {
                Text(
                    text = status,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = if (failed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (png != null) {
                Text(stringResource(backupImageAdvice(optical)), style = MaterialTheme.typography.bodyMedium)
            }
            if (restoreChanged && !busy) {
                Text(
                    text = stringResource(R.string.backup_static_changed),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (onShare != null && onRestore != null) {
                BackupActions { item ->
                    TextButton(onClick = onShare, modifier = item) {
                        Text(stringResource(R.string.quick_backup_share))
                    }
                    TextButton(onClick = onRestore, modifier = item) {
                        Text(stringResource(R.string.quick_backup_restore_action))
                    }
                }
            }
            Text(
                stringResource(R.string.quick_backup_warning),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Button(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                enabled = !busy,
                onClick = { onExport(BackupFormat.BEYOND_CODE) },
            ) {
                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(stringResource(R.string.backup_static_save), modifier = Modifier.padding(start = 8.dp))
            }
            OutlinedButton(
                onClick = onViewBackups,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(stringResource(R.string.backup_static_manage), modifier = Modifier.padding(start = 8.dp))
            }
            BackupActions { item ->
                if (onCustomize != null) {
                    TextButton(onClick = onCustomize, modifier = item) {
                        Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.backup_static_custom), modifier = Modifier.padding(start = 6.dp))
                    }
                }
                TextButton(
                    onClick = { onExport(BackupFormat.NYABK) },
                    enabled = !busy,
                    modifier = item,
                ) {
                    Text(stringResource(R.string.backup_static_legacy))
                }
            }
            HorizontalDivider()
            if (fileDetails == null) {
                Text(
                    stringResource(R.string.backup_static_optical),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BackupActions(content: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (maxWidth < 280.dp || LocalDensity.current.fontScale > 1.2f) {
            Column { content(Modifier.fillMaxWidth()) }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) { content(Modifier.weight(1f)) }
        }
    }
}

@Composable
internal fun BackupArtwork(modifier: Modifier = Modifier, id: Int = -1) {
    val resource = if (id in 0..15 && id != 6 && id != 14) {
        BeyondCode.artworkResource(id)
    } else {
        it.noire342.beyondcode.R.drawable.beyond_tree
    }
    Image(
        painter = painterResource(resource),
        contentDescription = null,
        modifier = modifier.clip(MaterialTheme.shapes.large),
    )
}

internal class BackupExportAction(
    val work: WorkInfo?,
    val starting: Boolean,
    val busy: Boolean,
    val restoring: Boolean,
    val restoreChanged: Boolean,
    val start: (BackupFormat) -> Unit,
)

internal fun backupPrivacyWarning(options: BackupOptions): Int =
    if (options.privateSettings) R.string.quick_backup_warning else R.string.backup_static_private

/** Quick and custom backups must show the warning before requesting permission or writing a file. */
@Composable
internal fun rememberBackupExport(
    options: BackupOptions,
    onStarted: () -> Unit = {},
): BackupExportAction {
    val context = LocalContext.current
    val works by remember(context) { BackupCreateJob.observeManual(context) }.collectAsState(initial = emptyList())
    val restores by remember(context) { BackupRestoreJob.observe(context) }.collectAsState(initial = emptyList())
    val work = works.firstOrNull { !it.state.isFinished } ?: works.lastOrNull()
    var starting by rememberSaveable { mutableStateOf(false) }
    var review by remember(options) { mutableStateOf<BackupFormat?>(null) }
    var selected by rememberSaveable { mutableStateOf(BackupFormat.BEYOND_CODE) }
    var pendingOptions by rememberSaveable { mutableStateOf<BooleanArray?>(null) }
    val restoring = restores.any { !it.state.isFinished }
    val active = work?.state?.isFinished == false

    LaunchedEffect(work?.id, work?.state) {
        if (work != null) starting = false
    }

    fun enqueue(confirmed: BackupOptions) {
        if (active || restoring) return
        starting = true
        try {
            BackupCreateJob.startNow(context, options = confirmed, format = selected)
        } catch (_: Exception) {
            starting = false
            Toast.makeText(context, R.string.backup_static_failed, Toast.LENGTH_LONG).show()
            return
        }
        onStarted()
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // A process restart during the system prompt must not replace a custom selection with defaults.
        val confirmed = pendingOptions
        pendingOptions = null
        if (granted && confirmed != null) {
            enqueue(BackupOptions.fromBooleanArray(confirmed))
        } else if (!granted) {
            Toast.makeText(context, R.string.quick_backup_permission, Toast.LENGTH_LONG).show()
        }
    }

    val busy = starting || active || restoring || pendingOptions != null
    fun confirm(format: BackupFormat) {
        review = null
        if (busy) return
        selected = format
        val permissionName = Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (BackupExportStore.requiresLegacyStoragePermission() &&
            ContextCompat.checkSelfPermission(context, permissionName) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingOptions = options.asBooleanArray()
            permission.launch(permissionName)
        } else {
            enqueue(options)
        }
    }
    review?.let { format ->
        val action = if (format == BackupFormat.BEYOND_CODE) {
            R.string.backup_static_save
        } else {
            R.string.backup_static_legacy
        }
        AlertDialog(
            onDismissRequest = { review = null },
            title = { Text(stringResource(R.string.backup_static_export_confirm)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(backupPrivacyWarning(options)))
                    Text(stringResource(R.string.backup_static_save_where))
                }
            },
            dismissButton = {
                TextButton(onClick = { review = null }) { Text(localized(MR.strings.action_cancel)) }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = { confirm(format) }) { Text(stringResource(action)) }
            },
        )
    }
    val restoreChanged = restores.lastOrNull()?.outputData?.getBoolean(BackupRestoreJob.RESULT_CHANGED, false) == true
    return BackupExportAction(work, starting, busy, restoring, restoreChanged) { format ->
        if (!busy) review = format
    }
}

@Composable
internal fun ShareBackupDialog(uri: Uri, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_static_share_title)) },
        text = {
            Text(
                stringResource(R.string.backup_static_share_description),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(localized(MR.strings.action_cancel)) }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    runCatching {
                        val target = when (uri.scheme) {
                            "file" -> File(requireNotNull(uri.path)).getUriCompat(context)
                            else -> uri
                        }
                        // Send an attachment. Image sharing targets may silently transcode the PNG.
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "application/octet-stream"
                            clipData = ClipData.newRawUri("backup", target)
                            putExtra(Intent.EXTRA_STREAM, target)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        val title = context.getString(R.string.quick_backup_share)
                        context.startActivity(Intent.createChooser(send, title))
                    }.onFailure {
                        Toast.makeText(context, R.string.backup_static_share_error, Toast.LENGTH_LONG).show()
                    }
                },
            ) {
                Text(stringResource(R.string.quick_backup_share))
            }
        },
    )
}
