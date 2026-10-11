package eu.kanade.tachiyomi.data.download.anime

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DownloadVideoProbeTest {
    @Test fun `progress uses the first mapped video when a subtitle starts late`() {
        val probe = checkNotNull(
            DownloadVideoProbe.parse(
                """
                {
                  "streams": [
                    {"codec_type": "subtitle", "avg_frame_rate": "0/0", "start_time": "85"},
                    {"codec_type": "video", "avg_frame_rate": "24000/1001"},
                    {"codec_type": "video", "avg_frame_rate": "60/1"}
                  ],
                  "format": {"duration": "100"}
                }
                """.trimIndent(),
            ),
        )

        assertEquals(24000.0 / 1001, probe.framesPerSecond)
        assertNull(probe.progress(0))
        assertEquals(10, probe.progress(240))
        assertEquals(99, probe.progress(2400))
    }

    @Test fun `unknown and invalid probe output leave progress indeterminate`() {
        assertNull(DownloadVideoProbe.parse("trace without JSON"))
        val report = """
            {"streams": [{"codec_type": "video", "avg_frame_rate": "0/0"}], "format": {"duration": "N/A"}}
        """.trimIndent()
        assertNull(DownloadVideoProbe.parse(report)?.progress(200))
    }

    @Test fun `known FFmpeg failures retain actionable error types`() {
        assertEquals(403, (ffmpegDownloadFailure(-858797304, null) as VideoHttpException).status)
        assertEquals(429, (ffmpegDownloadFailure(1, 429) as VideoHttpException).status)
        assertEquals(VideoStorageException::class, ffmpegDownloadFailure(-28, null)::class)
        assertEquals("Download interrotto (FFmpeg -110: Connection timed out).", ffmpegDownloadFailure(-110, null).message)
        assertEquals("Download interrotto (FFmpeg 1).", ffmpegDownloadFailure(1, null).message)
    }
}
