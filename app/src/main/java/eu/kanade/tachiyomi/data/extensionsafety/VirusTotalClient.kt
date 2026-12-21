package eu.kanade.tachiyomi.data.extensionsafety

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Authenticator
import okhttp3.Call
import okhttp3.Callback
import okhttp3.CookieJar
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink
import okio.ByteString
import java.io.IOException
import java.nio.charset.CharacterCodingException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** An isolated transport. Source cookies, app headers and shared HTTP logging must never see these calls. */
internal class VirusTotalClient(factory: Call.Factory? = null) {
    private val calls by lazy { factory ?: isolatedClient() }

    fun report(key: String, hash: String): Call {
        require(VirusTotalReports.hex.matches(hash))
        return calls.newCall(request(key, "files", hash).get().build())
    }

    fun analysis(key: String, id: String): Call {
        require(VirusTotalReports.analysisId.matches(id))
        return calls.newCall(request(key, "analyses", id).get().build())
    }

    fun upload(key: String, bytes: ByteString): Call {
        require(bytes.size.toLong() in 1..VirusTotalService.MAX_UPLOAD_BYTES)
        val part = object : RequestBody() {
            override fun contentType() = "application/vnd.android.package-archive".toMediaType()
            override fun contentLength() = bytes.size.toLong()
            override fun isOneShot() = true
            override fun writeTo(sink: BufferedSink) {
                sink.write(bytes)
            }
        }
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", "extension.apk", part)
            .build()
        return calls.newCall(request(key, "files").post(multipart).build())
    }

    private fun request(key: String, path: String, id: String? = null): Request.Builder {
        require(VirusTotalReports.hex.matches(key))
        require(id == null || !id.contains(key, ignoreCase = true))
        val url = BASE.newBuilder().addPathSegment(path)
        if (id != null) url.addPathSegment(id)
        return Request.Builder()
            .url(url.build())
            .header("Accept", "application/json")
            .header("Cache-Control", "no-store")
            .header(API_HEADER, key)
    }

    suspend fun execute(call: Call, parse: (JsonObject) -> VirusTotalResult): VirusTotalResult =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            if (!continuation.isActive) return@suspendCancellableCoroutine
            call.enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        continuation.resume(VirusTotalResult.NetworkError)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        val outcome = try {
                            response.use { read(it, parse) }
                        } catch (_: CharacterCodingException) {
                            VirusTotalResult.InvalidResponse
                        } catch (_: IOException) {
                            VirusTotalResult.NetworkError
                        } catch (_: Exception) {
                            VirusTotalResult.InvalidResponse
                        }
                        continuation.resume(outcome)
                    }
                },
            )
        }

    private fun read(response: Response, parse: (JsonObject) -> VirusTotalResult): VirusTotalResult {
        when (response.code) {
            200, 404 -> Unit
            401, 403 -> return VirusTotalResult.Denied
            413 -> return VirusTotalResult.FileTooLarge
            429 -> {
                val wait = response.header("Retry-After")?.trim()?.toLongOrNull()?.takeIf { it in 1L..86_400L }
                return VirusTotalResult.Quota(wait)
            }
            in 500..599, 408 -> return VirusTotalResult.NetworkError
            else -> return VirusTotalResult.InvalidResponse
        }
        val body = response.body
        if (body.contentLength() > MAX_RESPONSE) return VirusTotalResult.InvalidResponse
        val source = body.source()
        // Check the decoded stream too. A compressed or chunked response has no trustworthy length.
        if (source.request(MAX_RESPONSE + 1)) return VirusTotalResult.InvalidResponse
        val text = source.readByteArray().decodeToString(throwOnInvalidSequence = true)
        val document = Json.parseToJsonElement(text) as? JsonObject ?: return VirusTotalResult.InvalidResponse
        // Only a documented missing object can lead to the option to share a file.
        if (response.code == 404) {
            val error = document["error"] as? JsonObject
            return if (response.request.method == "GET" && error?.get("code") == JsonPrimitive("NotFoundError")) {
                VirusTotalResult.NotFound
            } else {
                VirusTotalResult.InvalidResponse
            }
        }
        val result = parse(document)
        if (result is VirusTotalResult.Submitted) {
            val secret = response.request.header(API_HEADER) ?: return VirusTotalResult.InvalidResponse
            if (result.analysisId.contains(secret, ignoreCase = true)) return VirusTotalResult.InvalidResponse
        }
        return result
    }

    companion object {
        private const val API_HEADER = "x-apikey"
        private const val MAX_RESPONSE = 2L * 1024 * 1024
        private val BASE = "https://www.virustotal.com/api/v3/".toHttpUrl()

        internal fun isolatedClient() = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .authenticator(Authenticator.NONE)
            .proxyAuthenticator(Authenticator.NONE)
            .cookieJar(CookieJar.NO_COOKIES)
            .cache(null)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .callTimeout(90, TimeUnit.SECONDS)
            .build()
    }
}
