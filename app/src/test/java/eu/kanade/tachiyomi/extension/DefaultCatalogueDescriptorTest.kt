package eu.kanade.tachiyomi.extension

import eu.kanade.tachiyomi.data.extensionstore.DefaultCatalogueDescriptor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class DefaultCatalogueDescriptorTest {
    private val url = "https://example.test/index.json"
    private val signer = "a".repeat(64)
    private val digest = "b".repeat(64)

    @Test fun `the published v1 descriptor can still pin the catalogue`() {
        val descriptor = DefaultCatalogueDescriptor.parse(
            """{"url":"$url","signer":"$signer","exploreApkSha256":"$digest"}""",
        )
        assertEquals(DefaultCatalogueDescriptor(url, signer), descriptor)
        assertEquals(descriptor, DefaultCatalogueDescriptor.parse("""{"url":"$url","signer":"$signer"}"""))
    }

    @Test fun `rejects an insecure catalogue URL and malformed pins`() {
        assertThrows(IllegalArgumentException::class.java) {
            DefaultCatalogueDescriptor("http://example.test/index.json", signer)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DefaultCatalogueDescriptor(url, "unknown")
        }
    }
}
