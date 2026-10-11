// Modified for Nyanime.
package mihon.core.archive

import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import java.io.Closeable
import java.io.IOException
import java.io.InputStream

class ArchiveReader internal constructor(private val source: ArchiveSource) : Closeable {
    constructor(pfd: ParcelFileDescriptor) : this(MappedArchive(pfd))

    private val lock = Any()
    private var streams: MutableSet<ArchiveInputStream>? = mutableSetOf()

    fun <T> useEntries(block: (Sequence<ArchiveEntry>) -> T): T = openStream().use {
        block(generateSequence { it.getNextEntry() })
    }

    fun getInputStream(entryName: String): InputStream? = openStream().closeOnFailure { stream ->
        while (true) {
            val entry = stream.getNextEntry() ?: break
            if (entry.name == entryName) return@closeOnFailure stream
        }
        stream.close()
        null
    }

    private fun openStream(): ArchiveInputStream = synchronized(lock) {
        val active = streams ?: throw IOException("Archive reader is closed")
        val stream = ArchiveInputStream(source.openCursor()) { closed ->
            synchronized(lock) { streams?.remove(closed) }
        }
        active.add(stream)
        stream
    }

    override fun close() {
        // Detach under the reader lock, then wait for each cursor without holding that lock.
        // Each stream may be finishing a native read or notifying us of a concurrent close.
        val active = synchronized(lock) {
            val current = streams ?: return
            streams = null
            current
        }
        source.use {
            var failure: Throwable? = null
            for (stream in active) {
                try {
                    stream.close()
                } catch (error: Throwable) {
                    failure = failure?.apply { addSuppressed(error) } ?: error
                }
            }
            failure?.let { throw it }
        }
    }
}

internal interface ArchiveSource : Closeable {
    fun openCursor(): ArchiveCursor
}

private class MappedArchive(pfd: ParcelFileDescriptor) : ArchiveSource {
    private val size = pfd.statSize
    private val address = Os.mmap(0, size, OsConstants.PROT_READ, OsConstants.MAP_PRIVATE, pfd.fileDescriptor, 0)

    override fun openCursor(): ArchiveCursor = NativeArchiveCursor(address, size)

    override fun close() {
        Os.munmap(address, size)
    }
}
