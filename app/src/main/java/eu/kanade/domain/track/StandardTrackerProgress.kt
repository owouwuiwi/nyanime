package eu.kanade.domain.track

import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.chapter.model.ChapterUpdate
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.items.episode.model.group

internal fun validImportedProgress(progress: Double, total: Long = 0): Boolean =
    progress.isFinite() && progress > 0 && (total <= 0 || progress <= total)

internal fun keepFurthestProgress(previous: Double, imported: Double): Double =
    if (previous.isFinite()) maxOf(previous, imported) else imported

internal fun importedChapterUpdates(chapters: List<Chapter>, progress: Double): List<ChapterUpdate> {
    if (!validImportedProgress(progress)) return emptyList()
    return chapters.filter { !it.read && it.chapterNumber > 0 && it.chapterNumber <= progress }
        .map { ChapterUpdate(id = it.id, read = true) }
}

internal fun importedEpisodeUpdates(episodes: List<Episode>, progress: Double): List<EpisodeUpdate> {
    if (!validImportedProgress(progress)) return emptyList()
    val eligible = episodes.filter { it.episodeNumber > 0 && it.episodeNumber <= progress }
    val ambiguous = eligible.groupBy { it.episodeNumber }.values.any { versions ->
        versions.size > 1 && versions.map { it.group?.id }.distinct().size > 1
    }
    if (ambiguous) return emptyList()
    return eligible.filterNot { it.seen }.map { EpisodeUpdate(id = it.id, seen = true) }
}
