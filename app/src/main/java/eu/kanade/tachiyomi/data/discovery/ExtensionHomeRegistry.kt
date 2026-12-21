package eu.kanade.tachiyomi.data.discovery

import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.anime.interactor.GetAnimeIncognitoState
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.data.layer.MangaLayerRegistry
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import nyanime.extension.internal.layerFilters
import tachiyomi.domain.discovery.SourceHomeAccess
import tachiyomi.domain.discovery.SourceHomeBrowseSource
import tachiyomi.domain.discovery.SourceHomeGroupAccess
import tachiyomi.domain.discovery.SourceHomeListing
import tachiyomi.domain.discovery.SourceHomeSource
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import java.util.IdentityHashMap

/** Installed capabilities only: no availability scans or network requests during discovery. */
class ExtensionHomeRegistry(
    private val manager: AnimeSourceManager,
    private val extensions: AnimeExtensionManager,
    private val visibility: DiscoverySourceService,
    private val preferences: SourcePreferences,
    private val base: BasePreferences,
    private val incognito: GetAnimeIncognitoState,
    private val manifests: ExtensionHomeManifestReader,
    private val layers: MangaLayerRegistry? = null,
) {
    private val cached = IdentityHashMap<AnimeExtension.Installed, List<ExtensionHomeManifest>>()
    private val projections = IdentityHashMap<AnimeSource, Projection>()
    private class Projection(
        val extension: AnimeExtension.Installed,
        val packageName: String,
        val revision: String,
        val layers: MangaLayerRegistry.HomeSnapshot?,
        val homes: List<SourceHomeSource>,
        val createdAt: Long = System.nanoTime(),
    )

    private fun changes() = combine(
        combine(
            manager.sources,
            manager.isInitialized,
            extensions.installedExtensionsFlow,
            layers?.revision ?: kotlinx.coroutines.flow.flowOf(0L),
        ) { _, _, _, _ -> Unit },
        combine(
            preferences.disabledAnimeSources().changes(),
            preferences.enabledLanguages().changes(),
            preferences.showNsfwSource().changes(),
        ) { _, _, _ -> Unit },
        combine(
            base.downloadedOnly().changes(),
            base.incognitoMode().changes(),
            preferences.incognitoAnimeExtensions().changes(),
        ) { _, _, _ -> Unit },
    ) { _, _, _ -> Unit }

    fun observe() = changes().map { current() }
        .runningFold(SourceHomeListing()) { previous, next -> if (next.loading) previous else next }
        .distinctUntilChanged().flowOn(Dispatchers.IO)

    fun observeAccess(key: String) = changes().map { access(key) }
        .distinctUntilChanged().flowOn(Dispatchers.IO)

    fun observeGroup(id: String) = changes().map { groupAccess(id) }
        .distinctUntilChanged().flowOn(Dispatchers.IO)

    @Synchronized
    fun current(): SourceHomeListing {
        if (!manager.isInitialized.value) return SourceHomeListing()
        val installed = extensions.installedExtensionsFlow.value
        val registered = manager.getAll().associateBy { it.id }
        val expected = installed.asSequence().flatMap { it.sources.asSequence() }.associateBy { it.id }
        // The extension manager, source manager and bridge registry publish in separate coroutines.
        if (expected.any { (id, source) -> registered[id] !== source }) return SourceHomeListing()
        val bridgeHomes = layers?.animeHomes(expected.values)
        if (layers != null && bridgeHomes == null) return SourceHomeListing()
        cached.keys.removeAll { previous -> installed.none { it === previous } }
        projections.keys.removeAll { expected[it.id] !== it }
        val homes = installed.flatMap { extension ->
            val baseRevision = extension.homeRevision()
            extension.sources.groupBy { it.id }.values.mapNotNull { it.singleOrNull() }.flatMap { source ->
                readSourceData sourceHomes@{
                    if (registered[source.id] !== source || !visibility.isEnabled(source, extension.isNsfw)) {
                        projections.remove(source)
                        return@sourceHomes emptyList()
                    }
                    // A row checks access repeatedly before and after each network, disk and
                    // presentation step. Reuse only its declarations, never permission decisions
                    // or mutable filters. Some sources change options without a registry event.
                    val projection = projections[source]
                    if (projection != null &&
                        projection.extension === extension &&
                        projection.packageName == extension.pkgName &&
                        projection.revision == baseRevision &&
                        projection.layers === bridgeHomes &&
                        System.nanoTime() - projection.createdAt < PROJECTION_NS
                    ) {
                        return@sourceHomes projection.homes
                    }
                    val native = cached.getOrPut(extension) { manifests.read(extension) }.filter {
                        it.source.name == source.name && it.source.lang == source.lang
                    }
                    val layerHome = bridgeHomes?.homes?.get(source)
                    val overlay = layerHome?.manifests.orEmpty()
                    if (native.isEmpty() && overlay.isEmpty()) return@sourceHomes emptyList()
                    val filters = source.layerFilters()
                    val declarations = overlay.filter {
                        ExtensionHomeFilters.sections(it, filters).isNotEmpty()
                    }.ifEmpty { native }
                    val layerRevision = layerHome?.revision.orEmpty()
                    val declarationsForSource = declarations.map { manifest ->
                        val revision = "$baseRevision:${manifest.hashCode()}:$layerRevision"
                        SourceHomeSource(
                            id = source.id,
                            revision = revision,
                            sections = ExtensionHomeFilters.sections(manifest, filters),
                            categories = ExtensionHomeFilters.categories(manifest, filters),
                            key = "${extension.pkgName}:${manifest.id}:${source.id}",
                            title = manifest.title,
                            sourceName = source.name,
                            language = source.lang,
                            search = ExtensionHomeFilters.search(manifest, filters),
                            homeId = manifest.id,
                            primary = manifest.primary,
                            browseFilters = ExtensionHomeFilters.browseFilters(manifest, filters),
                            random = ExtensionHomeFilters.random(manifest, filters),
                            randomEpisode = ExtensionHomeFilters.randomEpisode(manifest, filters),
                            branding = extensionHomeBranding(
                                extension.pkgName,
                                baseRevision,
                                manifest,
                                native,
                                revision,
                            ),
                        )
                    }
                    projections[source] = Projection(
                        extension,
                        extension.pkgName,
                        baseRevision,
                        bridgeHomes,
                        declarationsForSource,
                    )
                    declarationsForSource
                }.orEmpty()
            }
        }
        val orderedHomes = homes.distinctBy { it.key }.sortedWith(compareBy({ it.title }, { it.key }))
        val declared = homes.map { it.id }.toSet()
        val browseSources = installed.flatMap { extension ->
            val branding = extensionHomeBranding(extension.pkgName, extension.homeRevision())
            extension.sources.mapNotNull { source ->
                readSourceData browseSource@{
                    if (source.id in declared || registered[source.id] !== source) return@browseSource null
                    if (!visibility.isEnabled(source, extension.isNsfw)) return@browseSource null
                    SourceHomeBrowseSource(source.id, source.name, source.lang, branding)
                }
            }
        }.distinctBy { it.id }
        return SourceHomeListing(
            loading = false,
            homes = orderedHomes,
            nativeFallback = homes.none { it.primary } && browseSources.isNotEmpty(),
            browseSources = browseSources,
        )
    }

    private fun AnimeExtension.Installed.homeRevision() =
        "$versionCode:$versionName" + contentRevision?.let { ":$it" }.orEmpty()

    private companion object {
        const val PROJECTION_NS = 5_000_000_000L
    }

    private inline fun <T> readSourceData(read: () -> T): T? = try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    } catch (_: LinkageError) {
        // A source with an incompatible API must not hide the rest of the Home.
        null
    }

    fun access(key: String): SourceHomeAccess {
        val listing = current()
        val source = listing.homes.firstOrNull { it.key == key }
        return SourceHomeAccess(
            source = source,
            loading = listing.loading,
            offline = base.downloadedOnly().get(),
            isPrivate = incognito.await(source?.id),
        )
    }

    fun groupAccess(id: String): SourceHomeGroupAccess {
        val listing = current()
        val group = listing.groups.firstOrNull { it.id == id }
        val offline = base.downloadedOnly().get()
        return SourceHomeGroupAccess(
            group = group,
            providers = group?.providers.orEmpty().map { source ->
                SourceHomeAccess(source = source, offline = offline, isPrivate = incognito.await(source.id))
            },
            loading = listing.loading,
            offline = offline,
        )
    }
}
