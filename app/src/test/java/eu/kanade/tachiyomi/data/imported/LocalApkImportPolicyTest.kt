package eu.kanade.tachiyomi.data.imported

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LocalApkImportPolicyTest {
    private val manifest = ExtensionPackageManifest(
        1, "test.extension.video", "Example", 2, "16.2", "anime", 16.0,
        listOf("test.extension.video.Source"), listOf(ExtensionPackageSource(901L, "Example", "it")), hashes = emptyMap(),
    )
    private val old = ImportedApkRecord(
        manifest,
        "a".repeat(64),
        "b".repeat(64),
        "https://catalog.invalid/index.json",
        "b".repeat(64) + ".apk",
        format = "apk",
    )
    private val next = old.copy(manifest = manifest.copy(versionCode = 3), sha256 = "c".repeat(64))

    @Test fun `a standalone file needs no catalogue and keeps manual updates independent`() {
        val origin = LocalApkImportPolicy.origin(old.signer, null, emptyList())
        assertEquals("", origin)
        val standalone = old.copy(repository = origin)
        assertTrue(LocalApkImportPolicy.accepts(standalone, null))
        assertTrue(LocalApkImportPolicy.accepts(next.copy(repository = origin), standalone))
        assertEquals("", LocalApkImportPolicy.origin(old.signer, standalone, listOf(old.repository to old.signer)))
        assertTrue(
            ApkRevisionPolicy.updates(
                listOf(ApkCatalogueEntry(next.manifest, "", next.sha256, next.signer, old.repository, format = "apk")),
                listOf(standalone),
            ).isEmpty(),
        )
    }

    @Test fun `manual updates keep the installed origin when its catalogue was removed or replaced`() {
        assertEquals(old.repository, LocalApkImportPolicy.origin(old.signer, old, emptyList()))
        assertEquals(
            old.repository,
            LocalApkImportPolicy.origin(old.signer, old, listOf("https://other.invalid" to old.signer)),
        )
        assertTrue(LocalApkImportPolicy.accepts(next, old))
        assertFalse(LocalApkImportPolicy.accepts(next.copy(signer = "d".repeat(64)), old))
    }

    @Test fun `an optional catalogue is selected only by its matching signer`() {
        assertEquals(
            old.repository,
            LocalApkImportPolicy.origin(old.signer, null, listOf(old.repository to old.signer)),
        )
        assertEquals("", LocalApkImportPolicy.origin(old.signer, null, listOf(old.repository to "d".repeat(64))))
    }

    @Test fun `a new signed compatible source and an immutable duplicate can be selected`() {
        assertTrue(LocalApkImportPolicy.accepts(old, null))
        assertTrue(LocalApkImportPolicy.accepts(old, old))
        assertTrue(LocalApkImportPolicy.accepts(next, old))
    }

    @Test fun `manual updates cannot replace identity publisher medium or immutable version bytes`() {
        listOf(
            next.copy(signer = "d".repeat(64)),
            next.copy(format = "rin"),
            next.copy(repository = "https://other.invalid/index.json"),
            next.copy(manifest = next.manifest.copy(packageName = "test.other")),
            next.copy(manifest = next.manifest.copy(medium = "manga")),
            next.copy(manifest = next.manifest.copy(versionCode = 1)),
            next.copy(manifest = next.manifest.copy(versionCode = 2)),
            next.copy(manifest = next.manifest.copy(sources = listOf(ExtensionPackageSource(902L, "Other", "en")))),
        ).forEach { assertFalse(LocalApkImportPolicy.accepts(it, old)) }
    }

    @Test fun `dormant identities are retained while incompatible host versions cannot be installed`() {
        val replacement = next.copy(
            manifest = next.manifest.copy(
                sources = listOf(ExtensionPackageSource(902L, "New", "en")),
                dormantSources = manifest.sources,
            ),
        )
        assertTrue(LocalApkImportPolicy.accepts(replacement, old))
        assertFalse(
            LocalApkImportPolicy.accepts(
                next.copy(manifest = next.manifest.copy(minHostVersionCode = 2_000_000_000)),
                old,
            ),
        )
    }
}
