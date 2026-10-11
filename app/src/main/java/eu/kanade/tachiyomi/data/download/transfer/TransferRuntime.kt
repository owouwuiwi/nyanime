package eu.kanade.tachiyomi.data.download.transfer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TransferPhase { QUEUED, PREPARING, TRANSFERRING, PROCESSING, SAVING, COMPLETE, WAITING, FAILED }
enum class TransferWait { MANUAL, PLAYBACK, NETWORK, WIFI, SYSTEM }

data class TransferSnapshot(
    val phase: TransferPhase = TransferPhase.QUEUED,
    val bytes: Long = 0,
    val total: Long = -1,
    val bytesPerSecond: Long = 0,
    val secondsRemaining: Long? = null,
    val wait: TransferWait? = null,
)

/** Fetch's recent-value weighting, with a fixed-size ring instead of a growing backing array.
 * Apache-2.0; upstream revision and attribution in docs/download-components.md.
 */
internal class RecentAverage(private val capacity: Int = 8) {
    private val values = DoubleArray(capacity.also { require(it > 0) })
    private var next = 0
    private var count = 0
    fun add(value: Double) {
        values[next] = value
        next = (next + 1) % capacity
        count = minOf(count + 1, capacity)
    }
    fun clear() {
        next = 0
        count = 0
    }
    fun average(): Double {
        var result = 0.0
        for (i in 0 until count) result += values[(next - 1 - i + capacity) % capacity] * (count - i)
        return if (count == 0) 0.0 else result / (count * (count + 1) / 2.0)
    }
}

class TransferRuntime(private val clock: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private val mutable = MutableStateFlow(TransferSnapshot())
    val state = mutable.asStateFlow()
    private val average = RecentAverage()
    private var received = 0L
    private var expectedTotal = -1L
    private var previousBytes = 0L
    private var previousTime = clock()

    @Synchronized
    fun phase(phase: TransferPhase, wait: TransferWait? = null) {
        average.clear()
        mutable.value = mutable.value.copy(
            phase = phase,
            bytes = received,
            total = expectedTotal,
            wait = wait,
            bytesPerSecond = 0,
            secondsRemaining = null,
        )
        previousTime = clock()
        previousBytes = received
    }

    @Synchronized
    fun addBytes(count: Long) {
        progress(received + count, -1)
    }

    @Synchronized
    fun progress(bytes: Long, total: Long): Boolean {
        val phase = mutable.value.phase
        when (phase) {
            TransferPhase.WAITING, TransferPhase.FAILED, TransferPhase.COMPLETE -> return false
            else -> Unit
        }
        received = bytes
        expectedTotal = total
        val now = clock()
        val elapsed = now - previousTime
        if (elapsed < 250 && bytes != total) return true
        if (elapsed > 0 && bytes >= previousBytes) average.add((bytes - previousBytes) * 1000.0 / elapsed)
        val speed = average.average().toLong().coerceAtLeast(0)
        mutable.value = TransferSnapshot(
            when (phase) {
                TransferPhase.PROCESSING, TransferPhase.SAVING -> phase
                else -> TransferPhase.TRANSFERRING
            },
            bytes,
            total,
            speed,
            if (total > bytes && speed > 0) (total - bytes + speed - 1) / speed else null,
        )
        previousBytes = bytes
        previousTime = now
        return true
    }
}
