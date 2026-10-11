package eu.kanade.presentation.discovery

import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeCover
import tachiyomi.domain.entries.anime.model.asAnimeCover
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.MangaCover
import tachiyomi.domain.entries.manga.model.asMangaCover

/** Navigation or feed metadata can change without changing the work or its artwork. */
internal fun sourceHomeArtworkIdentity(data: Any): Any = when (data) {
    is Anime -> "anime:${data.source}:${data.url}"
    is Manga -> "manga:${data.source}:${data.url}"
    is AnimeCover -> "anime-cover:${data.sourceId}:${data.animeId}:${anonymousUrl(data.animeId, data.url)}"
    is MangaCover -> "manga-cover:${data.sourceId}:${data.mangaId}:${anonymousUrl(data.mangaId, data.url)}"
    else -> data
}

private fun anonymousUrl(id: Long, url: String?): String = if (id > 0) "" else url.orEmpty()

internal data class AnimeBackgroundRevision(
    val id: Long,
    val source: Long,
    val favorite: Boolean,
    val url: String?,
    val lastModified: Long,
)

internal fun Anime.backgroundArtworkRevision() =
    AnimeBackgroundRevision(id, source, favorite, backgroundUrl, backgroundLastModified)

private data class AnimeArtworkRevision(
    val cover: AnimeCover,
    val background: AnimeBackgroundRevision?,
)

/** A backdrop also tracks its cover because the artwork loader can fall back to it. */
internal fun sourceHomeArtworkRevision(data: Any, background: Boolean): Any = when (data) {
    is Anime -> AnimeArtworkRevision(data.asAnimeCover(), data.backgroundArtworkRevision().takeIf { background })
    is Manga -> data.asMangaCover()
    else -> data
}
