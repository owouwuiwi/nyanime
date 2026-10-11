package eu.kanade.tachiyomi.data.extensionsafety

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.CookieJar
import okhttp3.MultipartBody
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.ByteString.Companion.encodeUtf8
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The terminal interceptor always replies locally. It never calls proceed or opens a socket. */
class VirusTotalServiceTest {
    @TempDir
    lateinit var directory: File

    private val fakeKey = "bc".repeat(32)
    private val bytes = "PK-local-test-only".encodeUtf8()
    private val hash = bytes.sha256().hex()
    private val id = "Fixture_7-9=="
    private val receipt = """{"data":{"type":"analysis","id":"$id"}}"""
    private val missing = """{"error":{"code":"NotFoundError","message":"File unknown"}}"""
    private val captured = CopyOnWriteArrayList<Request>()
    private val vault = Credentials()
    private val disk = VirusTotalMemory()
    private val file by lazy { File(directory, "private-name.apk").apply { writeBytes(bytes.toByteArray()) } }

    private class Credentials : VirusTotalCredentials {
        private var value: String? = null
        var unavailable = false

        override fun read(): String? {
            if (unavailable) throw IOException("unavailable")
            return value
        }

        override fun save(apiKey: String) {
            if (unavailable) throw IOException(apiKey)
            value = apiKey
        }

        override fun clear() {
            value = null
        }
    }

    private fun Request.reply(
        code: Int,
        body: ResponseBody = "{}".toResponseBody(),
    ) = Response.Builder().request(this).protocol(Protocol.HTTP_1_1).code(code).message("Fixture").body(body)

    private suspend fun service(
        enabled: Boolean = true,
        respond: (Request) -> Response = { it.reply(404).build() },
    ): VirusTotalService {
        val transport = VirusTotalClient.isolatedClient().newBuilder()
            .addInterceptor { chain ->
                val request = chain.request()
                captured += request
                respond(request)
            }.build()
        val quota = VirusTotalQuota(disk) { 1_700_000_000_000L }
        val manager = VirusTotalService(vault, quota, VirusTotalClient(transport))
        withTimeout(5_000) { manager.status.first { it != VirusTotalStatus.LOADING } }
        if (enabled) assertEquals(VirusTotalKeyResult.SAVED, manager.saveKey(fakeKey))
        return manager
    }

    @Test
    fun isolatedTransportHasNoSharedStateOrAutomaticRetries() {
        val client = VirusTotalClient.isolatedClient()
        assertTrue(client.interceptors.isEmpty())
        assertTrue(client.networkInterceptors.isEmpty())
        assertFalse(client.retryOnConnectionFailure)
        assertFalse(client.followRedirects)
        assertFalse(client.followSslRedirects)
        assertNull(client.cache)
        assertSame(CookieJar.NO_COOKIES, client.cookieJar)
        assertTrue(client.callTimeoutMillis > 0 && client.readTimeoutMillis > 0 && client.writeTimeoutMillis > 0)
    }

    @Test
    fun settingsNeverContactTheNetworkAndDisablingErasesTheCredential() = runBlocking {
        val api = service(enabled = false)
        assertEquals(VirusTotalStatus.DISABLED, api.status.value)
        assertEquals(VirusTotalResult.Disabled, api.checkReport(hash))
        assertEquals(VirusTotalResult.Disabled, api.checkAnalysis(id, hash))
        assertEquals(VirusTotalResult.Disabled, api.upload(file, hash, confirmed = true))
        for (invalid in listOf("", "a".repeat(63), "g".repeat(64), "a".repeat(65), fakeKey + "\n")) {
            assertEquals(VirusTotalKeyResult.INVALID, api.saveKey(invalid))
        }
        assertNull(vault.read())
        assertEquals(VirusTotalKeyResult.SAVED, api.saveKey(fakeKey))
        assertEquals(VirusTotalStatus.ENABLED, api.status.value)
        assertEquals(VirusTotalStatus.ENABLED, service(enabled = false).status.value)
        assertTrue(api.disable())
        assertEquals(VirusTotalStatus.DISABLED, api.status.value)
        assertNull(vault.read())
        assertEquals(VirusTotalStatus.DISABLED, service(enabled = false).status.value)
        assertTrue(captured.isEmpty())
    }

