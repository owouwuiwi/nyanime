package eu.kanade.tachiyomi.extension.manga.api

import eu.kanade.tachiyomi.network.HttpException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import mihon.domain.extensionrepo.model.NetworkMangaExtensionStore
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okio.Buffer
import okio.GzipSink
import okio.buffer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalSerializationApi::class)
class MangaExtensionCatalogueReaderTest {
    private val reader = MangaExtensionCatalogueReader(OkHttpClient(), Json, ProtoBuf)
    private val manga = NetworkMangaExtensionStore.Extension(
        name = "Manga catalogue example",
        packageName = "example.extension.manga",
        resources = NetworkMangaExtensionStore.Resources(
            apkUrl = "https://example.test/manga.apk",
            iconUrl = "https://example.test/manga.png",
        ),
        extensionLib = "1.4",
        versionCode = 4,
        versionName = "1.4.4",
        contentWarning = NetworkMangaExtensionStore.ContentWarning.SAFE,
        sources = emptyList(),
        medium = "manga",
    )
    private val list = NetworkMangaExtensionStore.ExtensionList(listOf(manga))
    private val store = NetworkMangaExtensionStore(
        name = "Example",
        badgeLabel = "Example",
        signingKey = "fixture",
        contact = NetworkMangaExtensionStore.Contact(
            website = "https://example.test",
            discord = "https://example.test/contact",
        ),
    )

    @Test
    fun `loads a separate JSON list relative to the final index URL`() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "/catalogue/index.json").build())
            server.enqueue(MockResponse(body = Json.encodeToString(store.copy(extensionListUrl = "lists/manga.json"))))
            val anime = manga.copy(packageName = "example.extension.anime", medium = "anime")
            server.enqueue(MockResponse(body = Json.encodeToString(list.copy(extensions = listOf(manga, anime)))))

            val extension = reader.fetch(server.url("/index.json").toString()).single()

            assertEquals(manga.packageName, extension.pkgName)
            assertEquals(manga.resources.apkUrl, extension.apkUrl)
            assertEquals("/index.json", server.takeRequest(5, TimeUnit.SECONDS)?.url?.encodedPath)
            assertEquals("/catalogue/index.json", server.takeRequest(5, TimeUnit.SECONDS)?.url?.encodedPath)
            assertEquals("/catalogue/lists/manga.json", server.takeRequest(5, TimeUnit.SECONDS)?.url?.encodedPath)
        }
    }

    @Test
    fun `loads a separate gzip compressed protobuf list`() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val metadata = store.copy(extensionListUrl = server.url("/lists/manga.pb").toString())
            server.enqueue(gzipResponse(ProtoBuf.encodeToByteArray(NetworkMangaExtensionStore.serializer(), metadata)))
            server.enqueue(
                gzipResponse(ProtoBuf.encodeToByteArray(NetworkMangaExtensionStore.ExtensionList.serializer(), list)),
            )

            val extension = reader.fetch(server.url("/index.pb").toString()).single()

            assertEquals(manga.packageName, extension.pkgName)
            assertEquals(manga.versionCode, extension.versionCode)
            assertEquals("/index.pb", server.takeRequest(5, TimeUnit.SECONDS)?.url?.encodedPath)
            assertEquals("/lists/manga.pb", server.takeRequest(5, TimeUnit.SECONDS)?.url?.encodedPath)
        }
    }

    @Test
    fun `keeps existing inline and legacy catalogues working`() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val inline = store.copy(extensionList = list, extensionListUrl = "unused.json")
            server.enqueue(MockResponse(body = Json.encodeToString(inline)))
            server.enqueue(
                MockResponse(
                    body = """
                        [{"name":"Tachiyomi: Example","pkg":"example.extension.legacy","apk":"legacy.apk",
                          "lang":"it","code":4,"version":"1.4.4","nsfw":0,"sources":null}]
                    """.trimIndent(),
                ),
            )

            assertEquals(manga.packageName, reader.fetch(server.url("/index.json").toString()).single().pkgName)
            val legacy = reader.fetch(server.url("/legacy/index.min.json").toString()).single()

            assertEquals("example.extension.legacy", legacy.pkgName)
            assertEquals(server.url("/legacy/apk/legacy.apk").toString(), legacy.apkUrl)
            assertEquals(2, server.requestCount)
        }
    }

    @Test
    fun `accepts an empty separate protobuf list`() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val metadata = store.copy(extensionListUrl = "empty.pb")
            server.enqueue(MockResponse(body = Json.encodeToString(metadata)))
            server.enqueue(
                gzipResponse(
                    ProtoBuf.encodeToByteArray(
                        NetworkMangaExtensionStore.ExtensionList.serializer(),
                        NetworkMangaExtensionStore.ExtensionList(emptyList()),
                    ),
                ),
            )

            assertTrue(reader.fetch(server.url("/index.json").toString()).isEmpty())
        }
    }

    @Test
    fun `reports a missing external list as an HTTP error`() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse(body = Json.encodeToString(store.copy(extensionListUrl = "missing.json"))))
            server.enqueue(MockResponse(code = 404))

            val result = runCatching { reader.fetch(server.url("/index.json").toString()) }
            val error = assertInstanceOf(HttpException::class.java, result.exceptionOrNull())

            assertEquals(404, error.code)
        }
    }

    private fun gzipResponse(data: ByteArray): MockResponse {
        val body = Buffer()
        GzipSink(body).buffer().use { it.write(data) }
        return MockResponse.Builder().body(body).build()
    }
}
