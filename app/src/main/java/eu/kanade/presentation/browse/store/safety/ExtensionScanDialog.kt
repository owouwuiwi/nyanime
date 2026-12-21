package eu.kanade.presentation.browse.store.safety

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.extensionsafety.VirusTotalResult
import eu.kanade.tachiyomi.data.extensionsafety.VirusTotalService
import eu.kanade.tachiyomi.data.extensionsafety.VirusTotalStatus
import eu.kanade.tachiyomi.data.extensionstore.ExtensionScanApk
import eu.kanade.tachiyomi.data.extensionstore.ExtensionScanPreparer
import eu.kanade.tachiyomi.data.extensionstore.ExtensionScanTarget
import eu.kanade.tachiyomi.data.extensionstore.StoreApkRevision
import eu.kanade.tachiyomi.data.extensionstore.StoreEntry
import eu.kanade.tachiyomi.data.extensionstore.canScanApk
import eu.kanade.tachiyomi.data.extensionstore.scanInstalled
import eu.kanade.tachiyomi.data.imported.LocalApkImport
import eu.kanade.tachiyomi.util.system.openInBrowser
import kotlinx.coroutines.CancellationException
import java.text.DateFormat
import java.util.Date

@Composable
internal fun StoreScanActions(entry: StoreEntry) {
    val context = LocalContext.current
    val service = remember(context) { VirusTotalService.get(context) }
    val status by service.status.collectAsStateWithLifecycle()
    if (status != VirusTotalStatus.ENABLED) return
    for (target in ExtensionScanTarget.entries) {
        if (!entry.canScanApk(target)) continue
        val title = when (target) {
            ExtensionScanTarget.INSTALLED -> R.string.vt_check_installed
            ExtensionScanTarget.CANDIDATE -> R.string.vt_check_available
        }
        val installed = entry.scanInstalled()
        val version = when (target) {
            ExtensionScanTarget.INSTALLED -> installed?.versionName
            ExtensionScanTarget.CANDIDATE -> entry.candidateVersionName
        }
        val displayName = listOfNotNull(entry.name, version?.takeIf(String::isNotBlank)).joinToString(" · ")
        val revision = StoreApkRevision.from(entry, includeBridge = true)
        key(entry.id, installed, entry.importedRecord, revision, target) {
            ExtensionScanButton(service, displayName, stringResource(title)) { preparer, block ->
                preparer.withApk(entry, target, block)
            }
        }
    }
}

@Composable
internal fun LocalScanAction(candidate: LocalApkImport) {
    val context = LocalContext.current
    val service = remember(context) { VirusTotalService.get(context) }
    val status by service.status.collectAsStateWithLifecycle()
    if (status != VirusTotalStatus.ENABLED) return
    key(candidate) {
        val label = stringResource(R.string.vt_check_local)
        val manifest = candidate.record.manifest
        ExtensionScanButton(service, "${manifest.name} · ${manifest.versionName}", label) { preparer, block ->
            preparer.withApk(candidate, block)
        }
    }
}

@Composable
private fun ExtensionScanButton(
    service: VirusTotalService,
    name: String,
    label: String,
    prepare: suspend (ExtensionScanPreparer, suspend (ExtensionScanApk) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text(label) }
    if (!open) return
    val session = remember { ExtensionScanSession() }
    val display by session.display.collectAsStateWithLifecycle()
    LaunchedEffect(session) {
        try {
            prepare(ExtensionScanPreparer(context)) { session.run(it, service) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            session.fileError()
        }
    }
    ExtensionScanDialog(name, display, session::request, onClose = { open = false })
}

@Composable
private fun ExtensionScanDialog(
    name: String,
    display: ScanDisplay,
    request: (ScanAction) -> Unit,
    onClose: () -> Unit,
) {
    val ready = display as? ScanDisplay.Ready
    val action = ready?.action
    val report = ready?.result as? VirusTotalResult.Report
    val context = LocalContext.current
    var authorized by remember(action) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Text(stringResource(if (ready?.sharingPrompt == true) R.string.vt_upload_title else R.string.vt_name))
        },
        text = {
            key(display) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        name,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    when (display) {
                        ScanDisplay.Preparing -> {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(stringResource(R.string.vt_preparing))
                        }
                        ScanDisplay.FileError -> Text(stringResource(R.string.vt_file_error))
                        is ScanDisplay.Ready -> ScanDetails(display)
                    }
                    if (action == ScanAction.SHARE_FILE) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .toggleable(authorized, role = Role.Checkbox) { authorized = it },
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = authorized, onCheckedChange = null)
                            Text(stringResource(R.string.vt_upload_authority))
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (action != null) {
                val label = when (action) {
                    ScanAction.LOOK_UP -> R.string.vt_lookup
                    ScanAction.REVIEW_FILE -> R.string.vt_review_file
                    ScanAction.SHARE_FILE -> R.string.vt_confirm_upload
                    ScanAction.CHECK_PROGRESS -> R.string.vt_progress
                }
                Button(
                    enabled = action != ScanAction.SHARE_FILE || authorized,
                    onClick = { request(action) },
                ) {
                    Text(stringResource(label))
                }
            } else if (report != null) {
                TextButton(onClick = {
                    context.openInBrowser(
                        "https://www.virustotal.com/gui/file/${ready.fingerprint}/detection",
                        forceDefaultBrowser = true,
                    )
                }) {
                    Text(stringResource(R.string.vt_open_report))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onClose) {
                val label = if (ready?.sharingPrompt == true) R.string.extensions_cancel else R.string.action_close
                Text(stringResource(label))
            }
        },
    )
}

