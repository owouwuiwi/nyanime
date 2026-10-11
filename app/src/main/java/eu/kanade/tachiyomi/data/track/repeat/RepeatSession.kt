package eu.kanade.tachiyomi.data.track.repeat

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

@Serializable
enum class RepeatKind { Anime, Manga }

@Serializable
data class RepeatEntry(
    @ProtoNumber(1) val kind: RepeatKind,
    @ProtoNumber(2) val source: Long,
    @ProtoNumber(3) val url: String,
)

@Serializable
data class RepeatPartProgress(
    @ProtoNumber(1) val url: String,
    @ProtoNumber(2) val position: Long = 0,
    @ProtoNumber(3) val completed: Boolean = false,
)

@Serializable
data class RepeatSnapshot(
    @ProtoNumber(1) val entry: RepeatEntry,
    @ProtoNumber(2) val orderedParts: List<String>,
    @ProtoNumber(3) val progress: List<RepeatPartProgress> = emptyList(),
) {
    internal fun valid(): Boolean {
        if (entry.url.isBlank() || orderedParts.isEmpty() || orderedParts.any(String::isBlank)) return false
        val parts = orderedParts.toSet()
        return parts.size == orderedParts.size &&
            progress.all { it.url in parts && it.position >= 0 } &&
            progress.distinctBy { it.url }.size == progress.size
    }

    internal fun nextPart(): String? {
        val completed = progress.asSequence().filter { it.completed }.map { it.url }.toSet()
        return orderedParts.firstOrNull { it !in completed }
    }

    internal fun position(part: String): Long? =
        progress.firstOrNull { it.url == part && !it.completed }?.position

    internal fun record(part: String, position: Long, complete: Boolean): RepeatSnapshot {
        if (part !in orderedParts || position < 0) return this
        val current = progress.firstOrNull { it.url == part }
        if (current?.completed == true) return this
        val updated = RepeatPartProgress(part, position, complete)
        if (current == updated) return this
        return copy(progress = progress.filterNot { it.url == part } + updated)
    }
}

@Serializable
internal data class RepeatSession(val id: String, val snapshot: RepeatSnapshot)
