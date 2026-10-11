package eu.kanade.tachiyomi.extension.manga.api

import eu.kanade.domain.extension.ExtensionCatalogueMedium
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.catalogueRequest
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.okio.decodeFromBufferedSource
import kotlinx.serialization.protobuf.ProtoBuf
import mihon.domain.extensionrepo.model.NetworkMangaExtensionStore
import okhttp3.OkHttpClient
import okio.BufferedSource
import okio.ByteString.Companion.decodeHex
import okio.buffer
import okio.gzip

internal class MangaExtensionCatalogueReader(
    private val client: OkHttpClient,
    private val json: Json,
    private val protoBuf: ProtoBuf,
) {
    suspend fun fetch(indexUrl: String): List<MangaExtension.Available> {
        val repoDir = indexUrl.substringBeforeLast('/')
        val (store, indexLocation) = client.newCall(catalogueRequest(indexUrl)).awaitSuccess().use { response ->
            val index = response.body.source().decompressIfGzipped().use { source ->
                when (source.peek().use { it.readByte() }) {
                    '['.code.toByte() -> return json.decodeFromBufferedSource<List<ExtensionJsonObject>>(source)
                        .toExtensions(repoDir)
                    '{'.code.toByte() -> json.decodeFromBufferedSource<NetworkMangaExtensionStore>(source)
                    else -> protoBuf.decodeFromByteArray<NetworkMangaExtensionStore>(source.readByteArray())
                }
            }
            index to response.request.url
        }

        val extensions = store.extensionList ?: run {
            val reference = store.extensionListUrl?.takeIf { it.isNotBlank() }
            val listUrl = requireNotNull(reference?.let(indexLocation::resolve)) {
                "Manga catalogue index has no valid extension list URL"
            }
            fetchSeparateList(listUrl.toString())
        }
        return extensions.toExtensions(repoDir)
    }

    private suspend fun fetchSeparateList(url: String): NetworkMangaExtensionStore.ExtensionList {
        return client.newCall(catalogueRequest(url)).awaitSuccess().use { response ->
            response.body.source().decompressIfGzipped().use { source ->
                if (source.request(1) && source.buffer[0] == '{'.code.toByte()) {
                    json.decodeFromBufferedSource<NetworkMangaExtensionStore.ExtensionList>(source)
                } else {
                    protoBuf.decodeFromByteArray<NetworkMangaExtensionStore.ExtensionList>(source.readByteArray())
                }
            }
        }
    }

    private fun BufferedSource.decompressIfGzipped(): BufferedSource {
        return if (rangeEquals(0, GZIP_MAGIC)) gzip().buffer() else this
    }

    private fun List<ExtensionJsonObject>.toExtensions(repoUrl: String): List<MangaExtension.Available> {
        return this.map {
            MangaExtension.Available(
                name = it.name.substringAfter("Tachiyomi: "),
                pkgName = it.pkg,
                versionName = it.version,
                versionCode = it.code,
                libVersion = it.version.substringBeforeLast('.').toDouble(),
                lang = it.lang,
                isNsfw = it.nsfw == 1,
                sources = it.sources?.map(extensionSourceMapper).orEmpty(),
                apkUrl = "$repoUrl/apk/${it.apk}",
                iconUrl = "$repoUrl/icon/${it.pkg}.png",
                repoUrl = repoUrl,
                distributionId = it.nyanimeDistributionId,
                advertisedHomeVersion = it.nyanimeHomeVersion,
                apkSha256 = it.sha256,
            )
        }
    }

    private fun NetworkMangaExtensionStore.ExtensionList.toExtensions(repoUrl: String): List<MangaExtension.Available> {
        return extensions.filter {
            ExtensionCatalogueMedium.accepts(it.medium, "manga")
        }.map { extension ->
            val lang = extension.sources.map { it.language }.toSet()
            MangaExtension.Available(
                name = extension.name,
                pkgName = extension.packageName,
                versionName = extension.versionName,
                versionCode = extension.versionCode,
                libVersion = extension.extensionLib.toDouble(),
                lang = if (lang.size == 1) lang.first() else "all",
                isNsfw = extension.contentWarning >= NetworkMangaExtensionStore.ContentWarning.MIXED,
                sources = extension.sources.map { source ->
                    MangaExtension.Available.MangaSource(
                        id = source.id,
                        lang = source.language,
                        name = source.name,
                        baseUrl = source.homeUrl,
                    )
                },
                apkUrl = extension.resources.apkUrl,
                iconUrl = extension.resources.iconUrl,
                repoUrl = repoUrl,
                distributionId = extension.nyanimeDistributionId,
                repositoryAliases = extension.repositoryAliases,
                advertisedHomeVersion = extension.nyanimeHomeVersion,
                apkSha256 = extension.sha256,
            )
        }
    }

    private companion object {
        val GZIP_MAGIC = "1f8b".decodeHex()
    }
}

@Serializable
private data class ExtensionJsonObject(
    val name: String,
    val pkg: String,
    val apk: String,
    val lang: String,
    val code: Long,
    val version: String,
    val nsfw: Int,
    val sources: List<ExtensionSourceJsonObject>?,
    val nyanimeDistributionId: String? = null,
    val nyanimeHomeVersion: Int? = null,
    val sha256: String? = null,
)

@Serializable
private data class ExtensionSourceJsonObject(
    val id: Long,
    val lang: String,
    val name: String,
    val baseUrl: String,
)

private val extensionSourceMapper: (ExtensionSourceJsonObject) -> MangaExtension.Available.MangaSource = {
    MangaExtension.Available.MangaSource(
        id = it.id,
        lang = it.lang,
        name = it.name,
        baseUrl = it.baseUrl,
    )
}
