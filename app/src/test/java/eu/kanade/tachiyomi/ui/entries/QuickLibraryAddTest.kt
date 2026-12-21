package eu.kanade.tachiyomi.ui.entries

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga

class QuickLibraryAddTest {
    private val category = Category(8, "List", 1, 0, false)
    private var present = false
    private var duplicate = false
    private var tracker = false
    private var defaultId = 0L
    private var saved = 0
    private var selected: List<Long>? = null
    private var bound = 0
    private var result = true

    private fun <T> action(entry: T) = LibraryAdd(
        load = { entry },
        favorite = { present },
        duplicate = { entry.takeIf { duplicate } },
        categories = { listOf(category.copy(id = 0), category) },
        defaultId = { defaultId },
        openTracker = { tracker },
        save = {
            yield()
            saved++
            present = result
            result
        },
        categorize = { _, ids -> selected = ids },
        bind = { bound++ },
    )

    private val video = action(Anime.create())
    private val comics = action(Manga.create())
    private val quick = QuickLibraryAdd({ video }, { comics })

    @Test
    fun `a saved favorite never mutates even if a duplicate and tracker would normally prompt`() = runBlocking {
        present = true
        tracker = true
        duplicate = true
        assertTrue(quick.anime(10))
        assertTrue(quick.manga(20))
        assertEquals(0, saved)
    }

    @Test
    fun `Home defers every dialog before writing an entry`() = runBlocking {
        duplicate = true
        assertFalse(quick.anime(1))
        duplicate = false
        tracker = true
        assertFalse(quick.manga(1))
        tracker = false
        defaultId = -1
        assertFalse(quick.anime(1))
        assertFalse(quick.manga(1))
        assertEquals(0, saved)
        assertEquals(0, bound)
    }

    @Test
    fun `confirming duplicate, category and tracker adds the entry only once`() = runBlocking {
        duplicate = true
        defaultId = -1
        tracker = true
        assertTrue(video.add(10, interactive = true) is LibraryAddResult.Duplicate)
        val choices = video.add(10, interactive = true, checkDuplicate = false)
        assertEquals(LibraryAddResult.ChooseCategories(listOf(category)), choices)
        assertEquals(0, saved)
        val done = video.add(10, interactive = true, checkDuplicate = false, selectedCategories = listOf(8))
        assertEquals(LibraryAddResult.Saved(openTracker = true), done)
        assertEquals(listOf(8L), selected)
        assertTrue(quick.anime(10))
        assertEquals(1, saved)
        assertEquals(1, bound)
    }

    @Test
    fun `a default category and two overlapping taps write just once`() = runBlocking {
        defaultId = 8
        val results = listOf(async { quick.manga(9) }, async { quick.manga(9) }).awaitAll()
        assertTrue(results.all { it })
        assertEquals(listOf(8L), selected)
        assertEquals(1, saved)
        assertEquals(1, bound)
    }

    @Test
    fun `failed writes avoid category and tracker effects and a retry can succeed`() = runBlocking {
        result = false
        assertFalse(quick.manga(20))
        assertEquals(null, selected)
        assertEquals(0, bound)
        result = true
        assertTrue(quick.manga(20))
        assertEquals(emptyList<Long>(), selected)
        assertEquals(1, bound)
    }

    @Test
    fun `errors return to the entry but cancellation keeps propagating`() {
        val broken = QuickLibraryAdd({ error("Unavailable") }, { throw CancellationException() })
        assertFalse(runBlocking { broken.anime(10) })
        assertThrows(CancellationException::class.java) { runBlocking { broken.manga(10) } }
    }
}
