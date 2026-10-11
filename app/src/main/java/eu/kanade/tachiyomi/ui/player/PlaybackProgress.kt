package eu.kanade.tachiyomi.ui.player

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.items.episode.service.getEpisodeSort
import java.util.concurrent.atomic.AtomicLong

/** Both players report milliseconds to storage. Only an explicit completion may omit the duration. */
internal object PlaybackProgress {
    fun update(
        episodeId: Long,
        seen: Boolean,
        position: Long?,
        duration: Long?,
        threshold: Float,
        completed: Boolean = false,
        knownDuration: Long = 0L,
        localOnly: Boolean = false,
    ): EpisodeUpdate? {
        val length = duration?.takeIf { it > 0 } ?: knownDuration.takeIf { completed && it > 0 }
        if (!completed && (position == null || position < 0 || length == null)) return null
        val elapsed = if (completed) length else position?.coerceAtMost(requireNotNull(length))
        val reached = completed || (length != null && elapsed != null && elapsed >= length * threshold)
        return EpisodeUpdate(
            id = episodeId,
            seen = seen || reached,
            lastSecondSeen = elapsed,
            totalSeconds = length,
            localOnly = localOnly,
        )
    }

    /** Players return either an Android Int extra or a Long extra, with or without a stop reason. */
    fun milliseconds(value: Any?): Long? = when (value) {
        is Long -> value
        is Int -> value.toLong()
        else -> null
    }

    fun deletionCandidate(anime: Anime, episodes: List<Episode>, episodeId: Long, slots: Int): Episode? {
        if (slots < 0) return null
        val ordered = episodes.sortedWith(getEpisodeSort(anime, sortDescending = false))
        val current = ordered.indexOfFirst { it.id == episodeId }
        if (current < slots) return null
        return ordered[current - slots].takeIf { it.seen }
    }
}

/** Order saves by when the player emitted them, including backward seeks and a quick close. */
internal class PlaybackWrites {
    private val counter = AtomicLong()
    private val lock = Mutex()
    private val saved = mutableMapOf<Long, Long>()

    fun next(): Long = counter.incrementAndGet()

    suspend fun apply(episodeId: Long, order: Long, write: suspend () -> Unit) {
        lock.withLock {
            if (order <= (saved[episodeId] ?: 0L)) return
            write()
            saved[episodeId] = order
        }
    }
}
