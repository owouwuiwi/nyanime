package eu.kanade.tachiyomi.data.discovery

import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.domain.entries.anime.model.toSAnime
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import nyanime.extension.internal.layerAnimeUrl
import nyanime.extension.internal.layerFilters
import nyanime.extension.internal.layerSearch
import tachiyomi.domain.discovery.SourceHomeAccess
import tachiyomi.domain.discovery.SourceHomeGateway
import tachiyomi.domain.discovery.SourceHomePage
import tachiyomi.domain.discovery.SourceHomePresentation
import tachiyomi.domain.discovery.SourceHomeRequest
import tachiyomi.domain.discovery.homeItemKey
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.search.searchAliases
import tachiyomi.domain.search.withSearchAliases
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import java.io.IOException

class ExtensionHomeGateway(
    private val homeKey: String,
    private val registry: ExtensionHomeRegistry,
    private val manager: AnimeSourceManager,
    private val toLocal: NetworkToLocalAnime,
    private val requests: Semaphore,
) : SourceHomeGateway {
    override fun observeAccess() = registry.observeAccess(homeKey)
    override fun currentAccess() = registry.access(homeKey)

    override fun preparePresentation(page: SourceHomePage): SourceHomePage = page.copy(
        items = page.items.map { card ->
            val source = manager.get(card.source) as? AnimeHttpSource
            val url = runCatching { source?.layerAnimeUrl(card.toSAnime()) }.getOrNull()
            SourceHomeMetadata.withWorkUrl(card, url)
        },
    )

    override suspend fun fetch(access: SourceHomeAccess, request: SourceHomeRequest) = withContext(Dispatchers.IO) {
        requests.withPermit {
            check(!access.offline && access == currentAccess()) { "Fonte non disponibile" }
            val definition = requireNotNull(access.source)
            val source = manager.get(definition.id) ?: error("Fonte non disponibile")
            val section = when (request.sectionId) {
                SourceHomeRequest.SEARCH -> requireNotNull(definition.search) { "Ricerca non supportata" }
                SourceHomeRequest.RANDOM -> requireNotNull(definition.random) { "Titolo casuale non supportato" }
                SourceHomeRequest.RANDOM_EPISODE ->
                    requireNotNull(definition.randomEpisode) { "Episodio casuale non supportato" }
                else -> (definition.sections + definition.categories).firstOrNull { it.id == request.sectionId }
                    ?: error("La sezione non è più supportata: aggiorna la Home")
            }
            val requestedSection = if (request.browse && section.moreSelections != null) {
                section.copy(selections = requireNotNull(section.moreSelections))
            } else {
                section
            }
            val filters = ExtensionHomeFilters.apply(source.layerFilters(), requestedSection, request.date)
            require(request.filters.isEmpty() || request.sectionId == SourceHomeRequest.SEARCH)
            ExtensionHomeFilters.applyBrowse(filters, definition.browseFilters, section.browseValues + request.filters)
            try {
                withTimeout(30_000) {
                    val page = source.layerSearch(request.page, request.query.trim(), filters)
                    check(access == currentAccess()) { "La fonte è stata disabilitata" }
                    // Several episode cards can refer to one work. Resolve the local identity once
                    // per response while keeping each card's independent episode and artwork.
                    val localByWork = mutableMapOf<Pair<String, String>, Anime>()
                    SourceHomePage(
                        page.animes.map { remote ->
                            val incoming = remote.toDomainAnime(source.id)
                            val local = localByWork.getOrPut(incoming.url to incoming.title) {
                                toLocal.await(incoming.copy(memo = SourceHomePresentation.without(incoming.memo)))
                            }
                            // Home artwork is presentation data: never rewrite library flags or progress.
                            local.copy(
                                thumbnailUrl = remote.thumbnail_url?.takeIf(String::isNotBlank) ?: local.thumbnailUrl,
                                backgroundUrl = remote.background_url?.takeIf(
                                    String::isNotBlank,
                                ) ?: local.backgroundUrl,
                                description = remote.description ?: local.description,
                                genre = local.genre?.takeIf { it.isNotEmpty() } ?: incoming.genre ?: local.genre,
                                memo = withSearchAliases(
                                    SourceHomeMetadata.attach(remote, local.memo),
                                    searchAliases(incoming.memo),
                                ),
                            )
                        }.distinctBy { it.homeItemKey },
                        page.hasNextPage,
                        page.animes.mapNotNull { SourceHomePresentation.from(it.memo)?.sectionTitle }
                            .distinct().singleOrNull(),
                    )
                }
            } catch (e: TimeoutCancellationException) {
                throw IOException("La fonte non ha risposto in tempo. Riprova.", e)
            }
        }
    }
}
