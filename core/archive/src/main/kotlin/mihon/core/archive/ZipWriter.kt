// Modified for Nyanime.
package mihon.core.archive

import android.content.Context
import android.system.Os
import android.system.StructStat
import com.hippo.unifile.UniFile
import me.zhanghai.android.libarchive.Archive
import me.zhanghai.android.libarchive.ArchiveEntry
import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer

class ZipWriter(val context: Context, file: UniFile, bufferSize: Int = 64 * 1024) : Closeable {
    private val buffer = ByteBuffer.allocateDirect(bufferSize.coerceIn(8192, 128 * 1024))
    private val pfd = file.openFileDescriptor(context, "wt")
    private val archive = pfd.closeOnFailure { Archive.writeNew() }
    private var entry = 0L
    private var closed = false

    init {
        closeOnFailure {
            entry = ArchiveEntry.new2(archive)
            Archive.setCharset(archive, Charsets.UTF_8.name().toByteArray())
            Archive.writeSetFormatZip(archive)
            Archive.writeZipSetCompressionStore(archive)
            Archive.writeOpenFd(archive, pfd.fd)
        }
    }

    @Synchronized
    fun write(file: UniFile) {
        if (closed) throw IOException("Archive writer is closed")
        file.openFileDescriptor(context, "r").use {
            val fd = it.fileDescriptor
            ArchiveEntry.clear(entry)
            ArchiveEntry.setPathnameUtf8(entry, file.name)
            val stat = Os.fstat(fd)
            ArchiveEntry.setStat(entry, stat.toArchiveStat())
            Archive.writeHeader(archive, entry)
            while (true) {
                buffer.clear()
                Os.read(fd, buffer)
                if (buffer.position() == 0) break
                buffer.flip()
                writeArchiveBuffer(buffer) { Archive.writeData(archive, it) }
            }
            Archive.writeFinishEntry(archive)
        }
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        try {
            if (entry != 0L) ArchiveEntry.free(entry)
        } finally {
            try {
                Archive.writeFree(archive)
            } finally {
                pfd.close()
            }
        }
    }
}

/** A successful native write can consume only part of the current input. */
internal inline fun writeArchiveBuffer(buffer: ByteBuffer, write: (ByteBuffer) -> Unit) {
    while (buffer.hasRemaining()) {
        val start = buffer.position()
        write(buffer)
        if (buffer.position() <= start) throw IOException("Archive writer made no progress")
    }
}

private fun StructStat.toArchiveStat() = ArchiveEntry.StructStat().apply {
    stDev = st_dev
    stMode = st_mode
    stNlink = st_nlink.toInt()
    stUid = st_uid
    stGid = st_gid
    stRdev = st_rdev
    stSize = st_size
    stBlksize = st_blksize
    stBlocks = st_blocks
    stAtim = st_atime.toTimespec()
    stMtim = st_mtime.toTimespec()
    stCtim = st_ctime.toTimespec()
    stIno = st_ino
}

private fun Long.toTimespec() = ArchiveEntry.StructTimespec().also { it.tvSec = this }