    @Test
    fun brokenStorageAndErrorsNeverExposeSecrets() = runBlocking {
        vault.unavailable = true
        val api = service(enabled = false)
        assertEquals(VirusTotalStatus.UNAVAILABLE, api.status.value)
        assertEquals(VirusTotalKeyResult.FAILED, api.saveKey(fakeKey))
        assertEquals(VirusTotalResult.Disabled, api.checkReport(hash))
        assertTrue(captured.isEmpty())
        vault.unavailable = false
        val reflected = """{"data":{"type":"analysis","id":"$fakeKey"}}"""
        val isolated = service { it.reply(200, reflected.toResponseBody()).build() }
        assertEquals(VirusTotalResult.InvalidResponse, isolated.upload(file, hash, true))
        assertEquals(VirusTotalResult.InvalidResponse, isolated.checkAnalysis(fakeKey, hash))
        assertEquals(VirusTotalResult.InvalidResponse, isolated.checkReport(fakeKey))
        assertEquals(1, captured.size)
    }

    @Test
    fun uploadRequiresSeparateConfirmationExactDigestAndBoundedRegularFile() = runBlocking {
        val api = service()
        assertEquals(VirusTotalResult.ConfirmationRequired, api.upload(file, hash, false))
        assertEquals(VirusTotalResult.InvalidFile, api.checkReport("../../unsafe"))
        assertEquals(VirusTotalResult.InvalidResponse, api.checkAnalysis("a/../../unsafe", hash))
        assertEquals(VirusTotalResult.InvalidFile, api.upload(directory, hash, true))
        file.writeText("modified")
        assertEquals(VirusTotalResult.InvalidFile, api.upload(file, hash, true))
        file.writeBytes(ByteArray(0))
        assertEquals(VirusTotalResult.InvalidFile, api.upload(file, hash, true))
        val oversized = object : File(file.absolutePath) {
            override fun length() = VirusTotalService.MAX_UPLOAD_BYTES + 1
        }
        assertEquals(VirusTotalResult.FileTooLarge, api.upload(oversized, hash, true))
        assertTrue(captured.isEmpty())
        assertNull(disk.read())
    }

    @Test
    fun uploadUsesVerifiedBytesAndProgressIsAlwaysASeparateGet() = runBlocking {
        val api = service { request ->
            if (request.method == "POST") {
                file.writeText("replaced after verification")
                request.reply(200, receipt.toResponseBody()).build()
            } else {
                val queued = """{"data":{"type":"analysis","id":"$id","attributes":{"status":"queued"}}}"""
                request.reply(200, queued.toResponseBody()).build()
            }
        }
        val ticket = VirusTotalResult.Submitted(id)
        assertEquals(ticket, api.upload(file, hash.uppercase(), confirmed = true))
        val upload = captured.single()
        assertEquals("https://www.virustotal.com/api/v3/files", upload.url.toString())
        assertEquals("POST", upload.method)
        assertTrue(fakeKey == upload.header("x-apikey"))
        val body = upload.body as MultipartBody
        assertTrue(body.isOneShot())
        val part = body.parts.single()
        assertEquals(
            "form-data; name=\"file\"; filename=\"extension.apk\"",
            part.headers?.get("Content-Disposition"),
        )
        val target = Buffer()
        part.body.writeTo(target)
        assertEquals(bytes, target.readByteString())
        file.writeBytes(bytes.toByteArray())
        assertEquals(ticket, api.upload(file, hash, confirmed = true))
        assertEquals(VirusTotalResult.Pending, api.checkAnalysis(id, hash))
        assertEquals(listOf("POST", "GET"), captured.map { it.method })
        assertEquals("/api/v3/analyses/$id", captured.last().url.encodedPath)
        assertNull(captured.last().body)
    }

