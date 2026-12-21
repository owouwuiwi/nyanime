package it.lorelore.nyanime.settings.meaning

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketException
import java.net.SocketTimeoutException
import java.security.MessageDigest

/** Only reconnect within this download. A fresh request never inherits a previous user's partial file. */
internal class GemmaTransfer(
    private val size: Long,
    private val sha256: String,
    private val connect: () -> HttpURLConnection,
) {
    suspend fun download(staging: File, report: suspend (Int) -> Unit): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(128 * 1024)
        var received = 0L
        var shownProgress = -1
        staging.outputStream().buffered().use { output ->
            repeat(3) { attempt ->
                currentCoroutineContext().ensureActive()
                val request = connect()
                try {
                    request.connectTimeout = 15_000
                    request.readTimeout = 30_000
                    request.setRequestProperty("Accept-Encoding", "identity")
                    if (received > 0) request.setRequestProperty("Range", "bytes=$received-")
                    if (!request.matches(received)) throw IOException("Unexpected model response")
                    request.inputStream.buffered().use { input ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read > size - received) return false
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            received += read
                            val percent = (received * 100 / size).toInt()
                            if (percent != shownProgress) {
                                shownProgress = percent
                                report(percent)
                            }
                        }
                    }
                    if (received < size) throw EOFException()
                } catch (failure: IOException) {
                    if (failure !is SocketTimeoutException && failure !is SocketException && failure !is EOFException) {
                        throw failure
                    }
                    if (received < size && attempt == 2) throw failure
                } finally {
                    request.disconnect()
                }
                if (received == size) return digest.digest().toHexString() == sha256
                delay(500L shl attempt)
            }
        }
        return false
    }

    private fun HttpURLConnection.matches(offset: Long): Boolean {
        if (offset == 0L) return responseCode == HttpURLConnection.HTTP_OK
        return responseCode == HttpURLConnection.HTTP_PARTIAL &&
            getHeaderField("Content-Range") == "bytes $offset-${size - 1}/$size"
    }
}
