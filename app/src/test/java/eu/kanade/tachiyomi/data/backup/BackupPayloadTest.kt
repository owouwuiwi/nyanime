package eu.kanade.tachiyomi.data.backup

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream

class BackupPayloadTest {
    private val wire = byteArrayOf(10, 3, 10, 1, 65)
    private val png = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)
    private val jpeg = byteArrayOf(-1, -40, -1)
    private val webp = "RIFF....WEBP".encodeToByteArray()

    private fun read(
        bytes: ByteArray,
        proof: BackupPayload.Proof? = null,
        limit: Long = 4096L,
        image: (InputStream) -> ByteArray = { error("Expected an archive") },
    ) = BackupPayload.read(bytes.inputStream(), proof, limit, { "JSON" }, image)

    @Test
    fun legacyPlainAndGzipAreReadableAsBefore() {
        val out = ByteArrayOutputStream()
        val proof = BackupPayload.write(out, wire, BackupFormat.NYABK) { _, _ -> error("Must not use an image") }
        val compressed = out.toByteArray()
        assertArrayEquals(wire, read(wire))
        assertArrayEquals(wire, GZIPInputStream(compressed.inputStream()).use { it.readBytes() })
        assertArrayEquals(wire, read(compressed, proof))
        assertThrows(IOException::class.java) { read(compressed.copyOf(compressed.size - 1)) }
    }

    @Test
    fun imageDetectionUsesBytesAndPassesOriginalStreamIncludingMagic() {
        for (prefix in listOf(png, jpeg, webp)) {
            val image = prefix + byteArrayOf(1, 2, 3)
            val actual = read(image) {
                assertArrayEquals(image, it.readBytes())
                wire
            }
            assertArrayEquals(wire, actual)
        }
    }

    @Test
    fun verifiesEncodedFileAndRestoredPayloadEvenIfImageCodecStopsBeforeTrailer() {
        val out = ByteArrayOutputStream()
        var archive = byteArrayOf()
        val proof = BackupPayload.write(out, wire, BackupFormat.BEYOND_CODE) { payload, sink ->
            archive = payload
            sink.write(png)
            sink.write(payload)
            sink.write(ByteArray(32_768))
        }
        val file = out.toByteArray()
        assertArrayEquals(wire, GZIPInputStream(archive.inputStream()).use { it.readBytes() })
        assertArrayEquals(
            wire,
            read(file, proof) {
                it.close()
                archive
            },
        )
        assertThrows(IOException::class.java) {
            read(file, proof) { byteArrayOf(10, 3, 10, 1, 66) }
        }
        file[file.lastIndex] = 1
        assertThrows(IOException::class.java) { read(file, proof) { archive } }
    }

    @Test
    fun enforcesExpandedBoundForDirectAndEmbeddedArchives() {
        val out = ByteArrayOutputStream()
        val large = ByteArray(4096) { 65 }
        BackupPayload.write(out, large, BackupFormat.NYABK) { _, _ -> error("No image expected") }
        val compressed = out.toByteArray()
        assertArrayEquals(large, read(compressed))
        assertThrows(IOException::class.java) { read(compressed, limit = 4095) }
        assertThrows(IOException::class.java) { read(large, limit = 4095) }
        assertThrows(IOException::class.java) { read(png, limit = 4095) { compressed } }
        assertThrows(IOException::class.java) { read(png) { byteArrayOf() } }
        assertThrows(IOException::class.java) { read(byteArrayOf()) }
        assertEquals("JSON", assertThrows(IOException::class.java) { read("{}".encodeToByteArray()) }.message)
    }
}