    @Test
    fun uncertainUploadCannotBeRetriedUntilAManualHashCheck() = runBlocking {
        val api = service { request ->
            if (request.method == "POST") throw IOException(fakeKey)
            request.reply(404, missing.toResponseBody()).build()
        }
        assertEquals(VirusTotalResult.NetworkError, api.upload(file, hash, true))
        assertEquals(VirusTotalResult.Pending, api.upload(file, hash, true))
        assertEquals(VirusTotalResult.NotFound, api.checkReport(hash.uppercase()))
        assertEquals(listOf("POST", "GET"), captured.map { it.method })
        assertEquals("/api/v3/files/$hash", captured.last().url.encodedPath)
        assertNull(captured.last().body)
        assertEquals(VirusTotalResult.ConfirmationRequired, api.upload(file, hash, false))
        assertEquals(2, captured.size)
    }

    @Test
    fun onlyAGenuineMissingObjectResponseCanOfferAnUpload() = runBlocking {
        val replies = listOf("<html>Missing</html>", "{}", missing, missing)
        val api = service { it.reply(404, replies[captured.lastIndex].toResponseBody()).build() }
        assertEquals(VirusTotalResult.InvalidResponse, api.checkReport(hash))
        assertEquals(VirusTotalResult.InvalidResponse, api.checkReport(hash))
        assertEquals(VirusTotalResult.NotFound, api.checkReport(hash))
        assertEquals(VirusTotalResult.InvalidResponse, api.upload(file, hash, confirmed = true))
    }

    @Test
    fun rateLimitAndErrorPayloadsNeverTurnIntoVerdicts() = runBlocking {
        val codes = listOf(401, 403, 302, 429)
        val api = service { request ->
            request.reply(codes[captured.lastIndex], fakeKey.toResponseBody())
                .header("Retry-After", "90")
                .header("Location", "https://example.invalid/")
                .build()
        }
        assertEquals(VirusTotalResult.Denied, api.checkReport(hash))
        assertEquals(VirusTotalResult.Denied, api.checkReport(hash))
        assertEquals(VirusTotalResult.InvalidResponse, api.checkReport(hash))
        assertEquals(VirusTotalResult.Quota(90), api.checkReport(hash))
        assertEquals(VirusTotalResult.Quota(90), api.checkAnalysis(id, hash))
        assertEquals(4, captured.size)
        assertTrue(captured.all { it.url.host == "www.virustotal.com" && it.url.isHttps })
    }

    @Test
    fun invalidJsonAndOversizedChunkedResponsesAreRejected() = runBlocking {
        val oversized = object : ResponseBody() {
            override fun contentType() = null
            override fun contentLength() = -1L
            override fun source() = Buffer().write(ByteArray(2 * 1024 * 1024 + 1))
        }
        val replies = listOf("{".toResponseBody(), oversized, byteArrayOf(0xff.toByte()).toResponseBody())
        val api = service { request -> request.reply(200, replies[captured.lastIndex]).build() }
        repeat(3) { assertEquals(VirusTotalResult.InvalidResponse, api.checkReport(hash)) }
    }

    @Test
    fun disablingCancelsActiveCallsAndRejectsLateResponses() = runBlocking {
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val api = service { request ->
            started.countDown()
            finish.await(5, TimeUnit.SECONDS)
            request.reply(200, receipt.toResponseBody()).build()
        }
        val transfer = async(Dispatchers.IO) { api.upload(file, hash, true) }
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS))
            assertEquals(VirusTotalResult.Pending, api.upload(file, hash, true))
            assertTrue(api.disable())
        } finally {
            finish.countDown()
        }
        assertEquals(VirusTotalResult.Disabled, transfer.await())
        assertEquals(1, captured.size)
        assertNull(vault.read())
    }

    @Test
    fun callerCancellationStopsReceivingTheResponse() = runBlocking {
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val api = service { request ->
            started.countDown()
            finish.await(5, TimeUnit.SECONDS)
            request.reply(404).build()
        }
        val transfer = async(Dispatchers.IO) { api.checkReport(hash) }
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS))
            transfer.cancelAndJoin()
            assertTrue(transfer.isCancelled)
        } finally {
            finish.countDown()
        }
        assertEquals(1, captured.size)
    }
}
