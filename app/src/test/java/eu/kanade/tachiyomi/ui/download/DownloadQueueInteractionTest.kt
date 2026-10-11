package eu.kanade.tachiyomi.ui.download

import eu.kanade.tachiyomi.data.download.anime.model.AnimeDownload
import eu.kanade.tachiyomi.data.download.manga.model.MangaDownload
import eu.kanade.tachiyomi.data.download.transfer.TransferPhase
import eu.kanade.tachiyomi.data.download.transfer.TransferWait
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.episode.model.Episode

class DownloadQueueInteractionTest {
    private fun video(id: Long, title: Long = 1L) = DownloadQueueEntry.Video(
        AnimeDownload(mockk(), Anime.create().copy(id = title), Episode.create().copy(id = id)),
    )

    private fun manga(id: Long) = DownloadQueueEntry.Chapter(
        MangaDownload(mockk(), Manga.create().copy(id = 1), Chapter.create().copy(id = id)),
    )

    @Test
    fun cancelTitleDoesNotExpandToNewArrivalsOrAnotherTransferOfTheSameEpisode() {
        val first = video(1)
        val second = video(2)
        val other = video(3, title = 2L)
        val pending = DownloadCancellation.title(listOf(first, second, other), first)
        val refreshed = DownloadQueueEntry.Video(second.download)
        assertEquals(
            listOf(refreshed),
            pending.remaining(listOf(other, refreshed, video(1), video(4))),
        )
        assertTrue(DownloadCancellation.item(first).remaining(listOf(video(1))).isEmpty())
    }

    @Test
    fun queuedChapterKeepsItsProgressAndPauseWhileAConfirmationIsOpen() {
        val first = manga(1)
        val second = manga(2)
        val pending = DownloadCancellation.all(listOf(first, second))
        first.runtime.phase(TransferPhase.TRANSFERRING)
        first.runtime.progress(300L, 900L)
        first.runtime.phase(TransferPhase.WAITING, TransferWait.MANUAL)
        val current = listOf(manga(3), first)
        assertEquals(listOf(first), pending.remaining(current))
        assertEquals(300L, first.runtime.state.value.bytes)
        assertEquals(900L, first.runtime.state.value.total)
        assertEquals(TransferWait.MANUAL, first.runtime.state.value.wait)
        first.runtime.phase(TransferPhase.TRANSFERRING)
        assertSame(first, pending.remaining(current).single())
        assertTrue(pending.remaining(listOf(manga(1), manga(3))).isEmpty())
    }

    @Test
    fun orderReflectsTheLiveQueueAndPreservesConcurrentCompletionsAndArrivals() {
        val first = video(1)
        val removed = video(2)
        val third = video(3)
        val added = video(4)
        val replacement = video(2)
        val live = listOf(first, third, added, replacement)
        val draft = listOf(third.runtime, removed.runtime, first.runtime, first.runtime)
        assertSame(live, downloadOrder(live, null))
        assertEquals(listOf(third, first, added, replacement), downloadOrder(live, draft))
        assertEquals(listOf(added, first), downloadOrder(listOf(added, first), null))
    }
}
