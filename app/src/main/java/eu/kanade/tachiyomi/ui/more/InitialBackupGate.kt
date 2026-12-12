package eu.kanade.tachiyomi.ui.more

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.work.WorkInfo
import eu.kanade.presentation.more.settings.screen.data.BackupBrowserScreen
import eu.kanade.presentation.more.settings.screen.data.RestoreBackupScreen
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.Navigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.util.DefaultNavigatorScreenTransition
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.backup.BackupExportStore
import eu.kanade.tachiyomi.data.backup.FirstBackupGate
import eu.kanade.tachiyomi.data.backup.create.BackupCreateJob
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.core.common.preference.Preference
import tachiyomi.domain.backup.service.BackupPreferences
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.Serializable

private class BackupHost(
    val step: Int,
    val presented: Boolean,
    val pendingBackup: String?,
    val onBackupOpened: (String) -> Unit,
    val onVerified: () -> Unit,
)

private val LocalBackupHost = staticCompositionLocalOf<BackupHost> { error("Missing backup host") }

internal suspend fun verifiedFirstBackup(
    context: Context,
    state: WorkInfo.State? = null,
): Boolean = withContext(Dispatchers.IO) {
    if (state != null && state != WorkInfo.State.SUCCEEDED) return@withContext false
    try {
        FirstBackupGate.isComplete(context)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        false
    }
}

/** A killed worker can finish before the guide reattaches to WorkManager. */
internal fun interruptedFirstBackup(state: WorkInfo.State, tags: Set<String>): Boolean =
    BackupCreateJob.TAG_FIRST in tags && (state == WorkInfo.State.FAILED || state == WorkInfo.State.CANCELLED)

/** An installation-local check, independent of restored preferences and the welcome version. */
@Composable
internal fun InitialBackupGate(
    onReady: () -> Unit,
    pendingBackup: String?,
    onBackupOpened: (String) -> Unit,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    var complete by remember { mutableStateOf<Boolean?>(null) }
    var progress by remember { mutableStateOf(0 to false) }
    LaunchedEffect(context) {
        if (verifiedFirstBackup(context)) {
            complete = true
        } else {
            progress = withContext(Dispatchers.IO) {
                try {
                    FirstBackupGate.step(context).coerceIn(0, 2) to FirstBackupGate.isPresented(context)
                } catch (_: Exception) {
                    0 to false
                }
            }
            complete = false
        }
    }
    when (complete) {
        null -> LoadingScreen()
        true -> content()
        false -> {
            LaunchedEffect(Unit) { onReady() }
            val root = remember { FirstBackupScreen() }
            val host = BackupHost(progress.first, progress.second, pendingBackup, onBackupOpened) { complete = true }
            CompositionLocalProvider(LocalBackupHost provides host) {
                Navigator(root) { navigator -> DefaultNavigatorScreenTransition(navigator) }
            }
        }
    }
}

