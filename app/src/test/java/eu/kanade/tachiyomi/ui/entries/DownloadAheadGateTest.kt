package eu.kanade.tachiyomi.ui.entries

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DownloadAheadGateTest {
    private var now = 0L
    private val gate = DownloadAheadGate { now }

    @Test
    fun skipsRepeatedChecksDuringAndAfterEnqueue() = runBlocking {
        val request = requireNotNull(gate.begin(41))
        now += 60_000
        assertNull(gate.begin(41))
        request.enqueueIfReady { true }
        now += 60_000
        assertNull(gate.begin(41))
        assertNotNull(gate.begin(42))
    }

    @Test
    fun retriesWhenNextPartMayHaveFinishedDownloading() = runBlocking {
        requireNotNull(gate.begin(41)).enqueueIfReady { false }
        now += 29_999
        assertNull(gate.begin(41))
        now += 1
        assertNotNull(gate.begin(41))
    }

    @Test
    fun oldResultCannotInvalidateAnAlreadyScheduledRequest() = runBlocking {
        val older = requireNotNull(gate.begin(41))
        requireNotNull(gate.begin(42)).enqueueIfReady { true }
        requireNotNull(gate.begin(41)).enqueueIfReady { true }
        older.enqueueIfReady { false }
        now += 60_000
        assertNull(gate.begin(41))
    }
}
