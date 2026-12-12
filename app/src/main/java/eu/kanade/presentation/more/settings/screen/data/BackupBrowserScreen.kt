// Modified for Nyanime.
package eu.kanade.presentation.more.settings.screen.data

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.work.WorkInfo
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.backup.BackupExportStore
import eu.kanade.tachiyomi.data.backup.create.BackupCreateJob
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import java.text.DateFormat
import java.util.Date
import tachiyomi.presentation.core.i18n.stringResource as localized

internal enum class BackupPicker(val mimeTypes: List<String>) {
    IMAGE(listOf("image/png", "image/jpeg", "image/webp")),

    // Older providers often expose .nyabk and .tachibk as unknown types.
    ARCHIVE(listOf("*/*")),
}

class BackupBrowserScreen : Screen() {
    @Composable
    override fun Content() {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        fun openBackup(uri: Uri) = navigator.push(RestoreBackupScreen(uri.toString()))

        var backups by remember { mutableStateOf<List<BackupExportStore.Entry>>(emptyList()) }
        var loading by remember { mutableStateOf(true) }
        var reload by remember { mutableIntStateOf(0) }
        var loadError by remember { mutableStateOf<Int?>(null) }
        var sharing by remember { mutableStateOf<Uri?>(null) }
        var deleting by remember { mutableStateOf<BackupExportStore.Entry?>(null) }
        val exports by remember(context) { BackupCreateJob.observeManual(context) }
            .collectAsState(initial = emptyList())
        val latestExport = exports.lastOrNull { it.state == WorkInfo.State.SUCCEEDED }
        val restores by remember(context) { BackupRestoreJob.observe(context) }.collectAsState(initial = emptyList())
        val restore = restores.firstOrNull { !it.state.isFinished } ?: restores.lastOrNull()
        val restoring = restore?.state?.isFinished == false

        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                reload++
            } else {
                loadError = R.string.backup_static_read_permission
                loading = false
            }
        }
        LaunchedEffect(context, reload, latestExport?.id) {
            loading = true
            loadError = null
            val read = Manifest.permission.READ_EXTERNAL_STORAGE
            if (BackupExportStore.requiresLegacyStoragePermission() &&
                ContextCompat.checkSelfPermission(context, read) != PackageManager.PERMISSION_GRANTED
            ) {
                permission.launch(read)
                return@LaunchedEffect
            }
            val result = withContext(Dispatchers.IO) { runCatching { BackupExportStore.list(context) } }
            backups = result.getOrDefault(emptyList())
            if (result.isFailure) loadError = R.string.backup_static_read_failure
            loading = false
        }

        val chooseOther = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                try {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: SecurityException) {
                    // Temporary grants can still be used for immediate restoration.
                }
                openBackup(uri)
            }
        }

        fun choose(picker: BackupPicker) {
            try {
                chooseOther.launch(picker.mimeTypes.toTypedArray())
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, R.string.backup_static_read_failure, Toast.LENGTH_LONG).show()
            }
        }

        Scaffold(
            topBar = {
                AppBar(
                    title = stringResource(R.string.quick_backup_browser_title),
                    navigateUp = navigator::pop,
                    scrollBehavior = it,
                )
            },
        ) { padding ->
            LazyColumn(
                contentPadding = padding,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                BackupArtwork(id = 0, modifier = Modifier.size(64.dp))
                                Text(
                                    stringResource(R.string.quick_backup_restore),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleLarge,
                                )
                            }
                            Text(
                                stringResource(R.string.backup_static_photo_types),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Button(
                                enabled = !restoring,
                                onClick = { choose(BackupPicker.IMAGE) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(20.dp))
                                Text(
                                    stringResource(R.string.backup_static_photo),
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                            OutlinedButton(
                                enabled = !restoring,
                                onClick = { choose(BackupPicker.ARCHIVE) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    stringResource(R.string.backup_static_file),
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                            Text(
                                stringResource(R.string.backup_static_optical),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (restore != null) RestoreProgress(restore)
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.backup_static_device),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        IconButton(onClick = { reload++ }, enabled = !loading) {
                            Icon(Icons.Outlined.Refresh, contentDescription = localized(MR.strings.action_retry))
                        }
                    }
                    val message = when {
                        loading -> R.string.quick_backup_searching
                        loadError != null -> loadError
                        backups.isEmpty() -> R.string.quick_backup_empty
                        else -> R.string.quick_backup_browser_intro
                    }
                    message?.let {
                        Text(
                            stringResource(it),
                            modifier = Modifier.padding(horizontal = 20.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (loading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(20.dp))
                    }
                }
                itemsIndexed(backups, key = { _, entry -> entry.uri.toString() }) { index, entry ->
                    BackupEntryCard(
                        entry = entry,
                        featured = index == 0,
                        optical = latestExport?.outputData
                            ?.takeIf { it.getString(BackupCreateJob.RESULT_URI) == entry.uri.toString() }
                            ?.getBoolean(BackupCreateJob.RESULT_OPTICAL, false),
                        enabled = !restoring && !loading,
                        onOpen = { openBackup(entry.uri) },
                        onShare = { sharing = entry.uri },
                        onDelete = { deleting = entry },
                    )
                }
            }
        }

        sharing?.let { ShareBackupDialog(it, onDismiss = { sharing = null }) }
        deleting?.let { entry ->
            AlertDialog(
                onDismissRequest = { deleting = null },
                title = { Text(stringResource(R.string.backup_static_delete)) },
                text = {
                    Text(
                        stringResource(R.string.backup_static_delete_info, entry.name),
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                    )
                },
                dismissButton = {
                    TextButton(onClick = { deleting = null }) { Text(localized(MR.strings.action_cancel)) }
                },
                confirmButton = {
                    TextButton(
                        enabled = !restoring && !entry.automatic,
                        onClick = {
                            deleting = null
                            scope.launch {
                                val deleted = withContext(Dispatchers.IO) {
                                    runCatching {
                                        BackupExportStore.delete(context, entry.uri)
                                        BackupExportStore.list(context).none { it.uri == entry.uri }
                                    }.getOrDefault(false)
                                }
                                if (!deleted) {
                                    val error = R.string.backup_static_delete_error
                                    Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                                }
                                reload++
                            }
                        },
                    ) { Text(localized(MR.strings.action_delete), color = MaterialTheme.colorScheme.error) }
                },
            )
        }
    }
}

@Composable
private fun RestoreProgress(work: WorkInfo) {
    val total = work.progress.getInt("total", 0)
    val completed = work.progress.getInt("completed", 0)
    val percent = if (total > 0) (completed * 100L / total).toInt().coerceIn(0, 100) else null
    val errors = work.outputData.getInt("error_count", 0)
    val status = when {
        work.outputData.getBoolean(BackupRestoreJob.RESULT_CHANGED, false) ->
            stringResource(R.string.backup_static_changed)
        work.state == WorkInfo.State.FAILED -> stringResource(R.string.backup_static_restore_error)
        work.state == WorkInfo.State.CANCELLED -> stringResource(R.string.backup_static_restore_cancelled)
        work.state == WorkInfo.State.SUCCEEDED && errors > 0 ->
            stringResource(R.string.backup_static_restore_errors, errors)
        work.state == WorkInfo.State.SUCCEEDED -> stringResource(R.string.backup_static_restore_success)
        percent != null -> stringResource(R.string.backup_static_restore_progress, percent)
        else -> stringResource(R.string.backup_static_restore_busy)
    }
    Text(
        status,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.labelLarge,
        color = if (errors > 0 || work.state == WorkInfo.State.FAILED) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.primary
        },
    )
    if (!work.state.isFinished) {
        if (percent == null) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun BackupEntryCard(
    entry: BackupExportStore.Entry,
    featured: Boolean,
    optical: Boolean?,
    enabled: Boolean,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val date = if (entry.modifiedAt > 0) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(entry.modifiedAt))
    } else {
        stringResource(R.string.backup_static_date_unknown)
    }
    val size = entry.size.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) }
    val location = stringResource(
        if (entry.automatic) R.string.quick_backup_automatic else R.string.quick_backup_manual,
    )
    val isImage = entry.name.endsWith(".png", ignoreCase = true)
    var expanded by remember { mutableStateOf(false) }
    var preview by remember(entry.uri) { mutableStateOf(false) }
    if (preview) BeyondBackupDialog(entry.uri, optical = optical, onDismiss = { preview = false })
    Surface(
        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        onClick = onOpen,
        enabled = enabled,
        shape = MaterialTheme.shapes.large,
        color = if (featured) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isImage && entry.size in 1L..64L * 1024 * 1024) {
                val request = remember(context, entry.uri) {
                    ImageRequest.Builder(context).data(entry.uri).size(128)
                        .diskCachePolicy(CachePolicy.DISABLED)
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    modifier = Modifier.size(52.dp).clip(MaterialTheme.shapes.medium),
                )
            } else {
                Icon(
                    if (isImage) Icons.Outlined.Image else Icons.Outlined.Storage,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (featured) {
                    Text(
                        stringResource(R.string.quick_backup_latest_title),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                Text(date, style = MaterialTheme.typography.titleMedium)
                Text(
                    entry.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                )
                val format = if (isImage) "PNG" else "." + entry.name.substringAfterLast('.')
                Text(
                    listOfNotNull(format, size, location).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Box {
                IconButton(onClick = { expanded = true }, enabled = enabled) {
                    Icon(
                        Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.backup_static_more, entry.name),
                    )
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.quick_backup_inspect)) },
                        onClick = {
                            expanded = false
                            onOpen()
                        },
                    )
                    if (isImage) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.backup_static_preview)) },
                            leadingIcon = { Icon(Icons.Outlined.Visibility, contentDescription = null) },
                            onClick = {
                                expanded = false
                                preview = true
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.quick_backup_share)) },
                        leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                        onClick = {
                            expanded = false
                            onShare()
                        },
                    )
                    if (!entry.automatic) {
                        DropdownMenuItem(
                            text = {
                                Text(localized(MR.strings.action_delete), color = MaterialTheme.colorScheme.error)
                            },
                            leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                            onClick = {
                                expanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}