@Composable
private fun ScanDetails(state: ScanDisplay.Ready) {
    val result = state.result
    when {
        state.busy -> {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(if (state.sharingPrompt) R.string.vt_sending else R.string.vt_request))
        }
        state.sharingPrompt -> {
            Text(stringResource(R.string.vt_upload_warning), fontWeight = FontWeight.SemiBold)
        }
        result is VirusTotalResult.Report -> VirusTotalReport(result)
        else -> Text(scanMessage(state))
    }
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val size = Formatter.formatShortFileSize(LocalContext.current, state.bytes)
            Text("SHA-256 · $size", style = MaterialTheme.typography.labelLarge)
            Text(
                state.fingerprint.chunked(8).joinToString(" "),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Composable
private fun VirusTotalReport(result: VirusTotalResult.Report) {
    val warning = result.malicious > 0 || result.suspicious > 0
    Text(
        stringResource(if (warning) R.string.vt_detections else R.string.vt_no_detections),
        color = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Bold,
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ReportCount(stringResource(R.string.vt_engines), result.engines)
        ReportCount(stringResource(R.string.vt_malicious), result.malicious)
        ReportCount(stringResource(R.string.vt_suspicious), result.suspicious)
        if (result.withoutVerdict > 0) {
            ReportCount(stringResource(R.string.vt_without_verdict), result.withoutVerdict)
        }
    }
    val locale = LocalConfiguration.current.locales[0]
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
        .format(Date(result.analyzedAtMillis))
    Text(stringResource(R.string.vt_analyzed, date), style = MaterialTheme.typography.bodySmall)
    Text(stringResource(R.string.vt_not_guaranteed))
}

@Composable
private fun ReportCount(label: String, count: Int) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, Modifier.weight(1f))
        Text(count.toString(), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun scanMessage(state: ScanDisplay.Ready): String {
    val message = when (val result = state.result) {
        null -> R.string.vt_lookup_disclosure
        VirusTotalResult.Disabled -> R.string.vt_off
        VirusTotalResult.Denied -> R.string.vt_denied
        VirusTotalResult.InvalidFile -> R.string.vt_file_error
        VirusTotalResult.InvalidResponse, VirusTotalResult.Inconclusive -> R.string.vt_inconclusive
        VirusTotalResult.ConfirmationRequired -> R.string.vt_no_confirmation
        VirusTotalResult.FileTooLarge -> R.string.vt_too_large
        VirusTotalResult.NotFound -> when {
            state.attemptedUpload -> R.string.vt_unavailable
            state.canShare -> R.string.vt_not_found
            else -> R.string.vt_too_large
        }
        VirusTotalResult.NetworkError -> if (state.attemptedUpload) R.string.vt_interrupted else R.string.vt_network
        is VirusTotalResult.Quota -> {
            result.retryAfterSeconds?.let { return stringResource(R.string.vt_retry_after, it) }
            R.string.vt_quota
        }
        VirusTotalResult.Pending, is VirusTotalResult.Submitted -> R.string.vt_waiting
        is VirusTotalResult.Report -> error("Reports have a dedicated view")
    }
    return stringResource(message)
}
