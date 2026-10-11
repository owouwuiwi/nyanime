package eu.kanade.tachiyomi.data.recovery

import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupChapter
import eu.kanade.tachiyomi.data.backup.models.BackupEpisode
import eu.kanade.tachiyomi.data.backup.models.BackupExtension
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.models.BackupPreference
import eu.kanade.tachiyomi.data.backup.models.StringPreferenceValue
import eu.kanade.tachiyomi.extension.ExtensionPackageArchive
import eu.kanade.tachiyomi.extension.ExtensionPackageInspector
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RecoveryBackupIntegrityTest {
    @TempDir
    lateinit var cacheDir: File

    private fun backup(progress: Long = 82, secret: String = "fixture", categoryId: Long = 4) = Backup(
        backupAnime = listOf(
            BackupAnime(
                123,
                "/title/alpha",
                "Alpha",
                categories = listOf(categoryId),
                episodes = listOf(BackupEpisode("/episode/1", "First", lastSecondSeen = progress, bookmark = true)),
            ),
        ),
        backupManga = listOf(
            BackupManga(
                456,
                "/title/beta",
                "Beta",
                chapters = listOf(BackupChapter("/chapter/1", "First", lastPageRead = 7)),
            ),
        ),
        backupAnimeCategories = listOf(BackupCategory("Reading list", id = categoryId)),
        backupPreferences = listOf(BackupPreference("private_fixture_key", StringPreferenceValue(secret))),
    )

    @Test fun regeneratedCategoryIdsDoNotChangePortableMeaning() {
        RecoveryBackupIntegrity.verify(backup(), backup(categoryId = 20), cacheDir)
    }

    @Test fun lostPlaybackPositionIsDetected() {
        assertThrows(IllegalStateException::class.java) {
            RecoveryBackupIntegrity.verify(backup(), backup(progress = 0), cacheDir)
        }
    }

    @Test fun lostPrivateSettingIsDetected() {
        assertThrows(IllegalStateException::class.java) {
            RecoveryBackupIntegrity.verify(backup(), backup(secret = ""), cacheDir)
        }
    }

    @Test fun legacyExtensionsMayBeRetiredWhileImportedApkBytesStayIntact() {
        val legacy = BackupExtension("example.retired", byteArrayOf(1), format = "rin")
        val apk = BackupExtension("example.imported", byteArrayOf(2), privatelyInstalled = true)
        val signer = "a".repeat(64)
        val restored = apk.copy(rinEnabled = false, importedSigner = signer, storagePublisher = signer)
        val before = backup().apply { backupExtensions = listOf(legacy, apk) }
        val after = backup().apply { backupExtensions = listOf(restored) }

        RecoveryBackupIntegrity.verify(before, after, cacheDir)

        after.backupExtensions = listOf(restored.copy(apk = byteArrayOf(3)))
        assertThrows(IllegalStateException::class.java) { RecoveryBackupIntegrity.verify(before, after, cacheDir) }
    }

    @Test fun retiredPrivateFeedMayDisappearFromAnOtherwiseIntactBackup() {
        val feed = BackupExtension("example.retired", archive(retiredDeclaration), privatelyInstalled = true)
        val ordinary = BackupExtension("example.ordinary", byteArrayOf(1, 2), privatelyInstalled = true)
        val before = backup().apply { backupExtensions = listOf(feed, ordinary) }
        val after = backup().apply { backupExtensions = listOf(ordinary) }

        RecoveryBackupIntegrity.verify(before, after, cacheDir)
        assertThrows(IllegalStateException::class.java) { RecoveryBackupIntegrity.verify(before, backup(), cacheDir) }
        assertTrue(cacheDir.listFiles().orEmpty().isEmpty())
    }

    @Test fun retirementDoesNotExcuseOrdinaryOrMalformedApks() {
        val feed = BackupExtension("example.retired", archive(retiredDeclaration), privatelyInstalled = true)
        val stillRequired = listOf(
            feed.copy(privatelyInstalled = false),
            feed.copy(pkgName = "example.ordinary"),
            feed.copy(apk = archive(retiredDeclaration.replace("explore_feed", "more_action"))),
            feed.copy(apk = archive(retiredDeclaration + " ".repeat(ExtensionPackageInspector.MAX_BYTES))),
            feed.copy(apk = byteArrayOf(1)),
        )
        stillRequired.forEach { apk ->
            val before = backup().apply { backupExtensions = listOf(apk) }
            assertThrows(IllegalStateException::class.java) { RecoveryBackupIntegrity.verify(before, backup(), cacheDir) }
        }
        assertTrue(cacheDir.listFiles().orEmpty().isEmpty())
    }

    @Test fun lostReadingPositionIsDetected() {
        val after = backup()
        after.backupManga[0].chapters = emptyList()
        assertThrows(IllegalStateException::class.java) { RecoveryBackupIntegrity.verify(backup(), after, cacheDir) }
    }

    @Test fun entriesWithEqualPathsOnDifferentSourcesStayDistinct() {
        val before = backup()
        val after = backup()
        after.backupAnime[0].source =
            900
        assertThrows(IllegalStateException::class.java) { RecoveryBackupIntegrity.verify(before, after, cacheDir) }
    }

    private val retiredDeclaration = """
        {
          "schema": 2, "packageName": "example.retired", "name": "Example", "versionCode": 1, "versionName": "1.0",
          "medium": "addon", "extensionLib": 2.0, "entryPoints": ["example.retired.Feed"], "sources": [], "hashes": {},
          "addon": {"api": 2, "activation": "explore_feed", "actionLabel": {}, "actionSummary": {}, "descriptions": {}}
        }
    """.trimIndent()

    private fun archive(declaration: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write(0)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(ExtensionPackageArchive.ASSET))
            zip.write(declaration.toByteArray())
            zip.closeEntry()
        }
        return bytes.toByteArray()
    }
}
