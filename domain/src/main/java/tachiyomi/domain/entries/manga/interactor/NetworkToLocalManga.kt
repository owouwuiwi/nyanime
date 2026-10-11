// Modified for Nyanime.
package tachiyomi.domain.entries.manga.interactor

import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.repository.MangaRepository

class NetworkToLocalManga(
    private val mangaRepository: MangaRepository,
) {

    suspend fun await(manga: Manga): Manga {
        val local = mangaRepository.getOrInsertManga(manga)
        // Only a favorite's local title takes precedence over the current source title.
        return if (local.favorite || local.title == manga.title) local else local.copy(title = manga.title)
    }
}
