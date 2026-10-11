// Modified for Nyanime.
package tachiyomi.domain.entries.anime.interactor

import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.source.anime.service.AnimeSourceManager

class NetworkToLocalAnime(
    private val animeRepository: AnimeRepository,
    private val sourceManager: AnimeSourceManager,
) {

    suspend fun await(anime: Anime): Anime {
        val local = animeRepository.getOrInsertAnime(anime)
        // Only a favorite's local title takes precedence over the current source title.
        return if (local.favorite || local.title == anime.title) local else local.copy(title = anime.title)
    }
}
