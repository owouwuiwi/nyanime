package eu.kanade.tachiyomi.data.track.repeat

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import tachiyomi.core.common.util.lang.withIOContext
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID

internal class RepeatSessions(context: Context, private val json: Json) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "repeat-sessions-v1.json"))
    private val lock = Mutex()
    private var cache: Map<RepeatEntry, RepeatSession>? = null
    private val revision = MutableStateFlow(0L)
    val revisions = revision.asStateFlow()

    suspend fun active(entry: RepeatEntry): RepeatSession? = withIOContext {
        lock.withLock { load()[entry]?.takeIf { it.snapshot.nextPart() != null } }
    }

    suspend fun find(entry: RepeatEntry, sessionId: String): RepeatSession? = withIOContext {
        lock.withLock { load()[entry]?.takeIf { it.id == sessionId } }
    }

    suspend fun startOrResume(entry: RepeatEntry, orderedPartUrls: List<String>): String? = withIOContext {
        lock.withLock {
            val current = load()
            val active = current[entry]?.snapshot?.nextPart()
            if (active != null) return@withLock active.takeIf(orderedPartUrls::contains)
            val parts = orderedPartUrls.filter(String::isNotBlank).distinct()
            if (parts.isEmpty() || entry.url.isBlank()) return@withLock null
            val session = RepeatSession(UUID.randomUUID().toString(), RepeatSnapshot(entry, parts))
            save(current + (entry to session))
            parts.first()
        }
    }

    suspend fun record(session: RepeatSession, part: String, position: Long, completed: Boolean): RepeatSession? =
        record(session.snapshot.entry, session.id, part, position, completed)

    suspend fun record(
        entry: RepeatEntry,
        sessionId: String,
        part: String,
        position: Long,
        completed: Boolean,
    ): RepeatSession? = withIOContext {
        lock.withLock {
            val current = load()
            val stored = current[entry]?.takeIf { it.id == sessionId } ?: return@withLock null
            val updated = stored.snapshot.record(part, position, completed)
            if (updated == stored.snapshot) return@withLock stored
            val next = stored.copy(snapshot = updated)
            save(current + (entry to next))
            next
        }
    }

    suspend fun snapshot(entries: Set<RepeatEntry>): List<RepeatSnapshot> = withIOContext {
        lock.withLock { load().filterKeys(entries::contains).values.map(RepeatSession::snapshot) }
    }

    suspend fun restore(snapshots: List<RepeatSnapshot>) = withIOContext {
        lock.withLock {
            val current = load()
            val restored = snapshots.asSequence()
                .filter { it.valid() && it.entry !in current }
                .distinctBy(RepeatSnapshot::entry)
                .associate { it.entry to RepeatSession(UUID.randomUUID().toString(), it) }
            if (restored.isNotEmpty()) save(current + restored)
        }
    }

    private fun load(): Map<RepeatEntry, RepeatSession> {
        cache?.let { return it }
        return try {
            json.decodeFromString<List<RepeatSession>>(file.readFully().decodeToString())
                .associateBy { it.snapshot.entry }
        } catch (_: FileNotFoundException) {
            emptyMap()
        }.also { cache = it }
    }

    private fun save(sessions: Map<RepeatEntry, RepeatSession>) {
        val encoded = json.encodeToString(sessions.values.toList()).encodeToByteArray()
        val stream = file.startWrite()
        try {
            stream.write(encoded)
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
        cache = sessions
        revision.value++
    }
}
