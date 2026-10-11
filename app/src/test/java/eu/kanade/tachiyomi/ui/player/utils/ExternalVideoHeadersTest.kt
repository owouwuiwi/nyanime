package eu.kanade.tachiyomi.ui.player.utils

import okhttp3.Headers
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ExternalVideoHeadersTest {
    @Test
    fun `the first and repeated headers keep their values`() {
        val headers = Headers.Builder()
            .add("referer", "https://example.invalid/watch")
            .add("x-token", "first")
            .add("X-TOKEN", "second")
            .build()

        assertEquals(
            listOf("Referer" to "https://example.invalid/watch", "X-Token" to "first", "X-Token" to "second"),
            headers.externalHeaderPairs(),
        )
    }
}
