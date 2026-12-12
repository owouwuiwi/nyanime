package eu.kanade.tachiyomi.data.backup

import android.content.Context
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import kotlinx.coroutines.sync.Mutex
import java.io.File

/**
 * This directory is separate from the preferences, files, no_backup and database
 * roots copied by identity migration. The application also disables Auto Backup.
 * Binding the marker to firstInstallTime additionally rejects copied state on a new install.
 */
object FirstBackupGate {
    private fun marker(context: Context, kind: String = "verified-tree"): File {
        @Suppress("DEPRECATION")
        val installed = context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        return File(context.getDir("beyond_code", Context.MODE_PRIVATE), "$kind-v1-$installed")
    }

    fun isComplete(context: Context): Boolean = marker(context).isFile

    fun isPresented(context: Context): Boolean = marker(context, "presented").isFile

    fun markPresented(context: Context) {
        val target = marker(context, "presented")
        check(target.createNewFile() || target.isFile)
    }

    fun step(context: Context): Int = (2 downTo 1).firstOrNull { marker(context, "step-$it").isFile } ?: 0

    fun saveStep(context: Context, step: Int) {
        require(step in 0..2)
        if (step > 0) marker(context, "step-$step").createNewFile()
        for (next in step + 1..2) marker(context, "step-$next").delete()
    }

    internal fun markPublished(context: Context) {
        val target = marker(context)
        check(target.createNewFile() || target.isFile)
    }
}

internal data class BackupPlan(
    val options: BackupOptions,
    val format: BackupFormat,
    val artwork: Int,
    val first: Boolean,
) {
    // A retry changes only the encoder. A pending or stale request cannot narrow the first copy.
    fun useNativeEncoder(retry: Boolean): Boolean = first && retry

    companion object {
        const val TREE_OF_LIFE = 10

        fun resolve(
            complete: Boolean,
            automatic: Boolean,
            firstOnly: Boolean,
            options: BackupOptions,
            format: BackupFormat,
            nextArtwork: () -> Int,
        ): BackupPlan? = when {
            // Old WorkManager requests have no firstOnly key. Neither those nor a periodic
            // job may consume the onboarding confirmation or change a pending legacy URI.
            !complete && (automatic || !firstOnly) -> null
            firstOnly && complete -> null
            !complete -> BackupPlan(
                BackupOptions.complete(),
                BackupFormat.BEYOND_CODE,
                TREE_OF_LIFE,
                first = true,
            )
            automatic || format == BackupFormat.BEYOND_CODE ->
                BackupPlan(options, BackupFormat.BEYOND_CODE, nextArtwork(), first = false)
            else -> BackupPlan(options, BackupFormat.NYABK, -1, first = false)
        }
    }
}

/** Don't create a snapshot during a restore, and serialize automatic and manual exports. */
internal val backupWorkMutex = Mutex()