private object NewBackupPng : ActivityResultContracts.CreateDocument("image/png") {
    override fun createIntent(context: Context, input: String): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

internal suspend fun preserveEmptyDestination(context: Context, destination: Uri) = withContext(Dispatchers.IO) {
    require(destination.scheme == "content")
    val resolver = context.contentResolver
    // Some providers implement CreateDocument by returning a pre-existing URI.
    // Refuse to hand a populated document to a writer, even after a process restart.
    check(resolver.openInputStream(destination)?.use { it.read() == -1 } == true)
    resolver.takePersistableUriPermission(
        destination,
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
    )
}

private data class FirstSaveRequest(
    val nativeOnly: Boolean,
    val chooseLocation: Boolean,
    val disableAutomatic: Boolean = false,
) : Serializable

internal suspend fun applyFirstBackupSchedule(
    interval: Preference<Int>,
    disableAutomatic: Boolean,
    cancelAutomatic: suspend () -> Unit,
) {
    if (!disableAutomatic || interval.get() <= 0) return
    // A periodic worker that was already queued must see the disabled interval before cancellation.
    interval.set(0)
    cancelAutomatic()
}

private class FirstBackupScreen : Screen() {
    @Composable
    override fun Content() {
        val activity = LocalContext.current as? ComponentActivity
        val context = LocalContext.current.applicationContext
        val host = LocalBackupHost.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val interval = remember { Injekt.get<BackupPreferences>().backupInterval() }
        val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        LaunchedEffect(dark) {
            val transparent = android.graphics.Color.TRANSPARENT
            val style = if (dark) {
                SystemBarStyle.dark(transparent)
            } else {
                SystemBarStyle.light(transparent, android.graphics.Color.BLACK)
            }
            activity?.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        }

        val exports by remember(context) { BackupCreateJob.observeManual(context) }.collectAsState(initial = null)
        val imports by remember(context) { BackupRestoreJob.observe(context) }.collectAsState(initial = null)
        val active = exports?.firstOrNull { !it.state.isFinished }
        val restoring = imports?.any { !it.state.isFinished } == true
        val interrupted = exports?.any { interruptedFirstBackup(it.state, it.tags) } == true
        var step by rememberSaveable { mutableStateOf(host.step) }
        var presented by rememberSaveable { mutableStateOf(host.presented) }
        var savingStep by remember { mutableStateOf(false) }
        fun goTo(next: Int) {
            if (savingStep) return
            savingStep = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { FirstBackupGate.saveStep(context, next) }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    // A storage error must not prevent using the alternate document picker.
                } finally {
                    savingStep = false
                }
                step = next
            }
        }
        var exporting by remember { mutableStateOf(false) }
        var review by remember { mutableStateOf<FirstSaveRequest?>(null) }
        // Only a confirmed request can continue through an Android picker or permission prompt.
        var pending by rememberSaveable { mutableStateOf<FirstSaveRequest?>(null) }
        var selectedFile by rememberSaveable { mutableStateOf(false) }
        var retryNative by rememberSaveable { mutableStateOf(false) }
        var optical by remember { mutableStateOf(false) }
        var beforeRestore by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
        val returnedImport = beforeRestore?.let { previous ->
            imports?.lastOrNull { it.state.isFinished && it.id.toString() !in previous }
        }
        val restored = returnedImport?.let {
            it.state == WorkInfo.State.SUCCEEDED && it.outputData.getInt("error_count", -1) == 0
        }
        var workId by rememberSaveable { mutableStateOf<String?>(null) }
        var failure by rememberSaveable { mutableStateOf<Int?>(null) }
        // Never restore permission to enter the app from an Activity state bundle.
        var verified by remember { mutableStateOf(false) }
        var preview by remember { mutableStateOf<Uri?>(null) }
        val tracked = exports?.firstOrNull { it.id.toString() == workId }
        val writing = exporting || workId != null || (step == 2 && active != null)
        val busy = savingStep ||
            exports == null ||
            imports == null ||
            active != null ||
            writing ||
            restoring ||
            pending != null

