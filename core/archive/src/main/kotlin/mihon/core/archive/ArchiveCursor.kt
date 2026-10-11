// Modified for Nyanime.
package mihon.core.archive

import me.zhanghai.android.libarchive.Archive
import java.io.Closeable
import java.nio.ByteBuffer
import me.zhanghai.android.libarchive.ArchiveEntry as NativeEntry

/** One sequential cursor over an archive. ArchiveInputStream serializes access to it. */
internal interface ArchiveCursor : Closeable {
    fun readData(destination: ByteBuffer)
    fun nextEntry(): ArchiveEntry?
}

internal class NativeArchiveCursor(buffer: Long, size: Long) : ArchiveCursor {
    private val archive = Archive.readNew()

    init {
        closeOnFailure {
            Archive.setCharset(archive, Charsets.UTF_8.name().toByteArray())
            Archive.readSupportFilterAll(archive)
            Archive.readSupportFormatAll(archive)
            Archive.readOpenMemoryUnsafe(archive, buffer, size)
        }
    }

    override fun readData(destination: ByteBuffer) {
        Archive.readData(archive, destination)
    }

    override fun nextEntry(): ArchiveEntry? {
        while (true) {
            val entry = Archive.readNextHeader(archive)
            if (entry == 0L) return null
            val name = NativeEntry.pathnameUtf8(entry) ?: NativeEntry.pathname(entry)?.decodeToString() ?: continue
            return ArchiveEntry(name, NativeEntry.filetype(entry) == NativeEntry.AE_IFREG)
        }
    }

    override fun close() {
        Archive.readFree(archive)
    }
}

/** Transfer ownership to the caller only when the operation succeeds. */
internal inline fun <T : Closeable, R> T.closeOnFailure(block: (T) -> R): R = try {
    block(this)
} catch (failure: Throwable) {
    try {
        close()
    } catch (releaseFailure: Throwable) {
        failure.addSuppressed(releaseFailure)
    }
    throw failure
}
