package eu.kanade.tachiyomi.data.rin

import android.content.Context
import androidx.work.WorkerParameters
import eu.kanade.tachiyomi.data.imported.ImportedApkUpdateWorker

// Existing WorkManager jobs retain the worker class name across upgrades.
class RinUpdateWorker(context: Context, parameters: WorkerParameters) : ImportedApkUpdateWorker(context, parameters)
