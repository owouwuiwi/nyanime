package eu.kanade.tachiyomi.data.extensionstore

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission

class ExtensionScanCacheTest {
    @TempDir
    lateinit var root: File

    private val cache get() = ExtensionScanCache(root)
    private val copy: suspend (File) -> Unit = { it.writeScanCopy("abc".byteInputStream(), -1L) }

    @Test fun `passes a read only snapshot with its exact size and hash then unlinks it`() = runBlocking {
        var checked = false
        val returned = cache.withApk(copy, verify = { checked = true }) { apk ->
            assertTrue(checked)
            assertEquals(root.canonicalFile, apk.file.parentFile?.parentFile)
            assertEquals("abc", apk.file.readText())
            assertEquals(3L, apk.size)
            assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", apk.sha256)
            val path = apk.file.toPath()
            if (File.separatorChar == '\\') {
                assertEquals(true, Files.getAttribute(path, "dos:readonly"))
            } else {
                assertFalse(PosixFilePermission.OWNER_WRITE in Files.getPosixFilePermissions(path))
            }
            apk.file
        }
        assertFalse(returned.exists())
    }

    @Test fun `an invalid or truncated stream never reaches verification or the consumer`() {
        listOf("" to -1L, "a" to 0L, "a" to -2L, "abc" to 2L, "a" to 3L, "a" to 4L, "abcd" to -1L)
            .forEach { (content, length) ->
                assertThrows(IllegalArgumentException::class.java) {
                    runBlocking {
                        cache.withApk(
                            copy = { it.writeScanCopy(content.byteInputStream(), length, limit = 3) },
                            verify = { error("Unexpected inspection") },
                            block = { error("Unexpected scan") },
                        )
                    }
                }
                assertNoCopies()
            }
    }

    @Test fun `failed inspection and cancelled consumers leave no data`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                cache.withApk(copy, verify = { throw IllegalArgumentException() }) { error("Unexpected scan") }
            }
        }
        assertNoCopies()
        assertThrows(CancellationException::class.java) {
            runBlocking {
                cache.withApk(copy, verify = {}) { throw CancellationException() }
            }
        }
        assertNoCopies()
    }

    @Test fun `cold cleanup leaves other files and concurrent scans untouched`() = runBlocking {
        val dir = File(root, "extension-scans").apply { mkdirs() }
        val orphan = File(dir, "scan-interrupted.apk").apply { writeText("interrupted") }
        val other = File(dir, "other.apk").apply { writeText("unrelated") }
        val outside = File(root, "scan-elsewhere.apk").apply { writeText("other feature") }
        cache.withApk(copy, verify = {}) { first ->
            assertFalse(orphan.exists())
            cache.withApk(copy, verify = {}) { second ->
                cache.prune()
                assertNotEquals(first.file, second.file)
                assertTrue(first.file.exists() && second.file.exists())
            }
            assertTrue(first.file.exists())
        }
        assertEquals(listOf(other), dir.listFiles().orEmpty().toList())
        assertTrue(outside.exists())
    }

    private fun assertNoCopies() {
        assertTrue(File(root, "extension-scans").listFiles().orEmpty().isEmpty())
    }
}
