// Modified for Nyanime.
package mihon.core.archive

import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer

internal class ArchiveInputStream(
    private val cursor: ArchiveCursor,
    private val onClosed: (ArchiveInputStream) -> Unit = {},
) : InputStream() {
    private val lock = Any()
    private var closed = false
    private val oneByteBuffer by lazy(LazyThreadSafetyMode.NONE) { ByteBuffer.allocateDirect(1) }

    override fun read(): Int = whileOpen {
        val buffer = oneByteBuffer
        buffer.clear()
        cursor.readData(buffer)
        if (buffer.position() == 0) -1 else buffer.get(0).toInt() and 0xff
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int = whileOpen {
        // JNI honours position and limit and advances position by the number of bytes read.
        val buffer = ByteBuffer.wrap(b, off, len)
        if (len == 0) return@whileOpen 0
        cursor.readData(buffer)
        val count = buffer.position() - off
        if (count == 0) -1 else count
    }

    fun getNextEntry(): ArchiveEntry? = whileOpen { cursor.nextEntry() }

    private inline fun <T> whileOpen(block: () -> T): T = synchronized(lock) {
        if (closed) throw IOException("Archive stream is closed")
        block()
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            try {
                cursor.close()
            } finally {
                onClosed(this)
            }
        }
    }
}
