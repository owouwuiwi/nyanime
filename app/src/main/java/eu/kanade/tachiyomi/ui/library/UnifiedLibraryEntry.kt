package eu.kanade.tachiyomi.ui.library

import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryItem
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryMap
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryItem
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryMap
import it.lorelore.nyanime.novel.NovelFormat
import it.lorelore.nyanime.novel.ui.NovelShelfEntry
import it.lorelore.nyanime.presentation.library.LibraryQuickFilter
import it.lorelore.nyanime.presentation.library.UnifiedLibraryOrder
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import tachiyomi.domain.entries.anime.model.AnimeCover
import tachiyomi.domain.entries.manga.model.MangaCover
import tachiyomi.domain.entries.merge.model.EntryMerge
import tachiyomi.source.local.entries.anime.isLocal
import tachiyomi.source.local.entries.manga.isLocal

internal suspend fun prepareAllLibraryCatalogue(
    animeLibrary: AnimeLibraryMap,
    mangaLibrary: MangaLibraryMap,
    selectedCollection: String?,
): List<Pair<String, UnifiedLibraryEntry>> {
    val context = currentCoroutineContext()
    val anime = animeLibrary.asSequence()
        .filter { (category, _) ->
            selectedCollection == null ||
                selectedCollection == "anime:${category.id}"
        }
        .flatMap { (_, items) -> items }
        .distinctBy { it.libraryAnime.id }
        .map(UnifiedLibraryEntry::Anime)
    val manga = mangaLibrary.asSequence()
        .filter { (category, _) ->
            selectedCollection == null ||
                selectedCollection == "manga:${category.id}"
        }
        .flatMap { (_, items) -> items }
        .distinctBy { it.libraryManga.id }
        .map(UnifiedLibraryEntry::Manga)
    return (anime + manga).map { entry ->
        context.ensureActive()
        entry.title.lowercase() to entry
    }.sortedBy { it.first }.toList()
}

internal suspend fun prepareAllLibraryEntries(
    catalogue: List<Pair<String, UnifiedLibraryEntry>>,
    novels: List<NovelShelfEntry>,
    searchQuery: String,
    quickFilter: LibraryQuickFilter,
    order: UnifiedLibraryOrder = UnifiedLibraryOrder.AUTOMATIC,
): List<UnifiedLibraryEntry> {
    val context = currentCoroutineContext()
    val novelEntries = novels.map {
        val entry = UnifiedLibraryEntry.Novel(it)
        entry.title.lowercase() to entry
    }
    val entries = mergeLibraryTitles(catalogue, novelEntries) { entry ->
        context.ensureActive()
        searchQuery.isBlank() ||
            when (entry) {
                is UnifiedLibraryEntry.Anime -> entry.item.matches(searchQuery)
                is UnifiedLibraryEntry.Manga -> entry.item.matches(searchQuery)
                is UnifiedLibraryEntry.Novel -> true
            }
    }
    val filtered = if (quickFilter == LibraryQuickFilter.ALL) {
        entries
    } else {
        entries.filter {
            context.ensureActive()
            if (it is UnifiedLibraryEntry.Novel) {
                when (quickFilter) {
                    LibraryQuickFilter.ALL -> true
                    LibraryQuickFilter.CONTINUE -> it.shelf.inProgress
                    LibraryQuickFilter.NEWS -> false
                }
            } else {
                quickFilter.includes(
                    it.unviewedCount,
                    it.completedCount,
                    it.lastAccess,
                    it.status.newReleaseCount,
                )
            }
        }
    }
    // Stable sorting keeps the existing title order when values tie.
    return when (order) {
        UnifiedLibraryOrder.AUTOMATIC -> if (quickFilter == LibraryQuickFilter.CONTINUE) {
            filtered.sortedByDescending(UnifiedLibraryEntry::lastAccess)
        } else {
            filtered
        }
        UnifiedLibraryOrder.TITLE -> filtered
        UnifiedLibraryOrder.MOST_UNVIEWED -> filtered.sortedByDescending(UnifiedLibraryEntry::unviewedCount)
    }
}

internal sealed interface UnifiedLibraryEntry {
    val linkedGroup: EntryMerge? get() = when (this) {
        is Anime -> item.linkedGroup
        is Manga -> item.linkedGroup
        is Novel -> null
    }

    val key: String
    val title: String
    val status: LibraryShelfStatus
    val totalCount: Long
    val completedCount: Long
    val lastAccess: Long
    val unviewedCount: Long
    val downloadCount: Long
    val isLocal: Boolean
    val contentLabels: List<String>?
    val cover: tachiyomi.domain.entries.EntryCover
    val canContinue: Boolean
        get() = unviewedCount > 0 && linkedGroup == null

    val progressFraction: Float?
        get() = totalCount.takeIf { it > 0 }?.let { completedCount.toFloat() / it }

    data class Novel(val shelf: NovelShelfEntry) : UnifiedLibraryEntry {
        override val key = "novel_${shelf.id}"
        override val title = shelf.item.book.title
        override val status = LibraryShelfStatus()

        // These fields are used by anime/manga badges only. Novels expose a structural point and
        // fraction.
        override val totalCount = 0L
        override val completedCount = 0L
        override val lastAccess = shelf.item.position?.updatedAt ?: 0L
        override val unviewedCount = 0L
        override val downloadCount = 0L
        override val isLocal = shelf.item.book.format != NovelFormat.ONLINE
        override val contentLabels: List<String>? = null
        override val cover = shelf.cover
        override val canContinue = true
        override val progressFraction = shelf.fraction?.toFloat()
    }

    data class Anime(val item: AnimeLibraryItem) : UnifiedLibraryEntry {
        override val key = "anime_${item.libraryAnime.id}"
        override val title = item.libraryAnime.anime.title
        override val status = item.shelfStatus
        override val totalCount = item.libraryAnime.totalCount
        override val completedCount = item.libraryAnime.seenCount
        override val lastAccess = item.libraryAnime.lastSeen
        override val unviewedCount = item.libraryAnime.unseenCount
        override val downloadCount = item.downloadCount
        override val isLocal = item.libraryAnime.anime.isLocal()
        override val contentLabels = item.libraryAnime.anime.genre
        override val cover =
            AnimeCover(
                animeId = item.libraryAnime.id,
                sourceId = item.libraryAnime.anime.source,
                isAnimeFavorite = item.libraryAnime.anime.favorite,
                url = item.libraryAnime.anime.thumbnailUrl,
                lastModified = item.libraryAnime.anime.coverLastModified,
            )
    }

    data class Manga(val item: MangaLibraryItem) : UnifiedLibraryEntry {
        override val key = "manga_${item.libraryManga.id}"
        override val title = item.libraryManga.manga.title
        override val status = item.shelfStatus
        override val totalCount = item.libraryManga.totalChapters
        override val completedCount = item.libraryManga.readCount
        override val lastAccess = item.libraryManga.lastRead
        override val unviewedCount = item.libraryManga.unreadCount
        override val downloadCount = item.downloadCount
        override val isLocal = item.libraryManga.manga.isLocal()
        override val contentLabels = item.libraryManga.manga.genre
        override val cover =
            MangaCover(
                mangaId = item.libraryManga.id,
                sourceId = item.libraryManga.manga.source,
                isMangaFavorite = item.libraryManga.manga.favorite,
                url = item.libraryManga.manga.thumbnailUrl,
                lastModified = item.libraryManga.manga.coverLastModified,
            )
    }
}
