// Modified for Nyanime.
package eu.kanade.domain.entries.manga.interactor

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import tachiyomi.data.handlers.manga.MangaDatabaseHandler

class GetExcludedScanlators(
    private val handler: MangaDatabaseHandler,
) {

    suspend fun await(mangaId: Long): Set<String> {
        return handler.awaitList {
            chaptersQueries.getHiddenChapterGroups(mangaId)
        }
            .toSet()
    }

    fun subscribe(mangaId: Long): Flow<Set<String>> {
        return handler.subscribeToList {
            chaptersQueries.getHiddenChapterGroups(mangaId)
        }
            .map { it.toSet() }
    }

    suspend fun awaitIncluded(mangaId: Long): Set<String> {
        return handler.awaitList { included_scanlatorsQueries.getByMangaId(mangaId) }.toSet()
    }

    fun subscribeIncluded(mangaId: Long): Flow<Set<String>> {
        return handler.subscribeToList { included_scanlatorsQueries.getByMangaId(mangaId) }.map { it.toSet() }
    }
}
