package mihon.core.archive

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ArchiveStreamsTest {
    @Test
    fun offsetAndLengthProtectBothSidesOfARead() {
        val stream = ArchiveInputStream(Cursor(byteArrayOf(1, 2, 3)))
        val bytes = ByteArray(7) { 9 }
        stream.use {
            assertEquals(2, it.read(bytes, 2, 2))
            assertArrayEquals(byteArrayOf(9, 9, 1, 2, 9, 9, 9), bytes)
            assertEquals(1, it.read(bytes, 4, 3))
            assertEquals(-1, it.read(bytes, 1, 2))
            assertArrayEquals(byteArrayOf(9, 9, 1, 2, 3, 9, 9), bytes)
        }
    }

    @Test
    fun bufferedDecoderCanRewindAfterSeveralPartialRefills() {
        val content = ByteArray(8_197) { (it * 83).toByte() }
        val stream = ArchiveInputStream(Cursor(content))
        DataInputStream(stream.buffered(256)).use { decoder ->
            decoder.readFully(ByteArray(41))
            decoder.mark(2_048)
            val prefix = ByteArray(1_500)
            decoder.readFully(prefix)
            assertArrayEquals(content.copyOfRange(41, 1_541), prefix)
            decoder.reset()
            assertArrayEquals(content.copyOfRange(41, content.size), decoder.readBytes())
        }
    }

    @Test
    fun zeroLengthValidatesBoundsWithoutConsumingBytesEvenAtEof() {
        val cursor = Cursor(byteArrayOf(8))
        val bytes = ByteArray(2)
        ArchiveInputStream(cursor).use {
            assertEquals(0, it.read(bytes, bytes.size, 0))
            assertEquals(0, it.read(ByteArray(0)))
            assertThrows(IndexOutOfBoundsException::class.java) { it.read(bytes, -1, 0) }
            assertThrows(IndexOutOfBoundsException::class.java) { it.read(bytes, 3, 0) }
            assertThrows(IndexOutOfBoundsException::class.java) { it.read(bytes, 0, -1) }
            assertThrows(IndexOutOfBoundsException::class.java) { it.read(bytes, 1, Int.MAX_VALUE) }
            assertEquals(0, cursor.reads)
            assertEquals(8, it.read())
            assertEquals(-1, it.read())
            assertEquals(0, it.read(bytes, 1, 0))
            assertEquals(2, cursor.reads)
        }
    }

    @Test
    fun mixedReadsPreserveUnsignedBytesAndNeverRepeatAfterEof() {
        ArchiveInputStream(Cursor(byteArrayOf(-1, 2, 0, -128))).use {
            assertEquals(255, it.read())
            assertEquals(1, it.skip(1))
            assertEquals(0, it.read())
            assertEquals(128, it.read())
            assertEquals(-1, it.read())
            assertEquals(-1, it.read())
        }
    }

    @Test
    fun closedStreamRejectsHeadersAndReadsAndReleasesOnlyOnce() {
        val cursor = Cursor()
        val stream = ArchiveInputStream(cursor)
        stream.close()
        stream.close()
        assertThrows(IOException::class.java) { stream.read() }
        assertThrows(IOException::class.java) { stream.read(ByteArray(3), 1, 1) }
        assertThrows(IOException::class.java) { stream.getNextEntry() }
        assertEquals(0, cursor.reads)
        assertEquals(1, cursor.closes.get())
    }

    @Test
    fun missingEntryAndEscapedSequenceDoNotLeakCursors() {
        val source = Source()
        ArchiveReader(source).use { reader ->
            assertNull(reader.getInputStream("missing"))
            val entries = reader.useEntries { it }
            assertThrows(IOException::class.java) { entries.first() }
            assertTrue(source.cursors.all { it.closes.get() == 1 })
            assertEquals(0, source.closes.get())
        }
        assertEquals(1, source.closes.get())
    }

    @Test
    fun readerClosesEveryStreamBeforeReleasingItsMappingEvenOnFailure() {
        val error = IOException("First cursor failed")
        val source = Source()
        val reader = ArchiveReader(source)
        val first = requireNotNull(reader.getInputStream("page"))
        val second = requireNotNull(reader.getInputStream("page"))
        source.cursors.first().onClose = { throw error }
        assertSame(error, assertThrows(IOException::class.java) { reader.close() })
        reader.close()
        assertEquals(1, source.closes.get())
        assertTrue(source.cursors.all { it.closes.get() == 1 })
        assertThrows(IOException::class.java) { first.read() }
        assertThrows(IOException::class.java) { second.read() }
        assertThrows(IOException::class.java) { reader.getInputStream("page") }
        assertThrows(IOException::class.java) { reader.useEntries { it.count() } }
        assertEquals(2, source.cursors.size)
    }

    @Test
    fun failedEpubProbePreservesTheOriginalErrorAndClosesAllResources() {
        val error = IOException("Header read failed")
        val source = Source {
            Cursor().apply {
                onHeader = { throw error }
                onClose = { throw IOException("Release failed") }
            }
        }
        val thrown = assertThrows(IOException::class.java) { EpubReader(ArchiveReader(source)) }
        assertSame(error, thrown)
        assertEquals("Release failed", thrown.suppressed.single().message)
        assertEquals(1, source.cursors.single().closes.get())
        assertEquals(1, source.closes.get())
    }

    @Test
    fun streamAndReaderCloseWaitForAnActiveReadBeforeFreeingAnything() {
        val entered = CountDownLatch(1)
        val resume = CountDownLatch(1)
        val closing = CountDownLatch(2)
        val freed = CountDownLatch(1)
        val source = Source { Cursor(byteArrayOf(42)) }
        val reader = ArchiveReader(source)
        val stream = requireNotNull(reader.getInputStream("page"))
        val cursor = source.cursors.single().apply {
            onRead = {
                entered.countDown()
                check(resume.await(5, TimeUnit.SECONDS))
            }
            onClose = { freed.countDown() }
        }
        val peer = requireNotNull(reader.getInputStream("page"))
        val workers = Executors.newFixedThreadPool(3)
        try {
            val read = workers.submit<Int> { stream.read() }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            assertEquals(42, workers.submit<Int> { peer.read() }.get(5, TimeUnit.SECONDS))
            val closeStream = workers.submit {
                closing.countDown()
                stream.close()
            }
            val closeReader = workers.submit {
                closing.countDown()
                reader.close()
            }
            assertTrue(closing.await(5, TimeUnit.SECONDS))
            assertFalse(freed.await(150, TimeUnit.MILLISECONDS))
            assertEquals(0, source.closes.get())
            resume.countDown()
            assertEquals(42, read.get(5, TimeUnit.SECONDS))
            closeStream.get(5, TimeUnit.SECONDS)
            closeReader.get(5, TimeUnit.SECONDS)
            assertEquals(1, cursor.closes.get())
            assertEquals(1, source.closes.get())
            assertThrows(IOException::class.java) { peer.read() }
        } finally {
            resume.countDown()
            workers.shutdownNow()
        }
    }

    @Test
    fun writerDrainsShortWritesAndRejectsZeroProgress() {
        val bytes = ByteBuffer.wrap(byteArrayOf(7, 8, 9, 10), 1, 2)
        val written = ByteArrayOutputStream()
        writeArchiveBuffer(bytes) { written.write(it.get().toInt()) }
        assertArrayEquals(byteArrayOf(8, 9), written.toByteArray())
        assertThrows(IOException::class.java) { writeArchiveBuffer(ByteBuffer.allocate(1)) {} }
    }

    private class Source(private val create: () -> Cursor = { Cursor() }) : ArchiveSource {
        val cursors = mutableListOf<Cursor>()
        val closes = AtomicInteger()

        override fun openCursor() = create().also { cursors.add(it) }

        override fun close() {
            check(cursors.all { it.closes.get() == 1 })
            closes.incrementAndGet()
        }
    }

    private class Cursor(private val content: ByteArray = byteArrayOf()) : ArchiveCursor {
        var onHeader: () -> Unit = {}
        var onRead: () -> Unit = {}
        var onClose: () -> Unit = {}
        val closes = AtomicInteger()
        var reads = 0
        private var position = 0
        private var header = true

        override fun readData(destination: ByteBuffer) {
            check(closes.get() == 0)
            onRead()
            reads++
            val count = minOf(destination.remaining(), content.size - position)
            destination.put(content, position, count)
            position += count
        }

        override fun nextEntry(): ArchiveEntry? {
            check(closes.get() == 0)
            onHeader()
            if (!header) return null
            header = false
            return ArchiveEntry("page", true)
        }

        override fun close() {
            closes.incrementAndGet()
            onClose()
        }
    }
}
