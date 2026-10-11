// Modified for Nyanime.
package tachiyomi.domain.history.manga.interactor

import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.history.manga.repository.MangaHistoryRepository
import tachiyomi.domain.items.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.chapter.service.getChapterSort

class GetNextChapters(
    private val getChaptersByMangaId: GetChaptersByMangaId,
    private val getManga: GetManga,
    private val historyRepository: MangaHistoryRepository,
) {

    suspend fun await(onlyUnread: Boolean = true): List<Chapter> {
        val history = historyRepository.getLastMangaHistory() ?: return emptyList()
        return await(history.mangaId, history.chapterId, onlyUnread)
    }

    suspend fun await(mangaId: Long, onlyUnread: Boolean = true): List<Chapter> {
        val manga = getManga.await(mangaId) ?: return emptyList()
        val chapters = getChaptersByMangaId.await(mangaId, applyScanlatorFilter = true)
            .sortedWith(getChapterSort(manga, sortDescending = false))

        return if (onlyUnread) {
            chapters.filterNot { it.read }
        } else {
            chapters
        }
    }

    suspend fun await(mangaId: Long, fromChapterId: Long, onlyUnread: Boolean = true): List<Chapter> {
        val chapters = await(mangaId, onlyUnread)
        val fromIndex = chapters.indexOfFirst { it.id == fromChapterId }
        if (onlyUnread) {
            return chapters.drop(fromIndex.coerceAtLeast(0))
        }
        if (chapters.isEmpty()) return chapters

        val resumeIndex = if (fromIndex >= 0) {
            fromIndex
        } else {
            // The chapter from history can belong to a group that is now hidden.
            val visibleIndexes = chapters.withIndex().associate { (index, chapter) -> chapter.id to index }
            val lastVisible = historyRepository.getHistoryByMangaId(mangaId)
                .filter { it.readAt != null && it.chapterId in visibleIndexes }
                .maxByOrNull { checkNotNull(it.readAt) }
                ?: return chapters.dropWhile { it.read }
            visibleIndexes.getValue(lastVisible.chapterId)
        }
        return chapters.drop(if (chapters[resumeIndex].read) resumeIndex + 1 else resumeIndex)
    }
}
