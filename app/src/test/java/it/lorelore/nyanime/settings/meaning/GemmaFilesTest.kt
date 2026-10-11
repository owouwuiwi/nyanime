package it.lorelore.nyanime.settings.meaning

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.util.UUID

class GemmaFilesTest {
    @Test
    fun removalClearsTheModelIndexAndCompiledCacheButPreservesUnrelatedFiles(@TempDir root: File) {
        val noBackup = File(root, "prefs")
        val cache = File(root, "cache")
        val files = GemmaFiles(noBackup, cache)
        files.model.parentFile!!.mkdirs()
        files.cache.mkdirs()
        files.model.writeText("model")
        files.index.writeText("index")
        File(files.index.path + ".bak").writeText("previous")
        File(files.index.path + ".new").writeText("pending")
        File(files.cache, "compiled").writeText("cached data")
        val interests = File(noBackup, "home-interests-v1.json").apply { writeText("unchanged") }
        val thumbnails = File(cache, "cover").apply { writeText("preserved") }

        assertTrue(files.remove())
        assertTrue(files.remove())
        assertFalse(files.model.exists())
        assertFalse(files.cache.exists())
        assertEquals(0, files.index.parentFile!!.list()!!.size)
        assertEquals("unchanged", interests.readText())
        assertEquals("preserved", thumbnails.readText())
    }

    @Test
    fun lateCleanupInTheEmbeddingProcessKeepsTheReplacementModel(@TempDir root: File) {
        val files = GemmaFiles(root, root)
        files.model.parentFile!!.mkdirs()
        files.model.writeText("replacement")
        files.index.writeText("stale")

        assertTrue(files.clearDerived())
        assertEquals("replacement", files.model.readText())
        assertFalse(files.index.exists())
    }

    @Test
    fun aPartialRemovalCanBeRetriedWithoutDownloadingTheModelAgain(@TempDir root: File) {
        val files = GemmaFiles(root, root)
        files.model.parentFile!!.mkdirs()
        files.model.writeText("truncated")
        assertTrue(files.hasData())
        val pending = File(files.index.path + ".new").apply { mkdirs() }
        val blockingFile = File(pending, "busy").apply { writeText("busy") }

        assertFalse(files.remove())
        assertFalse(files.model.exists())
        assertTrue(files.hasData())
        assertTrue(blockingFile.delete())
        assertTrue(files.remove())
        assertFalse(files.hasData())
    }

    @Test
    fun cancellationTargetsOnlyThatDownloadAndPreservesTheIndex(@TempDir root: File) {
        val files = GemmaFiles(root, root)
        val folder = files.model.parentFile!!.apply { mkdirs() }
        val cancelled = UUID.randomUUID()
        val part = File(folder, "$cancelled.part").apply { writeText("cancelled") }
        val other = File(folder, "${UUID.randomUUID()}.part").apply { writeText("other") }
        val unrelated = File(folder, "foreign.part").apply { writeText("unrelated") }
        files.index.writeText("current")
        files.model.writeText("installed")

        assertTrue(files.clearPartials(setOf(cancelled)))
        assertFalse(part.exists())
        assertTrue(other.exists())
        assertEquals("current", files.index.readText())
        assertEquals("installed", files.model.readText())
        assertTrue(files.remove())
        assertFalse(other.exists())
        assertEquals("unrelated", unrelated.readText())
        assertFalse(files.hasData())
    }

    @Test
    fun orphanedPartialAndCacheAreVisibleWithoutAnInstalledModel(@TempDir root: File) {
        val files = GemmaFiles(root, root)
        files.model.parentFile!!.mkdirs()
        assertFalse(files.hasData())
        val part = File(files.model.parentFile, "${UUID.randomUUID()}.part").apply { writeText("stale") }
        assertTrue(files.hasData())
        assertTrue(files.remove())
        assertFalse(part.exists())
        files.cache.mkdirs()
        File(files.cache, "compiled").writeText("cache")
        assertTrue(files.hasData())
        assertTrue(files.remove())
        assertFalse(files.hasData())
    }

    @Test
    fun activeWorkExcludesCleanupAndReleasesAccessOnFailure(@TempDir root: File) {
        val first = GemmaFiles(root, root)
        val second = GemmaFiles(root, root)
        first.model.parentFile!!.mkdirs()
        first.index.writeText("indexing")
        val id = UUID.randomUUID()
        val staging = File(first.model.parentFile, "$id.part").apply { writeText("in flight") }

        val result = runCatching {
            first.whenIdle<Unit> {
                assertNull(second.whenIdle { second.remove() })
                assertNull(second.whenIdle { second.clearPartials(setOf(id)) })
                assertTrue(staging.exists())
                assertEquals("indexing", first.index.readText())
                throw IOException("interrupted")
            }
        }
        assertTrue(result.exceptionOrNull() is IOException)
        assertTrue(second.whenIdle { second.remove() } == true)
        assertFalse(first.hasData())
    }
}
