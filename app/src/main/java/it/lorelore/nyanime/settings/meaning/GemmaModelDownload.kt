package it.lorelore.nyanime.settings.meaning

import android.content.Context
import android.os.Process
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

class GemmaModelDownload(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val assets = files(applicationContext)
        try {
            assets.whenIdle { download(assets) } ?: Result.retry()
        } catch (_: IOException) {
            Result.failure()
        }
    }

    private suspend fun download(assets: GemmaFiles): Result {
        val destination = assets.model
        val directory = checkNotNull(destination.parentFile)
        if (!supported() || !directory.mkdirs() && !directory.isDirectory) return Result.failure()
        assets.clearPartials()
        if (directory.usableSpace < MODEL_BYTES + 32L * 1024L * 1024L) {
            return Result.failure(workDataOf(ERROR to STORAGE))
        }
        val staging = File(directory, "$id.part")
        return try {
            val transfer = GemmaTransfer(MODEL_BYTES, MODEL_SHA256) {
                URI.create(MODEL_URL).toURL().openConnection() as HttpURLConnection
            }
            val verified = transfer.download(staging) { progress ->
                setProgress(workDataOf(PROGRESS to progress))
            }
            currentCoroutineContext().ensureActive()
            if (!verified) return Result.failure(workDataOf(ERROR to INTEGRITY))
            Files.move(
                staging.toPath(),
                destination.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
            Result.success()
        } finally {
            staging.delete()
        }
    }

    internal companion object {
        const val WORK = "settings_embedding_gemma"
        const val PROGRESS = "progress"
        const val ERROR = "error"
        const val STORAGE = "storage"
        const val INTEGRITY = "integrity"
        const val MODEL_BYTES = 164_626_432L
        private const val MODEL_REVISION = "9be6e8b90982095dc05c2bd162e4b954ee4dbac7"
        private const val MODEL_URL =
            "https://huggingface.co/litert-community/embeddinggemma-2-text-270m-litert-lm/resolve/" +
                "$MODEL_REVISION/embeddinggemma-2-text-270m.litertlm"
        private const val MODEL_SHA256 = "2d079ee2f6f066b1f368e8d7c819f55214eaef1d0513b312321901f30ab286fb"

        fun supported(): Boolean = Process.is64Bit()
        fun files(context: Context) = GemmaFiles(context.noBackupFilesDir, context.cacheDir)
        fun installed(context: Context): Boolean = supported() && files(context).model.length() == MODEL_BYTES

        fun verify(file: File): Boolean {
            if (file.length() != MODEL_BYTES) return false
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(128 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().toHexString() == MODEL_SHA256
        }

        fun enqueue(context: Context) {
            val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val request = OneTimeWorkRequestBuilder<GemmaModelDownload>().setConstraints(constraints).build()
            context.workManager.enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, request)
        }
    }
}
