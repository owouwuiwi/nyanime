package eu.kanade.tachiyomi.data.updater

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.data.release.ApplicationReleaseHistory
import tachiyomi.data.release.GitHubAsset
import tachiyomi.data.release.GithubRelease

class ApplicationReleaseHistoryTest {
    private fun release(
        version: String,
        preview: Boolean = false,
        draft: Boolean = false,
        assets: Boolean = true,
        abi: String = "arm64-v8a",
    ) =
        GithubRelease(
            version,
            "Notes",
            "https://example.invalid/releases/$version",
            if (assets) {
                listOf(
                    GitHubAsset(
                        "Nyanime-${version.removePrefix("v")}-$abi.apk",
                        "https://example.invalid/app.apk",
                    ),
                )
            } else {
                emptyList()
            },
            preview,
            draft,
        )

    @Test
    fun `history includes both channels and all ABIs and excludes drafts and unrelated releases`() {
        val notes = ApplicationReleaseHistory.select(
            listOf(
                release("v0.41.0.3"),
                release("v0.42.0.0"),
                release("v0.41.0.2"),
                release("r8630"),
                release("v0.41.0.5", draft = true),
                release("v0.41.0.4", assets = false),
                release("v0.41.0.6", preview = true, abi = "x86_64"),
                release("v0.41.0.3"),
            ),
            "0.41.0.2",
            "0.42.0.0",
            "Nyanime-Production",
        )
        assertEquals(listOf("0.42.0.0", "0.41.0.6", "0.41.0.3"), notes.map { it.version })
        assertEquals(listOf(false, true, false), notes.map { it.prerelease })
    }

    @Test
    fun `patch-only releases with no body still appear within the version boundary`() {
        val patchOnly = release("v0.41.0.6", preview = true).copy(
            info = null,
            assets = listOf(
                GitHubAsset(
                    "Nyanime-Release-v3.json",
                    "https://github.com/owouwuiwi/nyanime/releases/download/v0.41.0.6/Nyanime-Release-v3.json",
                ),
            ),
        )
        val notes = ApplicationReleaseHistory.select(
            listOf(patchOnly, release("v0.43.0.0")),
            "0.41.0.2",
            "0.42.0.0",
            "Nyanime-Production",
        )
        assertEquals(listOf("0.41.0.6"), notes.map { it.version })
        assertEquals("", notes.single().info)
    }
}
