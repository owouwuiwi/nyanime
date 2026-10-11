package eu.kanade.tachiyomi.data.imported

import eu.kanade.tachiyomi.data.layer.MangaLayerDeclaration
import eu.kanade.tachiyomi.data.layer.MangaLayerTarget
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.security.MessageDigest

@Serializable
data class ExtensionPackageSource(val id: Long, val name: String, val language: String)

@Serializable
data class ExtensionPackageManifest(
    val schema: Int,
    val packageName: String,
    val name: String,
    val versionCode: Long,
    val versionName: String,
    val medium: String,
    val extensionLib: Double,
    val entryPoints: List<String>,
    val sources: List<ExtensionPackageSource>,
    val nsfw: Boolean = false,
    val torrent: Boolean = false,
    val hashes: Map<String, String>,
    val dormantSources: List<ExtensionPackageSource> = emptyList(),
    val addon: ImportedAddonDeclaration? = null,
    val guide: EpisodeGuideDeclaration? = null,
    val minHostVersionCode: Long? = null,
    val maxHostVersionCode: Long? = null,
    val minHostVersionName: String? = null,
    val maxHostVersionName: String? = null,
    val optionalFactories: List<String> = emptyList(),
    val mangaLayer: MangaLayerDeclaration? = null,
) {
    companion object {
        const val MANGA_LAYER = "manga-layer"
        const val LAYER = "layer"
        val supportedMedia: Set<String> = setOf("anime", "manga", "addon", "guide", "tv", "news", "novel", MANGA_LAYER, LAYER)
        private val factoryName = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_$]*)+")
    }

    val hostVersions get() = eu.kanade.domain.extension.AddonHostVersions(
        minHostVersionCode,
        maxHostVersionCode,
        minHostVersionName,
        maxHostVersionName,
    )
    val knownSourceIds: Set<Long> get() = (sources + dormantSources).map { it.id }.toSet()

    val isLayer get() = medium == MANGA_LAYER || medium == LAYER
    internal val isRetiredExploreFeed get() = medium == "addon" && addon?.activation == "explore_feed"

    fun validMangaLayer(): Boolean = isLayer &&
        schema == 2 &&
        extensionLib == 1.0 &&
        hostVersions.valid &&
        mangaLayer?.let { declaration ->
            declaration.api == 1 &&
                declaration.valid() &&
                declaration.targets.none { it.packageName == packageName } &&
                (medium != MANGA_LAYER || declaration.targets.all { it.medium == "manga" })
        } == true &&
        sources.isEmpty() &&
        dormantSources.isEmpty() &&
        optionalFactories.isEmpty() &&
        hashes.isEmpty() &&
        addon == null &&
        guide == null &&
        !torrent &&
        entryPoints.size <= 1 &&
        entryPoints.all { it.matches(factoryName) }

    fun preservesMangaLayerScope(previous: ExtensionPackageManifest): Boolean = validMangaLayer() &&
        previous.validMangaLayer() &&
        medium == previous.medium &&
        isWithinLayerPermissions(previous) &&
        (entryPoints.isEmpty() || previous.entryPoints.isNotEmpty()) &&
        nsfw == previous.nsfw

    private fun isWithinLayerPermissions(previous: ExtensionPackageManifest): Boolean {
        val current = layerPermissions()
        val approved = previous.layerPermissions()
        return current.keys == approved.keys && current.all { (base, capabilities) ->
            approved.getValue(base).containsAll(capabilities)
        }
    }

    private data class LayerBase(val medium: String, val packageName: String, val sourceId: Long, val signer: String)

    private fun MangaLayerTarget.base() = LayerBase(medium, packageName, sourceId, signer)

    private fun layerPermissions(): Map<LayerBase, Set<String>> = mangaLayer?.targets.orEmpty().associate {
        it.base() to it.capabilities
    }

    fun addedLayerCapabilities(previous: ExtensionPackageManifest): List<MangaLayerTarget> {
        val approved = previous.layerPermissions()
        return mangaLayer?.targets.orEmpty().mapNotNull { target ->
            val additions = target.capabilities - approved[target.base()].orEmpty()
            if (additions.isEmpty()) null else target.copy(capabilities = additions)
        }
    }

    fun validSourceIdentities(): Boolean {
        if (isLayer) return validMangaLayer()
        if (medium == "news") return sources.isEmpty() && dormantSources.isEmpty()
        if (medium == "guide") return sources.isEmpty() && dormantSources.isEmpty() && guide?.valid() == true
        if (medium == "addon") return sources.isEmpty() && dormantSources.isEmpty() && addon?.valid() == true
        val all = sources + dormantSources
        return sources.isNotEmpty() &&
            all.size <= 128 &&
            all.all { it.id != 0L && it.name.length in 1..200 && it.language.length in 2..10 } &&
            knownSourceIds.size == all.size
    }

    fun preservesSourceIds(ids: Collection<Long>): Boolean =
        validSourceIdentities() &&
            (
                if (medium in
                    setOf("addon", "guide", "news", MANGA_LAYER, LAYER)
                ) {
                    ids.isEmpty()
                } else {
                    ids.isNotEmpty() && knownSourceIds.containsAll(ids)
                }
                )
}

@Serializable
data class ImportedAddonDeclaration(
    val api: Int,
    val activation: String,
    val actionLabel: Map<String, String>,
    val actionSummary: Map<String, String>,
    val descriptions: Map<String, String>,
    val sourceUrl: String? = null,
    val holdMillis: Long = 0,
) {
    val isLogoHold get() = activation == "hold_logo" && holdMillis in 500L..3_000L
    fun valid(): Boolean = api in 1..2 &&
        (activation == "more_action" && holdMillis == 0L || isLogoHold) &&
        texts(actionLabel, 128) &&
        texts(actionSummary, 256) &&
        texts(descriptions, 4096) &&
        (sourceUrl == null || ExtensionPackageMetadata.validBundleUrl(sourceUrl))
    private fun texts(values: Map<String, String>, max: Int) =
        values.isNotEmpty() &&
            values.size <= 50 &&
            "en" in values &&
            values.all { (locale, value) ->
                locale.matches(Regex("[A-Za-z0-9-]{1,35}")) &&
                    value.isNotBlank() &&
                    value.length <= max
            }
    fun text(values: Map<String, String>, locale: java.util.Locale): String =
        values[locale.toLanguageTag()] ?: values[locale.language] ?: requireNotNull(values["en"])
}

object ExtensionPackageMetadata {
    val json = Json { ignoreUnknownKeys = true }

    /** Bundle endpoints may be opaque CDN URLs; their contents are authenticated separately. */
    fun validBundleUrl(value: String): Boolean = runCatching {
        val url = URI(value)
        url.scheme == "https" &&
            !url.host.isNullOrBlank() &&
            url.rawUserInfo == null &&
            url.rawFragment == null &&
            !url.rawPath.isNullOrBlank()
    }.getOrDefault(false)

    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }
}
