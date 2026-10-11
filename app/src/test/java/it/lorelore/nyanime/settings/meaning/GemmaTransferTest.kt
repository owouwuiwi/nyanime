package it.lorelore.nyanime.settings.meaning

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.security.MessageDigest

class GemmaTransferTest {
    @TempDir lateinit var root: File
    private val staging get() = File(root, "download.part")
    private val digest = MessageDigest.getInstance("SHA-256").digest("abcdef".toByteArray()).toHexString()

    @Test
    fun interruptedConnectionResumesOnceAndChecksAllBytes() = runTest {
        val first = Reply("abc", timeout = true)
        val rest = Reply("def", 206, "bytes 3-5/6")
        val requests = ArrayDeque(listOf(first, rest))
        val progress = mutableListOf<Int>()
        val transfer = GemmaTransfer(6, digest) { requests.removeFirst() }
        staging.writeText("unused data from a different attempt")

        assertTrue(transfer.download(staging) { progress += it })
        assertEquals("abcdef", staging.readText())
        assertEquals("bytes=3-", rest.getRequestProperty("Range"))
        assertEquals("identity", rest.getRequestProperty("Accept-Encoding"))
        assertEquals(listOf(50, 100), progress)
        assertTrue(first.closed && rest.closed)
    }

    @Test
    fun refusesIgnoredOrMismatchedRangeWithoutAppending() = runTest {
        for (invalid in listOf(Reply("abcdef"), Reply("bcd", 206, "bytes 1-3/6"), Reply("def", 206, "bytes 3-5/8"))) {
            val requests = ArrayDeque(listOf(Reply("abc"), invalid))
            val transfer = GemmaTransfer(6, digest) { requests.removeFirst() }
            val result = runCatching { transfer.download(staging) {} }
            assertTrue(result.exceptionOrNull() is IOException)
            assertFalse(invalid.opened)
            assertTrue(invalid.closed)
            assertEquals("abc", staging.readText())
        }
    }

    @Test
    fun rejectsBadDigestOrOversizedBody() = runTest {
        assertFalse(GemmaTransfer(6, digest) { Reply("abcdeX") }.download(staging) {})
        assertFalse(GemmaTransfer(6, digest) { Reply("abcdefg") }.download(staging) {})
        assertTrue(staging.length() <= 6)
    }

    @Test
    fun boundsRetriesAndHonoursCancellation() = runTest {
        var attempts = 0
        val transfer = GemmaTransfer(6, digest) {
            attempts++
            Reply("", timeout = true)
        }
        assertTrue(runCatching { transfer.download(staging) {} }.exceptionOrNull() is IOException)
        assertEquals(3, attempts)
        val reply = Reply("abc")
        val cancelled = runCatching {
            GemmaTransfer(6, digest) { reply }.download(staging) { throw CancellationException() }
        }
        assertTrue(cancelled.exceptionOrNull() is CancellationException)
        assertTrue(reply.closed)
    }

    private class Reply(
        private val bytes: String,
        private val status: Int = 200,
        private val contentRange: String? = null,
        private val timeout: Boolean = false,
    ) : HttpURLConnection(URI.create("https://example.test/model").toURL()) {
        var opened = false
        var closed = false
        override fun connect() = Unit
        override fun disconnect() {
            closed = true
        }
        override fun usingProxy() = false
        override fun getResponseCode() = status
        override fun getHeaderField(name: String) = contentRange.takeIf { name == "Content-Range" }

        override fun getInputStream(): InputStream {
            opened = true
            return object : ByteArrayInputStream(bytes.toByteArray()) {
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (timeout && available() == 0) throw SocketTimeoutException()
                    return super.read(b, off, len)
                }
            }
        }
    }
}
