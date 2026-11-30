// Modified for Nyanime.
package eu.kanade.tachiyomi.ui.deeplink.anime

import androidx.compose.runtime.Immutable
import eu.kanade.presentation.navigation.StateScreenModel
import eu.kanade.presentation.navigation.screenModelScope
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.animesource.online.ResolvableAnimeSource
import eu.kanade.tachiyomi.animesource.online.UriType
import kotlinx.coroutines.flow.update
import mihon.domain.source.interactor.UpdateAnimeFromRemote
import nyanime.extension.internal.layerByUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.entries.anime.interactor.GetAnimeByUrlAndSourceId
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.interactor.GetEpisodeByUrlAndAnimeId
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class DeepLinkAnimeScreenModel(
    query: String = "",
    private val sourceManager: AnimeSourceManager = Injekt.get(),
    private val networkToLocalAnime: NetworkToLocalAnime = Injekt.get(),
    private val getEpisodeByUrlAndAnimeId: GetEpisodeByUrlAndAnimeId = Injekt.get(),
    private val getAnimeByUrlAndSourceId: GetAnimeByUrlAndSourceId = Injekt.get(),
    private val updateAnimeFromRemote: UpdateAnimeFromRemote = Injekt.get(),
) : StateScreenModel<DeepLinkAnimeScreenModel.State>(State.Loading) {

    init {
        screenModelScope.launchIO {
            val sources = sourceManager.getAll()
            val source = sources
                .filterIsInstance<ResolvableAnimeSource>()
                .firstOrNull { it.getUriType(query) != UriType.Unknown }

            val layered = query.toHttpUrlOrNull()?.let { url ->
                if (source != null) {
                    source.layerByUrl(url)?.let { source.id to it }
                } else {
                    sources.filterIsInstance<AnimeHttpSource>()
                        .filter { it.baseUrl.toHttpUrlOrNull()?.host == url.host }
                        .firstNotNullOfOrNull { candidate ->
                            candidate.layerByUrl(url)?.let { candidate.id to it }
                        }
                }
            }
            val anime = layered?.let { (id, link) -> getAnimeFromSAnime(link.anime, id) }
                ?: source?.getAnime(query)?.let { getAnimeFromSAnime(it, source.id) }
            val remoteEpisode = if (layered != null) {
                layered.second.episode
            } else if (source?.getUriType(query) == UriType.Episode) {
                source.getEpisode(query)
            } else {
                null
            }
            val episode = if (anime != null && remoteEpisode != null) getEpisodeFromSEpisode(remoteEpisode, anime) else null

            mutableState.update {
                if (anime == null) {
                    State.NoResults
                } else {
                    if (episode == null) {
                        State.Result(anime)
                    } else {
                        State.Result(anime, episode.id)
                    }
                }
            }
        }
    }

    private suspend fun getEpisodeFromSEpisode(sEpisode: SEpisode, anime: Anime): Episode? {
        val localEpisode = getEpisodeByUrlAndAnimeId.await(sEpisode.url, anime.id)

        return localEpisode
            ?: updateAnimeFromRemote.awaitEpisodesUpdate(anime, fetchEpisodes = true)
                .getOrElse { return null }
                .newEpisodes
                .find { it.url == sEpisode.url }
    }

    private suspend fun getAnimeFromSAnime(sAnime: SAnime, sourceId: Long): Anime {
        return getAnimeByUrlAndSourceId.await(sAnime.url, sourceId)
            ?: networkToLocalAnime.await(sAnime.toDomainAnime(sourceId))
    }

    sealed interface State {
        @Immutable
        data object Loading : State

        @Immutable
        data object NoResults : State

        @Immutable
        data class Result(val anime: Anime, val episodeId: Long? = null) : State
    }
}