        // A separate document or watch activity may have completed the same guide.
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            if (!verified && !busy) {
                scope.launch {
                    if (verifiedFirstBackup(context)) host.onVerified()
                }
            }
        }
        LaunchedEffect(active?.id, step) {
            // A pre-upgrade manual job must not advance a guide the user has not read.
            if (active != null && step == 2 && BackupCreateJob.TAG_FIRST in active.tags) {
                workId = active.id.toString()
            }
        }
        LaunchedEffect(workId, tracked?.state, exports != null) {
            if (workId == null || exports == null || tracked?.state?.isFinished == false) return@LaunchedEffect
            // WorkManager may publish the first list after enqueue returns, or prune a completed job.
            if (tracked == null) delay(3_000)
            verified = verifiedFirstBackup(context, tracked?.state)
            if (verified) {
                val output = tracked?.outputData
                preview = output?.getString(BackupCreateJob.RESULT_URI)?.let(Uri::parse)
                optical = output?.getBoolean(BackupCreateJob.RESULT_OPTICAL, false) == true
                selectedFile = output?.getBoolean(BackupCreateJob.RESULT_CUSTOM_LOCATION, selectedFile) ?: selectedFile
            } else {
                retryNative = true
                failure = R.string.tree_backup_failed
            }
            workId = null
        }

        fun start(request: FirstSaveRequest, destination: Uri?) {
            if (step != 2 || active != null || writing || verified || restoring || exporting) return
            if (request.chooseLocation != (destination != null)) return
            exporting = true
            failure = null
            selectedFile = destination != null
            scope.launch {
                try {
                    if (verifiedFirstBackup(context)) {
                        verified = true
                        return@launch
                    }
                    if (destination != null) preserveEmptyDestination(context, destination)
                    try {
                        applyFirstBackupSchedule(interval, request.disableAutomatic) {
                            BackupCreateJob.cancelAutomatic(context)
                        }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        failure = R.string.tree_backup_auto_failed
                        return@launch
                    }
                    workId = BackupCreateJob.startFirst(
                        context,
                        destination,
                        nativeOnly = request.nativeOnly,
                    ).toString()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    retryNative = true
                    failure = R.string.tree_backup_failed
                } finally {
                    exporting = false
                }
            }
        }

        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
            val request = pending
            pending = null
            if (allowed && request != null) start(request, null) else failure = R.string.tree_backup_denied
        }
        val document = rememberLauncherForActivityResult(NewBackupPng) { uri ->
            val request = pending
            pending = null
            if (uri != null && request != null) start(request, uri) else failure = R.string.tree_backup_cancelled
        }

        fun requestSave(request: FirstSaveRequest) {
            if (busy || verified || step != 2) return
            if (request.chooseLocation) {
                try {
                    pending = request
                    document.launch("Nyanime_Beyond_${System.currentTimeMillis()}.png")
                } catch (_: android.content.ActivityNotFoundException) {
                    pending = null
                    failure = R.string.tree_backup_no_picker
                } catch (_: SecurityException) {
                    pending = null
                    failure = R.string.tree_backup_no_picker
                }
            } else {
                val write = Manifest.permission.WRITE_EXTERNAL_STORAGE
                if (BackupExportStore.requiresLegacyStoragePermission() &&
                    ContextCompat.checkSelfPermission(context, write) != PackageManager.PERMISSION_GRANTED
                ) {
                    try {
                        pending = request
                        permission.launch(write)
                    } catch (_: SecurityException) {
                        pending = null
                        failure = R.string.tree_backup_denied
                    }
                } else {
                    start(request, null)
                }
            }
        }

        review?.let { request ->
            if (step == 2 && !busy && !verified) {
                val hours by interval.collectAsState()
                FirstBackupConfirmation(
                    automaticHours = hours,
                    chooseLocation = request.chooseLocation,
                    onDismiss = { review = null },
                    onConfirm = { disableAutomatic ->
                        review = null
                        requestSave(request.copy(disableAutomatic = disableAutomatic))
                    },
                )
            }
        }

        BackHandler(enabled = navigator.lastItem === this) {
            if (step > 0 && !writing && !restoring && !verified) {
                goTo(step - 1)
            } else {
                activity?.finish()
            }
        }
        // Retrying changes only the encoder, even when the user picks a different folder.
        fun reviewSave(chooseLocation: Boolean) {
            review = FirstSaveRequest(nativeOnly = retryNative || interrupted, chooseLocation = chooseLocation)
        }

        val incoming = host.pendingBackup
        FirstBackupPresentation(
            step = step,
            presented = presented,
            preview = preview,
            optical = optical,
            restored = restored,
            onPresented = {
                presented = true
                scope.launch(Dispatchers.IO) {
                    try {
                        FirstBackupGate.markPresented(context)
                    } catch (_: Exception) {
                        // rememberSaveable still avoids replays across configuration changes.
                    }
                }
            },
            writing = writing,
            restoring = restoring,
            verified = verified,
            busy = busy,
            selectedFile = selectedFile,
            incoming = incoming != null,
            failure = failure ?: R.string.tree_backup_failed.takeIf { interrupted },
            onContinue = {
                when {
                    verified && !busy -> host.onVerified()
                    step < 2 && !busy -> goTo(step + 1)
                    !busy -> reviewSave(chooseLocation = false)
                }
            },
            onChooseFile = { reviewSave(chooseLocation = true) },
            onRestore = {
                beforeRestore = ArrayList(imports.orEmpty().map { it.id.toString() })
                if (incoming != null) {
                    navigator.push(RestoreBackupScreen(incoming))
                    host.onBackupOpened(incoming)
                } else {
                    navigator.push(BackupBrowserScreen())
                }
            },
        )
    }
}
