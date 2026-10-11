package eu.kanade.tachiyomi.data.extensionstore

import eu.kanade.tachiyomi.data.extensionstore.ExtensionScanTarget.CANDIDATE
import eu.kanade.tachiyomi.data.extensionstore.ExtensionScanTarget.INSTALLED
import eu.kanade.tachiyomi.data.imported.ApkCatalogueEntry
import eu.kanade.tachiyomi.data.imported.ExtensionPackageManifest
import eu.kanade.tachiyomi.data.imported.ImportedApkRecord
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import mihon.domain.extension.anime.model.AnimeExtensionStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExtensionScanSelectionTest {
    private val publisher = "a".repeat(64)
    private val digest = "b".repeat(64)
    private val index = "https://example.invalid/index.json"
    private val name = "test.extension.books"
    private val url = "https://cdn.invalid/download.apk"
    private val manga = MangaExtension.Available(
        "Example", name, "1.6.10", 10, 1.6, "it", false, expectedSigner = publisher,
        sources = emptyList(), apkUrl = url, iconUrl = "", repoUrl = index, apkSha256 = digest,
    )
    private val manifest = ExtensionPackageManifest(
        1, name, "Example", 10, "1.6.10", "manga", 1.6, listOf("$name.Source"), emptyList(), hashes = emptyMap(),
    )
    private val record = ImportedApkRecord(
        manifest,
        publisher,
        digest,
        index,
        "$digest.apk",
        format = "apk",
        trusted = false,
    )

    private fun entry(value: MangaExtension.Available = manga) =
        StoreCatalogue.manga(emptyList(), emptyList(), listOf(value)).single()

    @Test fun `download is pinned to the selected revision and currently configured publisher`() {
        val selected = entry()
        assertTrue(selected.canScanApk(CANDIDATE))
        assertFalse(selected.canScanApk(INSTALLED))
        assertEquals(publisher, selected.scanOriginKey(listOf(publisher, publisher.uppercase())))
        assertThrows(IllegalArgumentException::class.java) { selected.scanOriginKey(listOf(digest)) }
        assertThrows(IllegalArgumentException::class.java) { selected.scanOriginKey(listOf(digest, publisher)) }
        assertThrows(IllegalArgumentException::class.java) { selected.scanOriginKey(emptyList()) }
        assertFalse(selected.copy(packageName = "another.package").canScanApk(CANDIDATE))
        assertFalse(selected.copy(repository = "https://other.invalid").canScanApk(CANDIDATE))
        listOf(
            manga.copy(apkUrl = "https://cdn.invalid/other.apk"),
            manga.copy(versionName = "1.6.11"),
            manga.copy(versionCode = 11),
            manga.copy(apkSha256 = null),
            manga.copy(expectedSigner = digest),
            manga.copy(repoUrl = "https://other.invalid/index.json"),
        ).forEach { assertFalse(entry(it).matchesScan(selected, CANDIDATE)) }
    }

    @Test fun `unsigned or malformed identities and non HTTPS links are ineligible`() {
        listOf(
            manga.copy(apkUrl = "http://cdn.invalid/download.apk"),
            manga.copy(apkUrl = "https://credentials@cdn.invalid/download.apk"),
            manga.copy(repoUrl = "file:///local/index.json"),
            manga.copy(apkSha256 = "truncated"),
            manga.copy(expectedSigner = null),
            manga.copy(pkgName = "../not.package"),
        ).forEach { assertFalse(entry(it).canScanApk(CANDIDATE)) }
    }

    @Test fun `anime downloads support the configured signing key without requiring a catalogue hash`() {
        val origin = AnimeExtensionStore(
            index,
            "Example",
            "Example",
            publisher,
            AnimeExtensionStore.Contact("", null),
            false,
            null,
        )
        val anime = AnimeExtension.Available(
            "Example", name, "16.2", 2, 16.0, "it", false, false, sources = emptyList(),
            apkUrl = url, iconUrl = "", store = origin,
        )
        val selected = StoreCatalogue.anime(emptyList(), emptyList(), listOf(anime)).single()
        assertTrue(selected.canScanApk(CANDIDATE))
        assertEquals(publisher, selected.scanOriginKey(listOf(publisher)))
    }

    @Test fun `untrusted installed revisions are inspectable without approving them`() {
        val old = MangaExtension.Untrusted("Example", name, "1.6.10", 10, 1.6, publisher)
        val selected = StoreCatalogue.manga(emptyList(), listOf(old), emptyList()).single()
        assertTrue(selected.canScanApk(INSTALLED))
        assertFalse(selected.canScanApk(CANDIDATE))
        assertEquals(10L, selected.scanInstalled()?.versionCode)
        assertNull(selected.scanInstalled()?.shared)
        assertFalse(selected.copy(manga = old.copy(signatureHash = digest)).matchesScan(selected, INSTALLED))
    }

    @Test fun `private installs and their pending updates have separate identities`() {
        val old = record.copy(trusted = true)
        val next = ApkCatalogueEntry(
            manifest.copy(versionCode = 11, versionName = "1.6.11"),
            url,
            "c".repeat(64),
            publisher,
            index,
            format = "apk",
        )
        val selected = ApkStoreCatalogue.entries(listOf(next), listOf(old), emptyList(), emptyList()).single()
        assertTrue(selected.canScanApk(INSTALLED))
        assertTrue(selected.canScanApk(CANDIDATE))
        assertEquals(digest, selected.scanInstalled()?.hash)
        assertEquals(next.sha256, selected.candidateHash)
        val replaced = selected.copy(importedRecord = old.copy(isShared = true))
        assertFalse(replaced.matchesScan(selected, INSTALLED))
        assertFalse(replaced.matchesScan(selected, CANDIDATE))
        assertFalse(selected.copy(importedRecord = old.copy(format = "")).canScanApk(INSTALLED))
        assertFalse(selected.copy(packageCandidate = next.copy(manifest = manifest)).canScanApk(CANDIDATE))
        assertFalse(selected.copy(packageCandidate = null).canScanApk(CANDIDATE))
    }
}
