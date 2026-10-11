package eu.kanade.tachiyomi.data.backup

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import eu.kanade.tachiyomi.data.backup.models.Backup
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.serialization.protobuf.ProtoBuf
import okio.ByteString.Companion.toByteString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class ReviewedBackupTest {
    private val context = mockk<Context>()
    private val resolver = mockk<ContentResolver>()
    private val uri = mockk<Uri>()
    private val decoder = BackupDecoder(context, ProtoBuf)
    private var file = wire("first")

    init {
        every { context.contentResolver } returns resolver
        every { resolver.openInputStream(any()) } answers { file.inputStream() }
    }

    private fun wire(value: String) = ProtoBuf.encodeToByteArray(
        Backup.serializer(),
        Backup(isLegacy = false, newsState = value),
    )

    @Test
    fun replacementAtSameUriIsRejectedBeforeApplyingAnyData() {
        val preview = decoder.preview(uri)
        assertEquals("first", preview.backup.newsState)
        assertEquals(file.toByteString().sha256().hex(), preview.sha256)
        file = wire("other")
        assertThrows(BackupChangedException::class.java) {
            decoder.decodeForRestore(uri, preview.sha256)
        }
        verify(exactly = 2) { resolver.openInputStream(any()) }
    }

    @Test
    fun digestCoversProtobufNotTheArchiveTransport() {
        val preview = decoder.preview(uri)
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(file) }
        file = out.toByteArray()
        assertEquals("first", decoder.decodeForRestore(uri, preview.sha256).newsState)
        verify(exactly = 2) { resolver.openInputStream(any()) }
    }

    @Test
    fun malformedFingerprintCannotSkipTheCheckButOlderQueuedJobsRemainCompatible() {
        assertThrows(BackupChangedException::class.java) { decoder.decodeForRestore(uri, "") }
        assertEquals("first", decoder.decodeForRestore(uri, null).newsState)
        verify(exactly = 2) { resolver.openInputStream(any()) }
    }
}
