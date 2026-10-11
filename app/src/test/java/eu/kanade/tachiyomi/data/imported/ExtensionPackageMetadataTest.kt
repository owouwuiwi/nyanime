package eu.kanade.tachiyomi.data.imported

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExtensionPackageMetadataTest {
    private val manifest = ExtensionPackageManifest(
        1, "example.source", "Example", 1, "1.0", "manga", 1.6,
        listOf("example.source.Factory"), listOf(ExtensionPackageSource(123, "Example", "en")),
        hashes = emptyMap(),
    )

    @Test fun `APK endpoints need no specific URL suffix`() {
        assertTrue(ExtensionPackageMetadata.validBundleUrl("https://example.invalid/modules/example-v2.apk"))
        assertTrue(ExtensionPackageMetadata.validBundleUrl("https://cdn.example.invalid/download/abc?token=temporary"))
    }

    @Test fun `a retired Explore declaration is recognized without supporting it as an add-on`() {
        val labels = mapOf("en" to "Example add-on")
        val oldDeclaration = ImportedAddonDeclaration(2, "explore_feed", labels, labels, labels)
        val old = manifest.copy(
            schema = 2,
            medium = "addon",
            extensionLib = 2.0,
            sources = emptyList(),
            addon = oldDeclaration,
        )
        assertTrue(old.isRetiredExploreFeed)
        assertFalse(ImportedApkRepository.compatible(old))
        assertFalse(old.copy(medium = "manga").isRetiredExploreFeed)
        listOf(
            oldDeclaration.copy(activation = "more_action"),
            oldDeclaration.copy(activation = "hold_logo", holdMillis = 1_500),
        ).forEach { active ->
            val addon = old.copy(addon = active)
            assertFalse(addon.isRetiredExploreFeed)
            assertTrue(ImportedApkRepository.compatible(addon))
        }
    }

    @Test fun `private APKs use the same manga API eligibility as Android installed APKs`() {
        val manga = manifest.copy(medium = "manga")
        listOf(1.4, 1.6).forEach { api ->
            assertTrue(ImportedApkRepository.compatible(manga.copy(extensionLib = api), "apk"))
        }
        assertFalse(ImportedApkRepository.compatible(manga.copy(extensionLib = 1.5), "apk"))
        assertFalse(ImportedApkRepository.compatible(manga.copy(extensionLib = 2.0), "apk"))
        assertFalse(ImportedApkRepository.compatible(manga.copy(extensionLib = 1.5), "unsupported"))
    }

    @Test fun `bundle URLs reject insecure transports credentials fragments and malformed addresses`() {
        listOf(
            "http://example.invalid/example.apk",
            "file:///example.apk",
            "https://user:password@example.invalid/example.apk",
            "https://example.invalid/example.apk#other",
            "https://example.invalid",
            "https:///example.apk",
            "invalid address",
        ).forEach { assertFalse(ExtensionPackageMetadata.validBundleUrl(it), it) }
    }
}
