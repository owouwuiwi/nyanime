package eu.kanade.tachiyomi.data.imported

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ApkRevisionPolicyTest {
    private val manifest = ExtensionPackageManifest(
        1, "test.extension.video", "Example source", 1, "16.1", "anime", 16.0,
        listOf("test.extension.video.Source"), listOf(ExtensionPackageSource(901L, "Example", "it")), hashes = emptyMap(),
    )
    private val old = ImportedApkRecord(
        manifest,
        "c".repeat(64),
        "d".repeat(64),
        "https://example.invalid/index.json",
        "d".repeat(64) + ".apk",
        format = "apk",
    )
    private val next =
        ApkCatalogueEntry(
            manifest.copy(versionCode = 2, versionName = "16.2"),
            "https://example.invalid/extension.apk",
            "e".repeat(64),
            old.signer,
            old.repository,
            format = "apk",
        )

    @Test fun `updates are restricted to existing imported APKs`() {
        val other = next.copy(manifest = next.manifest.copy(packageName = "test.extension.other"))
        assertEquals(listOf(next), ApkRevisionPolicy.updates(listOf(next, other), listOf(old)))
        assertTrue(ApkRevisionPolicy.updates(listOf(next, other), emptyList()).isEmpty())
        assertTrue(ApkRevisionPolicy.updates(listOf(next), listOf(old.copy(format = "rin"))).isEmpty())
        assertTrue(ApkRevisionPolicy.updates(listOf(next.copy(format = "rin")), listOf(old)).isEmpty())
    }

    @Test fun `publisher catalogue downgrade and identity changes are excluded`() {
        listOf(
            next.copy(signer = "f".repeat(64)),
            next.copy(repository = "https://other.invalid/index.json"),
            next.copy(manifest = next.manifest.copy(versionCode = 1)),
            next.copy(manifest = next.manifest.copy(sources = listOf(ExtensionPackageSource(902L, "Other", "en")))),
            next.copy(manifest = next.manifest.copy(medium = "manga")),
        ).forEach {
            assertTrue(ApkRevisionPolicy.updates(listOf(it), listOf(old)).isEmpty())
        }
    }

    @Test fun `updates retain deliberately dormant identities through subsequent versions`() {
        val dormant = manifest.sources.single()
        val replacement = next.copy(
            manifest = next.manifest.copy(
                sources = listOf(ExtensionPackageSource(902L, "Active edition", "en")),
                dormantSources = listOf(dormant),
            ),
        )
        assertEquals(listOf(replacement), ApkRevisionPolicy.updates(listOf(replacement), listOf(old)))
        val installed = old.copy(manifest = replacement.manifest)
        val future = replacement.copy(manifest = replacement.manifest.copy(versionCode = 3))
        assertTrue(ApkRevisionPolicy.accepts(future, installed))
        assertTrue(
            !ApkRevisionPolicy.accepts(
                future.copy(manifest = future.manifest.copy(dormantSources = emptyList())),
                installed,
            ),
        )
    }
}
