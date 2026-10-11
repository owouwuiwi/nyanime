package eu.kanade.tachiyomi.data.download.manga

import android.content.Context
import android.content.SharedPreferences
import eu.kanade.tachiyomi.data.download.manga.model.MangaDownload
import eu.kanade.tachiyomi.source.online.HttpSource
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.interactor.GetChapter
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.source.manga.service.MangaSourceManager

class MangaDownloadStoreTest {
    @Test
    fun `reordering retains unavailable sources and uses one preference edit`() = runTest {
        val saved = mutableMapOf(
            "manga:3" to """{"mangaId":3,"chapterId":3,"order":2}""",
            "anime:1" to "separate queue",
        )
        val pending = mutableMapOf<String, String>()
        val editor = mockk<SharedPreferences.Editor>()
        every { editor.putString(any(), any()) } answers {
            pending[firstArg()] = secondArg()
            editor
        }
        every { editor.apply() } answers {
            saved.putAll(pending)
            pending.clear()
        }
        val preferences = mockk<SharedPreferences> {
            every { all } answers { saved.toMap() }
            every { edit() } returns editor
        }
        val context = mockk<Context> {
            every { getSharedPreferences("active_downloads", Context.MODE_PRIVATE) } returns preferences
        }
        val source = mockk<HttpSource>()
        val sources = mockk<MangaSourceManager> {
            every { get(1) } returns source
            every { get(2) } returns null
        }
        val available = Manga.create().copy(id = 1, source = 1)
        val unavailable = Manga.create().copy(id = 3, source = 2)
        val getManga = mockk<GetManga> {
            coEvery { await(1) } returns available
            coEvery { await(3) } returns unavailable
        }
        val getChapter = mockk<GetChapter> {
            coEvery { await(any<Long>()) } answers { Chapter.create().copy(id = firstArg()) }
        }
        val store = MangaDownloadStore(context, sources, Json, getManga, getChapter)
        val first = MangaDownload(source, available, Chapter.create().copy(id = 1))
        val second = MangaDownload(source, available, Chapter.create().copy(id = 2))
        store.addAll(listOf(first, second))

        store.reorder(listOf(second, first))

        verify(exactly = 2) { editor.apply() }
        assertEquals(listOf(2L, 1L), store.restore().map { it.chapter.id })
        assertEquals("separate queue", saved["anime:1"])
        every { sources.get(2) } returns source
        assertEquals(listOf(2L, 1L, 3L), store.restore().map { it.chapter.id })
    }
}
