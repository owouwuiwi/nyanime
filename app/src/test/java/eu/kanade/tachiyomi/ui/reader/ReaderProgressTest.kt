package eu.kanade.tachiyomi.ui.reader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ReaderProgressTest {
    @Test
    fun `a restored visible page belongs only to its own chapter`() {
        val writes = mutableListOf<Pair<Long, Int>>()
        val state = ReaderPosition(10, 28) { id, page -> writes.add(id to page) }
        assertEquals(28, state.pageFor(10, null, null, 3, 40))
        assertEquals(3, state.pageFor(11, null, null, 3, 40))
        state.select(11, 3)
        state.select(11, 3)
        state.select(11, 4)
        assertEquals(listOf(11L to 3, 11L to 4), writes)
        assertEquals(4, state.pageFor(11, null, null, 3, 40))
        assertEquals(0, state.pageFor(10, null, null, 0, 40))
    }

    @Test
    fun `explicit pages override saved pages while repeat progress cannot leak across chapters`() {
        val state = ReaderPosition(10, 28) { _, _ -> }
        assertEquals(5, state.pageFor(10, 5, 6, 8, 40))
        assertEquals(6, state.pageFor(11, null, 6, 8, 40))
        assertEquals(7, state.pageFor(10, null, null, 0, 7))
        assertEquals(0, state.pageFor(11, null, null, -1, 7))
    }

    @Test
    fun `chapter changes and pauses split elapsed time exactly once`() {
        var clock = 100L
        val timer = ReaderSessionTimer { clock }
        timer.start()
        clock = 125L
        timer.start()
        clock = 130L
        assertEquals(30L, timer.drain(restart = true))
        clock = 150L
        assertEquals(20L, timer.drain(restart = false))
        clock = 290L
        assertNull(timer.drain(restart = true))
        assertNull(timer.drain(restart = false))
        timer.start()
        clock = 305L
        assertEquals(15L, timer.drain(restart = false))
    }
}
