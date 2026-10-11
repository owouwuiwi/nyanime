package eu.kanade.tachiyomi.data.download.anime

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal data class DownloadVideoProbe(val durationSeconds: Double?, val framesPerSecond: Double?) {
    fun progress(videoFrames: Int): Int? {
        val duration = durationSeconds ?: return null
        val frameRate = framesPerSecond ?: return null
        if (videoFrames <= 0) return null
        // Output timestamps can advance to a late subtitle cue before the video gets there.
        return (videoFrames / frameRate / duration * 100).toInt().coerceIn(0, 99)
    }

    companion object {
        const val FFPROBE_ARGS = "-v quiet -show_entries format=duration:stream=codec_type,avg_frame_rate -of json"
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(report: String): DownloadVideoProbe? = try {
            val result = json.decodeFromString<Report>(report)
            DownloadVideoProbe(
                result.format?.duration?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 },
                result.streams.firstOrNull { it.codecType == "video" }?.averageFrameRate?.let(::parseFrameRate),
            )
        } catch (_: SerializationException) {
            null
        }

        private fun parseFrameRate(rate: String): Double? {
            val numerator = rate.substringBefore('/').toDoubleOrNull() ?: return null
            val denominator = rate.substringAfter('/', "1").toDoubleOrNull() ?: return null
            return (numerator / denominator).takeIf { it.isFinite() && it > 0 }
        }
    }

    @Serializable
    private data class Report(val format: Format? = null, val streams: List<Stream> = emptyList())

    @Serializable
    private data class Format(val duration: String? = null)

    @Serializable
    private data class Stream(
        @SerialName("codec_type") val codecType: String? = null,
        @SerialName("avg_frame_rate") val averageFrameRate: String? = null,
    )
}
