package eu.kanade.presentation.entries.details

import aniyomi.domain.anime.SeasonAnime
import tachiyomi.domain.history.manga.model.MangaHistory
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.episode.model.Episode

/**
 * Everything here is already filtered and sorted by the entry. Reverse a descending display for
 * playback, but never infer identity or ordering from a title, a rounded number or an extension.
 */
internal object DetailResume {
    fun season(seasons: List<SeasonAnime>, descending: Boolean): SeasonAnime? {
        val ordered = seasons.inPlaybackOrder(descending)
        // A season without a local catalogue can be the next one. Don't skip it as "completed".
        return ordered.asSequence()
            .filter { it.totalCount <= 0 || it.unseenCount > 0 }
            .maxByOrNull { it.lastSeen }
            ?: ordered.firstOrNull()
    }

    /** Respect the shared selector first, including its decision to move past ending credits. */
    fun episode(episodes: List<Episode>, descending: Boolean, selectedId: Long?): Episode? {
        val ordered = episodes.inPlaybackOrder(descending)
        return ordered.firstOrNull { it.id == selectedId && !it.seen }
            ?: ordered.asSequence().filter { !it.seen && it.lastSecondSeen > 0 }.maxByOrNull { it.lastModifiedAt }
            ?: ordered.firstOrNull { !it.seen }
            ?: ordered.firstOrNull()
    }

    fun latestVisibleChapter(history: List<MangaHistory>, visibleIds: Set<Long>): Long? = history.asSequence()
        .filter { it.readAt != null && it.chapterId in visibleIds }
        .maxByOrNull { checkNotNull(it.readAt) }
        ?.chapterId

    fun chapter(chapters: List<Chapter>, descending: Boolean, lastReadId: Long?): Chapter? {
        val ordered = chapters.inPlaybackOrder(descending)
        val index = ordered.indexOfFirst { it.id == lastReadId }
        if (index >= 0) {
            ordered.asSequence().drop(index).firstOrNull { !it.read }?.let { return it }
        }
        // With history disabled, a saved page is a better signal than an untouched earlier gap.
        return ordered.asSequence().filter { !it.read && it.lastPageRead > 0 }.maxByOrNull { it.lastModifiedAt }
            ?: ordered.firstOrNull { !it.read }
            ?: ordered.firstOrNull()
    }

    private fun <T> List<T>.inPlaybackOrder(descending: Boolean): List<T> = if (descending) asReversed() else this
}
