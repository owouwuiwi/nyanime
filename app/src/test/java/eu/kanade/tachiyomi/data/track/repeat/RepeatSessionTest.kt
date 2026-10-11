package eu.kanade.tachiyomi.data.track.repeat

import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RepeatSessionTest {
    private val title = RepeatEntry(RepeatKind.Anime, 42, "/season")
    private val session = RepeatSnapshot(title, listOf("/group-a/p1", "/group-a/p2"))

    @Test
    fun `a repeat resumes the first unfinished item of the selected group`() {
        val progressed = session.record("/group-a/p1", 36_000, complete = false)
        assertEquals("/group-a/p1", progressed.nextPart())
        assertEquals(36_000L, progressed.position("/group-a/p1"))
        assertEquals(progressed, progressed.record("/group-b/p1", 60_000, complete = true))

        val seenFirst = progressed.record("/group-a/p1", 60_000, complete = true)
        assertNull(seenFirst.position("/group-a/p1"))
        assertEquals("/group-a/p2", seenFirst.nextPart())
        assertEquals(seenFirst, seenFirst.record("/group-a/p1", 0, complete = false))
        assertNull(seenFirst.record("/group-a/p2", 60_000, complete = true).nextPart())
    }

    @Test
    fun `backups carry portable media identities without local session identifiers`() {
        val snapshot = session.record("/group-a/p1", 32_000, complete = false)
        val encoded = ProtoBuf.encodeToByteArray(RepeatSnapshot.serializer(), snapshot)
        val restored = ProtoBuf.decodeFromByteArray(RepeatSnapshot.serializer(), encoded)
        assertEquals(snapshot, restored)
        assertTrue(restored.valid())
    }

    @Test
    fun `invalid backups cannot introduce duplicate or unrelated parts`() {
        assertFalse(session.copy(orderedParts = listOf("/group-a/p1", "/group-a/p1")).valid())
        assertFalse(session.copy(progress = listOf(RepeatPartProgress("/group-b/p1"))).valid())
        assertFalse(session.copy(progress = listOf(RepeatPartProgress("/group-a/p1", -1))).valid())
    }
}
