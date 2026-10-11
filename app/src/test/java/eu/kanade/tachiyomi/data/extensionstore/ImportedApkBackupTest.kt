package eu.kanade.tachiyomi.data.extensionstore

import eu.kanade.tachiyomi.data.backup.models.BackupExtension
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ImportedApkBackupTest {
    @Test fun `import mode and update preferences round trip with the retained publisher namespace`() {
        val original = BackupExtension(
            "example.extension",
            byteArrayOf(1, 2),
            privatelyInstalled = true,
            automaticUpdates = false,
            storagePublisher = "a".repeat(64),
        )
        val restored = ProtoBuf.decodeFromByteArray(
            BackupExtension.serializer(),
            ProtoBuf.encodeToByteArray(BackupExtension.serializer(), original),
        )
        assertEquals(original, restored)
        assertTrue(restored.privatelyInstalled)
        assertFalse(restored.automaticUpdates)
        assertEquals(original.storagePublisher, restored.storagePublisher)
    }

    @Test fun `disabled state round trips without changing payload or publisher identity`() {
        val module = BackupExtension(
            "test.extension.manga",
            byteArrayOf(1, 2, 3),
            "rin",
            "a".repeat(64),
            "https://example.invalid/index.json",
            rinEnabled = false,
        )
        val bytes = ProtoBuf.encodeToByteArray(BackupExtension.serializer(), module)
        val restored = ProtoBuf.decodeFromByteArray(BackupExtension.serializer(), bytes)
        assertEquals(module, restored)
        assertEquals(module.hashCode(), restored.hashCode())
        assertFalse(restored.rinEnabled)
        assertFalse(module == module.copy(rinEnabled = true))
    }

    @Test fun `older APK and RIN backups default to enabled`() {
        val module = BackupExtension("test.extension.manga", byteArrayOf(1))
        val restored = ProtoBuf.decodeFromByteArray(
            BackupExtension.serializer(),
            ProtoBuf.encodeToByteArray(BackupExtension.serializer(), module),
        )
        assertTrue(restored.rinEnabled)
        assertEquals("apk", restored.format)
    }
}
