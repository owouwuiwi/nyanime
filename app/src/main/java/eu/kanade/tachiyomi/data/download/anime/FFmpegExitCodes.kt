// Modified for Nyanime.
package eu.kanade.tachiyomi.data.download.anime

import java.io.IOException

internal fun ffmpegDownloadFailure(code: Int?, httpStatus: Int?): IOException {
    if (code == NO_SPACE) return VideoStorageException("Spazio insufficiente per salvare il video.")
    val status = httpStatus ?: code?.let(HTTP_EXIT_CODES::get)
    if (status != null) return VideoHttpException(status)
    if (code == null) return IOException("Download interrotto. Controlla la connessione e riprova.")
    val explanation = FFMPEG_EXIT_CODES[code]?.let { ": $it" }.orEmpty()
    return IOException("Download interrotto (FFmpeg $code$explanation).")
}

// FFERRTAG in libavutil/error.h
private fun avErrorTag(a: Int, b: Char, c: Char, d: Char): Int =
    -(a or (b.code shl 8) or (c.code shl 16) or (d.code shl 24))

private const val NO_SPACE = -28
private const val HTTP_ERROR_TAG = 0xF8

private val HTTP_EXIT_CODES = listOf(400, 401, 403, 404).associateBy { status ->
    val digits = status.toString()
    avErrorTag(HTTP_ERROR_TAG, digits[0], digits[1], digits[2])
}

private val FFMPEG_EXIT_CODES = mapOf(
    avErrorTag('I'.code, 'N', 'D', 'A') to "Invalid data found when processing input",
    avErrorTag('E'.code, 'O', 'F', ' ') to "End of file",
    avErrorTag(HTTP_ERROR_TAG, '4', 'X', 'X') to "Server returned 4XX Client Error",
    avErrorTag(HTTP_ERROR_TAG, '5', 'X', 'X') to "Server returned 5XX Server Error",
    // AVERROR(errno)
    -5 to "I/O error",
    -104 to "Connection reset by peer",
    -110 to "Connection timed out",
    -111 to "Connection refused",
)
