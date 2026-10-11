package it.lorelore.nyanime.settings.meaning

import java.io.File
import java.io.RandomAccessFile
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/** Only the model and its own derived data belong to this component. */
internal class GemmaFiles(noBackup: File, cacheRoot: File) {
    private val directory = File(noBackup, "settings-search")
    internal val lockFile = File(noBackup, "settings-search.lock")
    val model = File(directory, "embeddinggemma-2-text-270m.litertlm")
    val index = File(directory, "index-v1.bin")
    val cache = File(cacheRoot, "settings-embeddings")

    // Both AtomicFile implementations can leave auxiliary files after a process death.
    private val indexFiles = listOf(index, File(index.path + ".bak"), File(index.path + ".new"))

    /**
     * The embedding service runs in a separate process. Never wait for a running inference or
     * transfer to finish on behalf of a cleanup request. Keep the empty lock outside the data
     * directory so a cleanup cannot replace the lock while it is held.
     */
    internal inline fun <T> whenIdle(action: () -> T): T? {
        if (!inUse.compareAndSet(false, true)) return null
        try {
            return RandomAccessFile(lockFile, "rw").use { file ->
                val lease = file.channel.tryLock() ?: return null
                lease.use { action() }
            }
        } finally {
            inUse.set(false)
        }
    }

    fun hasData(): Boolean =
        model.exists() || cache.exists() || indexFiles.any(File::exists) || partials().isNotEmpty()

    private fun partials() = directory.listFiles { file ->
        PARTIAL.matches(file.name) && file.isFile
    }.orEmpty()

    /** Called under whenIdle. A cancellation never authorizes removal of a published model or index. */
    fun clearPartials(cancelled: Set<UUID>? = null): Boolean {
        var clean = true
        for (file in partials()) {
            if (cancelled != null && UUID.fromString(file.nameWithoutExtension) !in cancelled) continue
            if (!file.delete() && file.exists()) clean = false
        }
        return clean
    }

    fun remove(): Boolean {
        if (model.exists() && !model.delete()) return false
        val derived = clearDerived()
        return clearPartials() && derived
    }

    fun clearDerived(): Boolean {
        var clean = true
        for (file in indexFiles) {
            if (file.exists() && !file.delete()) clean = false
        }
        if (cache.exists() && !cache.deleteRecursively()) clean = false
        return clean
    }

    internal companion object {
        // Avoid overlapping FileChannel locks from more than one caller in the same process.
        internal val inUse = AtomicBoolean(false)
        val PARTIAL = Regex("[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}\\.part")
    }
}
