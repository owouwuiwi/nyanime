package eu.kanade.presentation.more.settings.screen.browse

import android.app.Application
import eu.kanade.presentation.navigation.StateScreenModel
import eu.kanade.presentation.navigation.screenModelScope
import eu.kanade.domain.extension.ExtensionCatalogueLink
import eu.kanade.domain.extension.ExtensionCatalogueTrust
import eu.kanade.domain.extension.ImportExtensionCatalogue
import eu.kanade.domain.extension.UnifiedExtensionCatalogue
import eu.kanade.domain.extension.UnifiedExtensionCatalogue.LinkedCatalogue
import eu.kanade.domain.extension.VerifiedLinkedCatalogue
import eu.kanade.tachiyomi.data.extensionstore.ExtensionStoreRepository
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.catalogueRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import mihon.data.extension.anime.service.AnimeExtensionStoreService
import mihon.domain.extension.anime.model.AnimeExtensionStore
import mihon.domain.extension.anime.repository.AnimeExtensionStoreRepository
import mihon.domain.extensionrepo.manga.repository.MangaExtensionRepoRepository
import mihon.domain.extensionrepo.model.ExtensionRepo
import mihon.domain.extensionrepo.service.ExtensionRepoService
import tachiyomi.core.common.util.lang.launchIO
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.coroutines.coroutineContext

