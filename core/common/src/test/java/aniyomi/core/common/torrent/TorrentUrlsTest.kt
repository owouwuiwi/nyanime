package aniyomi.core.common.torrent

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TorrentUrlsTest {
    private val server = "http://127.0.0.1:8090"

    @Test
    fun `signed torrent paths and magnets work in downloads and playback`() {
        for (url in listOf("https://example.test/episode.TORRENT?token=abc#fragment", "MAGNET:?xt=urn:btih:abc")) {
            assertTrue(isTorrentDownloadUrl(url, server))
            assertTrue(isTorrentPlaybackUrl(url, server))
        }
    }

    @Test
    fun `playback keeps legacy extensionless endpoints without interpreting query parameters as filenames`() {
        val legacy = "https://example.test/torrent?token=abc"
        val video = "https://example.test/episode.mp4?filename=archive.torrent"
        assertTrue(isTorrentPlaybackUrl(legacy, server))
        assertFalse(isTorrentDownloadUrl(legacy, server))
        assertFalse(isTorrentPlaybackUrl(video, server))
        assertFalse(isTorrentDownloadUrl(video, server))
    }

    @Test
    fun `only the configured origin is a local torrent server URL`() {
        assertTrue(isTorrentServerUrl("$server/stream?link=abc", server))
        assertFalse(isTorrentServerUrl("http://127.0.0.1:80900/stream?link=abc", server))
        assertFalse(isTorrentServerUrl("http://127.0.0.1:8090@example.test/stream?link=abc", server))
        assertFalse(isTorrentServerUrl("https://127.0.0.1:8090/stream?link=abc", server))
    }
}
