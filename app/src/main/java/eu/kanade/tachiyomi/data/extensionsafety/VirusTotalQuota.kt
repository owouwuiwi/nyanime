package eu.kanade.tachiyomi.data.extensionsafety

import java.nio.ByteBuffer

/** The local cap covers all three actions and survives process restarts and credential changes. */
internal class VirusTotalQuota(
    private val file: VirusTotalStorage,
    private val now: () -> Long = System::currentTimeMillis,
) {
    // Persist only UTC day, daily count, server cooldown and the last four request times.
    // No API key, account identifier, file name, digest or analysis ID is needed here.
    @Synchronized
    fun reserve(): VirusTotalResult.Quota? {
        val time = now()
        val state = read()
        require(time > 0)
        val day = time / DAY
        val used = if (state.day == day) state.used else 0
        val recent = state.recent.filter { time - it < MINUTE }
        val allowedAt = maxOf(
            state.retryAt,
            if (state.day > day) state.day * DAY else 0L,
            if (used >= DAILY_LIMIT) (day + 1) * DAY else 0L,
            if (recent.size >= MINUTE_LIMIT) recent.first() + MINUTE else 0L,
            recent.lastOrNull() ?: 0L,
        )
        if (allowedAt > time) return VirusTotalResult.Quota((allowedAt - time + 999L) / 1_000L)
        write(Counters(day, used + 1, 0L, recent + time))
        return null
    }

    @Synchronized
    fun throttle(seconds: Long?) {
        val state = read()
        val until = now() + (seconds ?: 60L).coerceIn(1L, 86_400L) * 1_000L
        write(state.copy(retryAt = maxOf(state.retryAt, until)))
    }

    private fun read(): Counters {
        val bytes = file.read() ?: return Counters(0, 0, 0, emptyList())
        val raw = ByteBuffer.wrap(bytes)
        val day = raw.long
        val used = raw.int
        val retryAt = raw.long
        require(day in 0L..Long.MAX_VALUE / DAY && used in 0..DAILY_LIMIT && retryAt >= 0)
        require(raw.remaining() % Long.SIZE_BYTES == 0)
        val count = raw.remaining() / Long.SIZE_BYTES
        require(count in 0..MINUTE_LIMIT)
        val recent = List(count) { raw.long }
        require(recent.all { it > 0 } && recent == recent.sorted())
        return Counters(day, used, retryAt, recent)
    }

    private fun write(state: Counters) {
        val data = ByteBuffer.allocate((2 + state.recent.size) * Long.SIZE_BYTES + Int.SIZE_BYTES)
        data.putLong(state.day)
        data.putInt(state.used)
        data.putLong(state.retryAt)
        state.recent.forEach { data.putLong(it) }
        file.write(data.array())
    }

    private data class Counters(val day: Long, val used: Int, val retryAt: Long, val recent: List<Long>)

    private companion object {
        const val DAY = 86_400_000L
        const val MINUTE = 60_000L
        const val DAILY_LIMIT = 500
        const val MINUTE_LIMIT = 4
    }
}
