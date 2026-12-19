package eu.kanade.tachiyomi.data.backup

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPOutputStream

@OptIn(ExperimentalSerializationApi::class)
class BackupDecoderTest {
    @Test
    fun truncatedBackupsReportTheLocalizedInvalidFileError() {
        val uri = mockk<Uri>()
        val resolver = mockk<ContentResolver>()
        val context = mockk<Context> { every { contentResolver } returns resolver }
        val decoder = BackupDecoder(context, ProtoBuf)
        val message = "Backup file is corrupted"

        mockkStatic("tachiyomi.core.common.i18n.LocalizeKt")
        try {
            every { context.stringResource(MR.strings.invalid_backup_file_unknown) } returns message
            listOf(byteArrayOf(), byteArrayOf(0x1f), byteArrayOf(0x1f, 0x8b.toByte())).forEach { contents ->
                every { resolver.openInputStream(uri) } returns contents.inputStream()

                val error = assertThrows(IOException::class.java) { decoder.decode(uri) }
                assertEquals(message, error.message)
            }
        } finally {
            unmockkStatic("tachiyomi.core.common.i18n.LocalizeKt")
        }
    }

    @Test
    fun readsTheSameBackupWithOrWithoutCompression() {
        val uri = mockk<Uri>()
        val resolver = mockk<ContentResolver>()
        val context = mockk<Context> { every { contentResolver } returns resolver }
        val decoder = BackupDecoder(context, ProtoBuf)
        val backup = Backup(isLegacy = false, backupAnime = listOf(BackupAnime(source = 42, url = "/show")))
        val plain = ProtoBuf.encodeToByteArray(Backup.serializer(), backup)
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).use { it.write(plain) }

        listOf(plain, bytes.toByteArray()).forEach { contents ->
            every { resolver.openInputStream(uri) } returns contents.inputStream()

            val restored = decoder.decode(uri).backupAnime.single()
            assertEquals(42L, restored.source)
            assertEquals("/show", restored.url)
        }
    }
}
