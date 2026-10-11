// Modified for Nyanime.
package eu.kanade.tachiyomi.ui.player.loader

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.source.sourceValueOrNull
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.getChangedAt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nyanime.extension.internal.layerInitializedCopy
import nyanime.extension.internal.layerResolveVideo

internal data class PlaybackChoice(
    val states: List<HosterState>,
    val selected: Pair<Int, Int>,
    val video: Video,
)

class HosterLoader {
    companion object {
        /** Preserve source order within each priority, skipping failed or in-flight videos. */
        fun selectBestVideo(hosterState: List<HosterState>): Pair<Int, Int> {
            var first: Pair<Int, Int>? = null
            var unresolved: Pair<Int, Int>? = null
            hosterState.forEachIndexed { hosterIndex, hoster ->
                if (hoster !is HosterState.Ready) return@forEachIndexed
                for ((index, video) in hoster.videoList.withIndex()) {
                    val state = hoster.videoState.getOrNull(index)
                    if (state != Video.State.QUEUE && state != Video.State.READY) continue
                    if (!video.hasPlaybackUrl() && video.initialized) continue
                    if (video.preferred) return hosterIndex to index
                    if (video.hasPlaybackUrl()) {
                        if (first == null) first = hosterIndex to index
                    } else if (unresolved == null) {
                        unresolved = hosterIndex to index
                    }
                }
            }
            return first ?: unresolved ?: (-1 to -1)
        }

        suspend fun getBestVideo(source: AnimeSource, hosterList: List<Hoster>): Video? =
            withContext(Dispatchers.IO) { prepare(source, hosterList)?.video }

        /**
         * Collect ready hosters in one coroutine. Both players share resolution and cancellation
         * semantics. Deferred hosters are only opened on selection or when no earlier video worked.
         */
        internal suspend fun prepare(
            source: AnimeSource,
            hosters: List<Hoster>,
            hostIndex: Int = -1,
            videoIndex: Int = -1,
        ): PlaybackChoice? = coroutineScope {
            val states = hosters.map<Hoster, HosterState> { HosterState.Idle(it.hosterName) }.toMutableList()
            val requested = hostIndex.takeIf { it in hosters.indices && videoIndex >= 0 }
            suspend fun resolve(index: Pair<Int, Int>): PlaybackChoice? {
                val state = states.getOrNull(index.first) as? HosterState.Ready ?: return null
                val video = state.videoList.getOrNull(index.second) ?: return null
                val resolved = getResolvedVideo(source, video)
                currentCoroutineContext().ensureActive()
                states[index.first] = state.getChangedAt(
                    index.second,
                    resolved ?: video,
                    if (resolved == null) Video.State.ERROR else Video.State.READY,
                )
                return resolved?.let { PlaybackChoice(states.toList(), index, it) }
            }

            suspend fun nextAvailable(): PlaybackChoice? {
                while (true) {
                    val candidate = selectBestVideo(states)
                    if (candidate.first < 0) return null
                    resolve(candidate)?.let { return it }
                }
            }

            // An explicit choice often carries a previously prepared video. Try it before
            // starting other hosters so a handoff does not repeat the extraction.
            if (requested != null) {
                val state = EpisodeLoader.loadHosterVideos(source, hosters[requested], force = true)
                states[requested] = state
                if (state is HosterState.Ready && videoIndex in state.videoList.indices) {
                    resolve(requested to videoIndex)?.let { return@coroutineScope it }
                }
                nextAvailable()?.let { return@coroutineScope it }
            }

            val immediate = hosters.indices.filter { !hosters[it].lazy && it != requested }
            val updates = Channel<Pair<Int, HosterState>>(immediate.size)
            val jobs = immediate.map { index ->
                launch {
                    try {
                        val state = EpisodeLoader.loadHosterVideos(source, hosters[index], force = true)
                        updates.trySend(index to state)
                    } catch (cancelled: CancellationException) {
                        // A source can cancel its own operation while the caller remains active.
                        updates.cancel(cancelled)
                        throw cancelled
                    }
                }
            }
            try {
                repeat(immediate.size) {
                    val (index, state) = updates.receive()
                    states[index] = state
                    if (state !is HosterState.Ready) return@repeat
                    val preferred = state.videoList.indexOfFirst { it.preferred }
                    if (preferred in state.videoList.indices) {
                        resolve(index to preferred)?.let { return@coroutineScope it }
                    }
                }
                nextAvailable()?.let { return@coroutineScope it }
                for ((index, hoster) in hosters.withIndex()) {
                    if (states[index] !is HosterState.Idle) continue
                    currentCoroutineContext().ensureActive()
                    states[index] = EpisodeLoader.loadHosterVideos(source, hoster, force = true)
                    nextAvailable()?.let { return@coroutineScope it }
                }
                null
            } finally {
                jobs.forEach { it.cancel() }
                updates.cancel()
            }
        }

        suspend fun getResolvedVideo(source: AnimeSource?, video: Video): Video? = sourceValueOrNull {
            val resolved = if (source is AnimeHttpSource && !video.initialized) {
                source.layerResolveVideo(video)
            } else {
                video
            }
            resolved?.takeIf {
                it.hasPlaybackUrl() && (source is AnimeHttpSource || !it.usesHttpServer())
            }?.layerInitializedCopy()
        }
    }
}
