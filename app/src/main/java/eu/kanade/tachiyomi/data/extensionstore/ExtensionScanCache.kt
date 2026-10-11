package eu.kanade.tachiyomi.data.extensionstore

import eu.kanade.tachiyomi.extension.ExtensionPackageArchive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.InputStream

/** Valid only during withApk. The consumer never needs the original path, URI or catalogue. */
internal class ExtensionScanApk internal constructor(val file: File, val sha256: String, val size: Long)

/** All scans run in the main app process. Protect active copies even across independent Store dialogs. */
internal class ExtensionScanCache(private val cacheDir: File) {
    private fun directory(): File {
        val dir = File(cacheDir.canonicalFile, "extension-scans")
        check(dir.canonicalFile == dir)
        return dir
    }

    fun prune() = synchronized(active) {
        directory().listFiles().orEmpty().filter {
            it !in active && it.name.startsWith("scan-") && it.extension == "apk" && it.isFile
        }.forEach { remove(it) }
    }

    suspend fun <T> withApk(
        copy: suspend (File) -> Unit,
        verify: suspend (ExtensionScanApk) -> Unit,
        block: suspend (ExtensionScanApk) -> T,
    ): T {
        val file = synchronized(active) {
            prune()
            val dir = directory()
            check(dir.mkdirs() || dir.isDirectory)
            File.createTempFile("scan-", ".apk", dir).also { active.add(it) }
        }
        try {
            copy(file)
            currentCoroutineContext().ensureActive()
            val size = file.length()
            require(size in 1..ExtensionPackageArchive.MAX_BYTES)
            val apk = ExtensionScanApk(file, ExtensionPackageArchive.sha256(file), size)
            verify(apk)
            currentCoroutineContext().ensureActive()
            return block(apk)
        } finally {
            synchronized(active) {
                active.remove(file)
                remove(file)
            }
        }
    }

    private fun remove(file: File) {
        if (file.delete() || !file.exists()) return
        // Windows JVM tests cannot unlink a read-only file. Android can unlink it directly.
        if (File.separatorChar == '\\' && file.canonicalFile == file) file.setWritable(true)
        check(file.delete() || !file.exists())
    }

    private companion object {
        val active = mutableSetOf<File>()
    }
}

internal suspend fun File.writeScanCopy(
    input: InputStream,
    length: Long,
    limit: Long = ExtensionPackageArchive.MAX_BYTES,
) {
    require(length == -1L || length in 1..limit)
    outputStream().use { output ->
        // Only this already-open descriptor may write to the snapshot.
        check(setReadOnly())
        val buffer = ByteArray(32 * 1024)
        var size = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = input.read(buffer)
            if (read < 0) break
            size += read
            require(read > 0 && size <= limit && (length == -1L || size <= length))
            output.write(buffer, 0, read)
        }
        require(size > 0L && (length == -1L || size == length))
    }
}
