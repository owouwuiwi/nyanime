package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.create.creators.BackupApkSource
import eu.kanade.tachiyomi.data.backup.create.creators.appendApks
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupExtension
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

@OptIn(ExperimentalSerializationApi::class)
class BackupApkSourceTest {
    private val metadata = BackupExtension(
        "com.sample.extension",
        byteArrayOf(),
        importedSigner = "example",
        privatelyInstalled = true,
        automaticUpdates = false,
    )

    @Test
    fun appendingApksKeepsAllMetadataAndUsesExistingProtobufSchema(@TempDir dir: File) {
        val records = listOf(
            metadata.copy(apk = ByteArray(150) { it.toByte() }),
            metadata.copy(pkgName = "another", apk = ByteArray(20000) { (it * 17).toByte() }),
        )
        val sources = records.map { extension ->
            val file = File(dir, extension.pkgName).also { it.writeBytes(extension.apk) }
            BackupApkSource(file, extension.copy(apk = byteArrayOf()))
        }
        val model = Backup(isLegacy = false, backupCategories = listOf(BackupCategory("Example")), newsState = "{}")
        val wire = ProtoBuf.encodeToByteArray(Backup.serializer(), model)
        val out = ByteArrayOutputStream()
        val proof = BackupPayload.write(
            out,
            wire,
            BackupFormat.NYABK,
            append = { emit -> sources.appendApks(ProtoBuf, wire.size, emit = emit) },
        ) { _, _ -> error("archive") }
        val body = BackupPayload.read(
            out.toByteArray().inputStream(),
            expected = proof,
            jsonError = { "JSON" },
        ) { error("archive") }
        BackupWireGuard(body).verify()
        val decoded = ProtoBuf.decodeFromByteArray(Backup.serializer(), body)
        assertEquals(records, decoded.backupExtensions)
        assertEquals("Example", decoded.backupCategories.single().name)
        assertEquals("{}", decoded.newsState)
        assertEquals(false, decoded.isLegacy)
    }

    @Test
    fun rejectsCumulativeOrSingleOversizeBeforeEmittingAnything(@TempDir dir: File) {
        val file = File(dir, "extension").also { it.writeBytes(ByteArray(1024)) }
        val sources = List(3) { BackupApkSource(file, metadata) }
        assertThrows(IOException::class.java) {
            sources.appendApks(ProtoBuf, 64, maxLength = 3000) { error("unexpected write") }
        }
        assertThrows(IOException::class.java) {
            sources.appendApks(ProtoBuf, 64, maxHeap = 4096) { error("unexpected write") }
        }
    }

    @Test
    fun changedOrMissingApkFailsInsteadOfSilentlyDroppingRecords(@TempDir dir: File) {
        val file = File(dir, "extension").also { it.writeBytes(ByteArray(32)) }
        val sources = List(2) { BackupApkSource(file, metadata) }
        var written = 0
        assertThrows(IOException::class.java) {
            sources.appendApks(ProtoBuf, 64) {
                written++
                file.appendBytes(byteArrayOf(1))
            }
        }
        assertEquals(1, written)
        assertThrows(IOException::class.java) {
            listOf(BackupApkSource(File(dir, "missing"), metadata)).appendApks(ProtoBuf, 64) {
                error("unexpected write")
            }
        }
    }
}