class ExtensionCatalogueScreenModel(url: String) :
    StateScreenModel<ExtensionCatalogueScreenModel.State>(State.Edit) {
    private val anime: AnimeExtensionStoreRepository = Injekt.get()
    private val manga: MangaExtensionRepoRepository = Injekt.get()
    private var currentUrl = url

    init {
        if (url.isNotBlank()) load()
    }

    fun load() {
        inspect(currentUrl)
    }

    fun edit() {
        if ((state.value as? State.Confirm)?.processing != true && state.value != State.Loading) {
            mutableState.value = State.Edit
        }
    }

    fun inspect(url: String) {
        if (state.value == State.Loading || (state.value as? State.Confirm)?.processing == true) return
        currentUrl = url
        mutableState.value = State.Loading
        screenModelScope.launchIO {
            val link = ExtensionCatalogueLink.parse(url)
            try {
                mutableState.value = unifiedPreview(link) ?: nativePreview(url)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.value = State.Failed(
                    driveFolder = link is ExtensionCatalogueLink.DriveFolder,
                    driveFile = link is ExtensionCatalogueLink.Index && link.isDrive,
                )
            }
        }
    }

    private suspend fun unifiedPreview(link: ExtensionCatalogueLink?): State.Preview? {
        if (link == null) return null
        val network: NetworkHelper = Injekt.get()
        val indexUrl = when (link) {
            is ExtensionCatalogueLink.Index -> link.url
            is ExtensionCatalogueLink.DriveFolder -> DriveCatalogueResolver.resolve(link, network.catalogueClient)
        }
        val raw = network.catalogueClient.newCall(catalogueRequest(indexUrl)).awaitSuccess().use { response ->
            val source = response.body.source()
            require(!source.request(UnifiedExtensionCatalogue.MAX_BYTES + 1))
            source.readUtf8()
        }
        val isDrive = link is ExtensionCatalogueLink.DriveFolder || link is ExtensionCatalogueLink.Index && link.isDrive
        val root = runCatching { Json.parseToJsonElement(raw) }.getOrNull() as? JsonObject
        if (!isDrive && root?.keys?.any { it in UNIFIED_FIELDS } != true) return null
        val catalogue = UnifiedExtensionCatalogue.parse(raw)
        val animeStores = anime.getAll()
        val mangaRepos = manga.getAll()
        val configuredSigners = animeStores.map { it.indexUrl to it.signingKey } +
            mangaRepos.map { it.baseUrl to it.signingKeyFingerprint }
        val linkedCatalogues = coroutineScope {
            catalogue.catalogues.map { reference ->
                async {
                    val conflicts = configuredSigners.any { (configuredUrl, signer) ->
                        reference.isAt(configuredUrl) && !reference.signingKey.equals(signer, ignoreCase = true)
                    }
                    if (reference.isAt(indexUrl) || conflicts) {
                        LinkedCataloguePreview.Mismatch(reference)
                    } else {
                        verifyLinkedCatalogue(reference)
                    }
                }
            }.awaitAll()
        }
        return State.Preview(catalogue, indexUrl, linkedCatalogues)
    }

    private suspend fun nativePreview(url: String): State.NativePreview = coroutineScope {
        require(ExtensionCatalogueLink.isLegacyRepositoryUrl(url))
        val video = async { Injekt.get<AnimeExtensionStoreService>().fetch(url).getOrNull() }
        val reading = async { Injekt.get<ExtensionRepoService>().fetchRepoDetails(url) }
        val candidates = listOfNotNull(
            video.await()?.let { NativeCatalogue.Anime(it) },
            reading.await()?.let { NativeCatalogue.Manga(it) },
        ).filter {
            ExtensionCatalogueTrust.validRepository(it.address) && it.name.isNotBlank() && it.signer.isNotBlank()
        }
        require(candidates.isNotEmpty())
        State.NativePreview(candidates, candidates.singleOrNull())
    }

    private suspend fun verifyLinkedCatalogue(reference: LinkedCatalogue): LinkedCataloguePreview =
        try {
            when (reference.type) {
                LinkedCatalogue.Type.ANIME -> {
                    val store = Injekt.get<AnimeExtensionStoreService>().fetch(reference.url).getOrThrow()
                    verifiedLink(reference, store.name) { VerifiedLinkedCatalogue.Anime(reference, store) }
                }
                LinkedCatalogue.Type.MANGA -> {
                    val repo = Injekt.get<ExtensionRepoService>().fetchRepoDetails(reference.url)
                    coroutineContext.ensureActive()
                    if (repo == null) {
                        LinkedCataloguePreview.Unavailable(reference)
                    } else {
                        verifiedLink(reference, repo.name) { VerifiedLinkedCatalogue.Manga(reference, repo) }
                    }
                }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            LinkedCataloguePreview.Unavailable(reference)
        }

    private inline fun verifiedLink(
        reference: LinkedCatalogue,
        name: String,
        verify: () -> VerifiedLinkedCatalogue,
    ): LinkedCataloguePreview = try {
        LinkedCataloguePreview.Verified(verify())
    } catch (_: IllegalArgumentException) {
        LinkedCataloguePreview.Mismatch(reference, name.takeIf(String::isNotBlank))
    }

    fun trustExtensions(enabled: Boolean) {
        val preview = state.value as? State.Preview ?: return
        if (preview.canAdd) mutableState.value = preview.copy(trustExtensions = enabled)
    }

    fun selectCatalogue(catalogue: NativeCatalogue) {
        val preview = state.value as? State.NativePreview ?: return
        if (!preview.processing && catalogue in preview.options) {
            mutableState.value = preview.copy(selected = catalogue, failure = null)
        }
    }

    fun add() {
        val preview = state.value as? State.Confirm ?: return
        if (!preview.canAdd) return
        mutableState.value = preview.withProgress(processing = true)
        screenModelScope.launchIO {
            try {
                val importer = ImportExtensionCatalogue(anime, manga, ExtensionCatalogueTrust(Injekt.get()))
                val result = when (preview) {
                    is State.Preview -> {
                        val links = preview.linkedCatalogues.filterIsInstance<LinkedCataloguePreview.Verified>()
                            .map { it.catalogue }
                        importer.await(preview.indexUrl, preview.catalogue, preview.trustExtensions, linkedCatalogues = links)
                        State.Done(preview.catalogue.name, links.isNotEmpty())
                    }
                    is State.NativePreview -> {
                        val selected = requireNotNull(preview.selected)
                        when (selected) {
                            is NativeCatalogue.Anime -> importer.await(selected.store)
                            is NativeCatalogue.Manga -> importer.await(selected.repo)
                        }
                        State.Done(selected.name, false)
                    }
                }
                ExtensionStoreRepository.get(Injekt.get<Application>()).onCataloguesChanged()
                mutableState.value = result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val failure = if (e is ImportExtensionCatalogue.PublisherConflict) Failure.PUBLISHER else Failure.ADD
                mutableState.value = preview.withProgress(processing = false, failure = failure)
            }
        }
    }

    sealed interface NativeCatalogue {
        val name: String
        val address: String
        val signer: String

        data class Anime(val store: AnimeExtensionStore) : NativeCatalogue {
            override val name get() = store.name
            override val address get() = store.indexUrl
            override val signer get() = store.signingKey
        }

        data class Manga(val repo: ExtensionRepo) : NativeCatalogue {
            override val name get() = repo.name
            override val address get() = repo.baseUrl
            override val signer get() = repo.signingKeyFingerprint
        }
    }

    enum class Failure { ADD, PUBLISHER }

    sealed interface LinkedCataloguePreview {
        val reference: LinkedCatalogue
        val name: String? get() = null

        data class Verified(val catalogue: VerifiedLinkedCatalogue) : LinkedCataloguePreview {
            override val reference get() = catalogue.reference
            override val name get() = catalogue.name
        }

        data class Mismatch(
            override val reference: LinkedCatalogue,
            override val name: String? = null,
        ) : LinkedCataloguePreview

        data class Unavailable(override val reference: LinkedCatalogue) : LinkedCataloguePreview
    }

    sealed interface State {
        data object Edit : State
        data object Loading : State
        data class Failed(val driveFolder: Boolean, val driveFile: Boolean) : State
        sealed interface Confirm : State {
            val processing: Boolean
            val canAdd: Boolean
            val failure: Failure?
            fun withProgress(processing: Boolean, failure: Failure? = null): Confirm
        }
        data class Preview(
            val catalogue: UnifiedExtensionCatalogue,
            val indexUrl: String,
            val linkedCatalogues: List<LinkedCataloguePreview>,
            override val processing: Boolean = false,
            override val failure: Failure? = null,
            val trustExtensions: Boolean = false,
        ) : Confirm {
            val linksVerified get() = linkedCatalogues.all { it is LinkedCataloguePreview.Verified }
            override val canAdd get() = !processing && linksVerified && failure != Failure.PUBLISHER
            override fun withProgress(processing: Boolean, failure: Failure?) = copy(processing = processing, failure = failure)
        }
        data class NativePreview(
            val options: List<NativeCatalogue>,
            val selected: NativeCatalogue?,
            override val processing: Boolean = false,
            override val failure: Failure? = null,
        ) : Confirm {
            override val canAdd get() = !processing && selected != null && failure != Failure.PUBLISHER
            override fun withProgress(processing: Boolean, failure: Failure?) = copy(processing = processing, failure = failure)
        }
        data class Done(val name: String, val includesLinks: Boolean) : State
    }

    private companion object {
        val UNIFIED_FIELDS = setOf("media", "catalogues", "replaces", "packageList")
    }
}
