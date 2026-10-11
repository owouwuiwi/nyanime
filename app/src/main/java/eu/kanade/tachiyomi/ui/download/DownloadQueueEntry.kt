package eu.kanade.tachiyomi.ui.download

import eu.kanade.presentation.navigation.Screen
import eu.kanade.tachiyomi.data.download.anime.model.AnimeDownload
import eu.kanade.tachiyomi.data.download.manga.model.MangaDownload
import eu.kanade.tachiyomi.data.download.transfer.TransferRuntime
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen

internal sealed interface DownloadQueueEntry {
    val id: Long
    val titleId: Long
    val title: String
    val part: String
    val source: String
    val cover: Any
    val contentLabels: List<String>?
    val date: Long
    val number: Double
    val runtime: TransferRuntime
    fun details(): Screen

    data class Video(val download: AnimeDownload) : DownloadQueueEntry {
        override val id get() = download.episode.id
        override val titleId get() = download.anime.id
        override val title get() = download.anime.title
        override val part get() = download.episode.name
        override val source get() = download.source.name
        override val cover get() = download.anime
        override val contentLabels get() = download.anime.genre
        override val date get() = download.episode.dateUpload
        override val number get() = download.episode.episodeNumber
        override val runtime get() = download.transfer
        override fun details() = AnimeScreen(titleId)
    }

    data class Chapter(val download: MangaDownload) : DownloadQueueEntry {
        override val id get() = download.chapter.id
        override val titleId get() = download.manga.id
        override val title get() = download.manga.title
        override val part get() = download.chapter.name
        override val source get() = download.source.name
        override val cover get() = download.manga
        override val contentLabels get() = download.manga.genre
        override val date get() = download.chapter.dateUpload
        override val number get() = download.chapter.chapterNumber
        override val runtime get() = download.transfer
        override fun details() = MangaScreen(titleId)
    }
}
