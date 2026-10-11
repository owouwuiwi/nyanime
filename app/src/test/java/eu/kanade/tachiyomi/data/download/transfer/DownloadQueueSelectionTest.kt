package eu.kanade.tachiyomi.data.download.transfer

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DownloadQueueSelectionTest {
    private data class Task(val id: Int, val source: Long, val active: Boolean = false)

    private fun select(queue: List<Task>, slots: Int) = selectDownloads(queue, slots, Task::source, Task::active)

    @Test
    fun activeTransfersKeepTheirSlotsButOtherSourcesGetTheNextTurn() {
        val active = Task(1, 1, active = true)
        val next = Task(2, 1)
        val other = Task(3, 2)
        val third = Task(4, 3)
        val queue = listOf(next, other, active, third)
        assertEquals(listOf(active), select(queue, 1))
        assertEquals(listOf(active, other), select(queue, 2))
        assertEquals(listOf(active, other, third), select(queue, 0))
        assertEquals(listOf(active, other, third, next), select(queue, 4))
    }

    @Test
    fun manualSlotLimitsAndFifoTiesAreRespected() {
        val queue = List(8) { Task(it, 1) }
        for (slots in 1..5) assertEquals(queue.take(slots), select(queue, slots))
        assertEquals(queue.take(3), select(queue, 0))
        assertEquals(queue.take(1), select(queue, -3))
        assertEquals(queue.take(5), select(queue, 99))
        assertTrue(select(emptyList(), 5).isEmpty())
    }

    @Test
    fun queuedTasksAreBalancedAgainstMultipleActiveTransfersFromOneSource() {
        val first = Task(1, 1, active = true)
        val second = Task(2, 1, active = true)
        val queued = Task(3, 1)
        val other = Task(4, 2)
        val last = Task(5, 2)
        val calls = mutableListOf<Int>()
        val selected = selectDownloads(listOf(queued, first, second, other, last), 4, Task::source) {
            calls += it.id
            it.active
        }
        assertEquals(listOf(first, second, other, last), selected)
        assertEquals(listOf(3, 1, 2, 4, 5), calls)
    }
}
