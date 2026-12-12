// Modified for Nyanime.
package eu.kanade.tachiyomi.data.backup.create

import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import eu.kanade.tachiyomi.data.backup.BackupExportStore
import eu.kanade.tachiyomi.data.backup.BackupFormat
import eu.kanade.tachiyomi.data.backup.BackupNotifier
import eu.kanade.tachiyomi.data.backup.BackupPlan
import eu.kanade.tachiyomi.data.backup.FirstBackupGate
import eu.kanade.tachiyomi.data.backup.backupWorkMutex
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreJob
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.isRunning
import eu.kanade.tachiyomi.util.system.setForegroundSafely
import eu.kanade.tachiyomi.util.system.workManager
import it.noire342.beyondcode.BeyondCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.backup.service.BackupPreferences
import tachiyomi.domain.storage.service.StorageManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

class BackupCreateJob(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    private val notifier = BackupNotifier(context)
    private val backupPreferences: BackupPreferences = Injekt.get()

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        backupWorkMutex.withLock { createBackup() }
    }

    private suspend fun createBackup(): Result {
        val isAutoBackup = inputData.getBoolean(IS_AUTO_BACKUP_KEY, true)
        val isPublicManualBackup = !isAutoBackup && inputData.getBoolean(PUBLIC_DOWNLOADS_KEY, false)
        val firstOnly = inputData.getBoolean(FIRST_ONLY_KEY, false)
        val destination = inputData.getString(LOCATION_URI_KEY)?.takeIf { it.isNotBlank() }?.toUri()
        var pendingUri: Uri? = null

        // A periodic request can already be queued while the guide cancels the schedule.
        if (isAutoBackup && backupPreferences.backupInterval().get() <= 0) return Result.success()
        if (isAutoBackup && BackupRestoreJob.isRunning(context)) return Result.retry()

        return try {
            val requested = inputData.getString(FORMAT_KEY)
            val options = BackupOptions.forRequest(inputData.getBooleanArray(OPTIONS_KEY))
            val format = if (requested == BackupFormat.BEYOND_CODE.name) {
                BackupFormat.BEYOND_CODE
            } else {
                BackupFormat.NYABK
            }
            val plan = BackupPlan.resolve(
                complete = FirstBackupGate.isComplete(context),
                automatic = isAutoBackup,
                firstOnly = firstOnly,
                options = options,
                format = format,
                nextArtwork = BeyondCode::randomArtwork,
            ) ?: return if (isAutoBackup || firstOnly) {
                Result.success()
            } else {
                Result.failure(workDataOf(RESULT_ERROR to "Completa prima la guida al backup."))
            }

            // After a process death, let the user choose a fresh destination or the low-memory retry.
            if (plan.first && runAttemptCount > 0) {
                return Result.failure(workDataOf(RESULT_ERROR to "Creazione del backup interrotta. Riprova."))
            }
            setForegroundSafely()
            setProgress(workDataOf(PROGRESS_PHASE to "preparing"))
            val uri = when {
                isPublicManualBackup -> BackupExportStore.createPending(context, plan.format).also { pendingUri = it }
                isAutoBackup -> getAutomaticBackupLocation()
                else -> destination
            } ?: throw IllegalStateException("Cartella backup non accessibile. Controlla Dati e archiviazione.")
            if (firstOnly && !isPublicManualBackup && !isAutoBackup) {
                // A restarted worker must never truncate or delete an earlier, populated document.
                check(
                    uri.scheme == "content" &&
                        context.contentResolver.openInputStream(uri)?.use { it.read() == -1 } == true,
                )
                pendingUri = uri
            }
            var optical = false
            val written = try {
                BackupCreator(context, isAutoBackup).backup(
                    uri,
                    plan.options,
                    plan.format,
                    plan.artwork,
                    nativeOnly = plan.useNativeEncoder(inputData.getBoolean(NATIVE_RETRY_KEY, false)),
                    onImage = { optical = it },
                ) {
                    setProgress(workDataOf(PROGRESS_PHASE to it))
                }.toUri()
            } catch (_: OutOfMemoryError) {
                // Memory can change between the preflight and the final decode on low-RAM devices.
                throw IOException("Memoria insufficiente durante la creazione del backup.")
            }
            currentCoroutineContext().ensureActive()
            val location = if (isPublicManualBackup) BackupExportStore.publish(context, written) else written
            pendingUri = null
            if (plan.first) FirstBackupGate.markPublished(context)
            if (isAutoBackup) {
                backupPreferences.autoBackupFailures().set(0)
                backupPreferences.autoBackupError().set("")
            } else {
                runCatching {
                    notifier.showBackupComplete(
                        location,
                        if (isPublicManualBackup) "Download/Nyanime" else null,
                        plan.format,
                    )
                }.onFailure { logcat(LogPriority.WARN, it) }
            }
            Result.success(
                workDataOf(
                    RESULT_URI to location.toString(),
                    RESULT_ARTWORK to plan.artwork,
                    RESULT_OPTICAL to optical,
                    RESULT_CUSTOM_LOCATION to (!isPublicManualBackup && !isAutoBackup),
                ),
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.ERROR, e)
            if (isAutoBackup) {
                val failures = backupPreferences.autoBackupFailures().get().coerceIn(0, 1000) + 1
                backupPreferences.autoBackupFailures().set(failures)
                val message = "Backup automatico non riuscito. " +
                    "Controlla lo spazio e l’accesso alla cartella in Dati e archiviazione."
                backupPreferences.autoBackupError().set(message)
                if (BackupRetention.shouldNotify(failures)) notifier.showBackupError(message)
            } else {
                notifier.showBackupError(e.message)
            }
            Result.failure(workDataOf(RESULT_ERROR to (e.message?.take(512) ?: "Backup non riuscito.")))
        } finally {
            pendingUri?.let { runCatching { BackupExportStore.delete(context, it) } }
            context.cancelNotification(Notifications.ID_BACKUP_PROGRESS)
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        return ForegroundInfo(
            Notifications.ID_BACKUP_PROGRESS,
            notifier.showBackupProgress().build(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
    }

    private fun getAutomaticBackupLocation(): Uri? {
        val storageManager = Injekt.get<StorageManager>()
        return storageManager.getAutomaticBackupsDirectory()?.uri
    }

    companion object {
        const val TAG_FIRST = "BackupCreator:first"
        const val PROGRESS_PHASE = "progress_phase"
        const val RESULT_URI = "result_uri"
        const val RESULT_ARTWORK = "result_artwork"
        const val RESULT_OPTICAL = "result_optical"
        const val RESULT_CUSTOM_LOCATION = "result_custom_location"
        const val RESULT_ERROR = "result_error"

        fun observeManual(context: Context) = context.workManager.getWorkInfosForUniqueWorkFlow(TAG_MANUAL)

        suspend fun cancelAutomatic(context: Context) {
            context.workManager.cancelUniqueWork(TAG_AUTO).result.await()
        }

        fun isManualJobRunning(context: Context): Boolean {
            return context.workManager.isRunning(TAG_MANUAL)
        }

        fun setupTask(context: Context, prefInterval: Int? = null) {
            val backupPreferences = Injekt.get<BackupPreferences>()
            val interval = prefInterval ?: backupPreferences.backupInterval().get()
            if (interval > 0) {
                val constraints = Constraints(
                    requiresBatteryNotLow = true,
                )

                val request = PeriodicWorkRequestBuilder<BackupCreateJob>(
                    interval.toLong(),
                    TimeUnit.HOURS,
                    10,
                    TimeUnit.MINUTES,
                )
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
                    .addTag(TAG_AUTO)
                    .setConstraints(constraints)
                    .setInputData(workDataOf(IS_AUTO_BACKUP_KEY to true))
                    .build()

                context.workManager.enqueueUniquePeriodicWork(TAG_AUTO, ExistingPeriodicWorkPolicy.UPDATE, request)
            } else {
                context.workManager.cancelUniqueWork(TAG_AUTO)
            }
        }

        fun startNow(
            context: Context,
            uri: Uri,
            options: BackupOptions = BackupOptions.complete(),
            format: BackupFormat = BackupFormat.BEYOND_CODE,
        ) {
            enqueue(context, uri, options, format, firstOnly = false)
        }

        fun startNow(
            context: Context,
            options: BackupOptions = BackupOptions.complete(),
            format: BackupFormat = BackupFormat.BEYOND_CODE,
        ) {
            enqueue(context, null, options, format, firstOnly = false)
        }

        suspend fun startFirst(
            context: Context,
            destination: Uri? = null,
            nativeOnly: Boolean = false,
        ): UUID = withContext(Dispatchers.IO) {
            val manager = context.workManager
            val active = manager.getWorkInfosForUniqueWork(TAG_MANUAL).get().firstOrNull { !it.state.isFinished }
            if (active != null) return@withContext active.id
            val id = enqueue(
                context,
                destination,
                BackupOptions.complete(),
                BackupFormat.BEYOND_CODE,
                firstOnly = true,
                nativeOnly = nativeOnly,
            )
            // KEEP may have elected another request during the enqueue.
            manager.getWorkInfoById(id).get()?.id
                ?: manager.getWorkInfosForUniqueWork(TAG_MANUAL).get().first { !it.state.isFinished }.id
        }

        private fun enqueue(
            context: Context,
            destination: Uri?,
            options: BackupOptions,
            format: BackupFormat,
            firstOnly: Boolean,
            nativeOnly: Boolean = false,
        ): UUID {
            val request = OneTimeWorkRequestBuilder<BackupCreateJob>()
                .addTag(TAG_MANUAL)
                .apply { if (firstOnly) addTag(TAG_FIRST) }
                .setInputData(
                    workDataOf(
                        IS_AUTO_BACKUP_KEY to false,
                        PUBLIC_DOWNLOADS_KEY to (destination == null),
                        LOCATION_URI_KEY to destination?.toString().orEmpty(),
                        OPTIONS_KEY to options.asBooleanArray(),
                        FORMAT_KEY to format.name,
                        FIRST_ONLY_KEY to firstOnly,
                        NATIVE_RETRY_KEY to nativeOnly,
                    ),
                )
                .build()
            context.workManager.enqueueUniqueWork(TAG_MANUAL, ExistingWorkPolicy.KEEP, request)
            return request.id
        }
    }
}

private const val TAG_AUTO = "BackupCreator"
private const val TAG_MANUAL = "$TAG_AUTO:manual"

private const val IS_AUTO_BACKUP_KEY = "is_auto_backup" // Boolean
private const val LOCATION_URI_KEY = "location_uri" // String
private const val PUBLIC_DOWNLOADS_KEY = "public_downloads" // Boolean
private const val OPTIONS_KEY = "options" // BooleanArray
private const val FORMAT_KEY = "backup_format"
private const val FIRST_ONLY_KEY = "first_only"
private const val NATIVE_RETRY_KEY = "first_native_retry"
