package eu.kanade.tachiyomi.data.download.anime

import android.content.Context
import android.content.SharedPreferences
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.download.anime.model.AnimeDownload
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.source.anime.service.AnimeSourceManager

class AnimeDownloadStoreTest {
    @Test
    fun `reordering uses one snapshot and retains jobs for sources that return later`() = runTest {
        val snapshot = mutableMapOf<String, String?>(
            "anime:3" to """{"animeId":3,"episodeId":3,"order":2}""",
            "manga:1" to "manga download",
        )
        val editor = mockk<SharedPreferences.Editor>()
        val pending = mutableMapOf<String, String?>()
        every { editor.putString(any(), any()) } answers {
            pending[firstArg()] = secondArg()
            editor
        }
        every { editor.remove(any()) } answers {
            pending[firstArg()] = null
            editor
        }
        every { editor.apply() } answers {
            pending.forEach { (key, value) ->
                if (value == null) snapshot.remove(key) else snapshot[key] = value
            }
            pending.clear()
        }
        val preferences = mockk<SharedPreferences> {
            every { all } answers { snapshot.toMap() }
            every { edit() } returns editor
        }
        val context = mockk<Context> {
            every { getSharedPreferences("active_downloads", Context.MODE_PRIVATE) } returns preferences
        }
        val source = mockk<AnimeHttpSource>()
        val manager = mockk<AnimeSourceManager> {
            every { get(1) } returns source
            every { get(2) } returns null
        }
        val available = Anime.create().copy(id = 1, source = 1)
        val dormant = Anime.create().copy(id = 3, source = 2)
        val getAnime = mockk<GetAnime> {
            coEvery { await(1) } returns available
            coEvery { await(3) } returns dormant
        }
        val getEpisode = mockk<GetEpisode> {
            coEvery { await(any<Long>()) } answers { Episode.create().copy(id = firstArg()) }
        }
        val store = AnimeDownloadStore(context, manager, Json, getAnime, getEpisode)
        val first = AnimeDownload(source, available, Episode.create().copy(id = 1))
        val second = AnimeDownload(source, available, Episode.create().copy(id = 2))
        store.addAll(listOf(first, second))

        store.reorder(listOf(first, second), listOf(second, first))

        verify(exactly = 2) { editor.apply() }
        assertEquals(listOf(2L, 1L), store.restore().map { it.episode.id })
        assertEquals("manga download", snapshot["manga:1"])
        every { manager.get(2) } returns source
        assertEquals(listOf(2L, 1L, 3L), store.restore().map { it.episode.id })
    }
}
