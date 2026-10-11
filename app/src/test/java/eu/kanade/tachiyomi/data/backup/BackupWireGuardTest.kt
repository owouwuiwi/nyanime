package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupEpisode
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.models.LegacyBackup
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.io.IOException

@OptIn(ExperimentalSerializationApi::class)
class BackupWireGuardTest {
    @Test
    fun acceptsSerializedLegacyCurrentAndPartialNyanimeBackups() {
        val anime = listOf(
            BackupAnime(
                source = -11L,
                url = "/a",
                episodes = listOf(BackupEpisode(url = "/a/1", name = "Episode")),
            ),
        )
        val manga = listOf(BackupManga(source = 42L, url = "/m", categories = listOf(1L, 2L)))
        val old = LegacyBackup(backupManga = manga, backupAnime = anime)
        BackupWireGuard(ProtoBuf.encodeToByteArray(LegacyBackup.serializer(), old)).verify()
        val selections = listOf(
            Backup(isLegacy = false),
            Backup(backupCategories = listOf(BackupCategory("Example"))),
            Backup(backupManga = manga, backupAnime = anime, isLegacy = false),
        )
        for (selection in selections) {
            BackupWireGuard(ProtoBuf.encodeToByteArray(Backup.serializer(), selection)).verify()
        }
    }

    @Test
    fun acceptsOldAndCurrentCollectionsWhileSkippingUnknownFields() {
        val unknown = byteArrayOf(42, 2, 1, 2)
        val manga = byteArrayOf(10, 3, 10, 1, 65)
        val oldAnime = byteArrayOf(26, 3, 10, 1, 66)
        val anime = byteArrayOf(-86, 31, 3, 10, 1, 67)
        val modern = byteArrayOf(-96, 31, 0)
        BackupWireGuard(unknown + manga + oldAnime).verify()
        BackupWireGuard(unknown + modern + anime + manga + unknown).verify()
        BackupWireGuard(modern).verify()
    }

    @Test
    fun rejectsInvalidLengthsAndTagsBeforeAllocatingCollections() {
        val malformed = listOf(
            byteArrayOf(),
            byteArrayOf(0),
            byteArrayOf(42, 2, 1, 2), // unknown fields only
            byteArrayOf(10, -1, -1, -1, -1, 7),
            byteArrayOf(10, 2, 10, 12), // nested message ends beyond its enclosing record
            byteArrayOf(10, 1, -128),
            byteArrayOf(10) + ByteArray(10) { -1 },
        )
        for (invalid in malformed) {
            assertThrows(IOException::class.java) { BackupWireGuard(invalid).verify() }
        }
    }

    @Test
    fun boundsNestedRecordsWithoutCountingBinaryDataAsMessages() {
        val mangaWithTwoChapters = byteArrayOf(10, 6, -126, 1, 0, -126, 1, 0)
        BackupWireGuard(mangaWithTwoChapters, records = 3).verify()
        assertThrows(IOException::class.java) { BackupWireGuard(mangaWithTwoChapters, records = 2).verify() }
        val binaryExtension = byteArrayOf(-62, 31, 4, -1, -1, -1, -1)
        BackupWireGuard(binaryExtension, records = 1).verify()
    }
}
