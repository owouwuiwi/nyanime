package eu.kanade.tachiyomi.ui.player.session

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * One renderer per service session. The UI can hide, replace and resize hosts without
 * waiting for the decoder. Only the session's own surface can cross the dispatcher.
 * No monitor is held across a native call. Disposal drains any call already in progress.
 */
internal class PlaybackSurfaceQueue<S : Any>(
    private val dispatcher: CoroutineDispatcher,
    private val ready: MutableStateFlow<Boolean>,
    private val attach: (S) -> Unit,
    private val resize: (Int, Int) -> Unit,
    private val detach: () -> Unit,
    private val failure: (Exception) -> Unit,
) {
    private val lock = Any()
    private val requests = Channel<Pair<Int, Int>>(Channel.CONFLATED)
    private var worker: Job? = null
    private var target: S? = null
    private var desired: Pair<Int, Int>? = null
    private var closed = false

    fun show(surface: S, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        synchronized(lock) {
            if (closed) return
            check(target == null || target === surface)
            if (target == null) {
                target = surface
                worker = CoroutineScope(dispatcher).launch { render(surface) }
            }
            val next = width to height
            if (desired != next) {
                desired = next
                requests.trySend(next)
            }
        }
    }

    /** The compositor has already disconnected this output from its old window. */
    fun hide() {
        synchronized(lock) {
            desired = null
            ready.value = false
        }
    }

    suspend fun close() {
        val pending = synchronized(lock) {
            closed = true
            desired = null
            ready.value = false
            requests.close()
            worker
        }
        pending?.join()
    }

    private suspend fun render(surface: S) {
        var attached = false
        var applied: Pair<Int, Int>? = null
        var failed = false
        for (next in requests) {
            if (failed || !requested(next)) continue
            try {
                if (!attached) {
                    attach(surface)
                    attached = true
                }
                if (!requested(next)) continue
                if (applied != next) {
                    resize(next.first, next.second)
                    applied = next
                }
                synchronized(lock) {
                    ready.value = !closed && desired == next
                }
            } catch (error: Exception) {
                failed = true
                ready.value = false
                failure(error)
            }
        }
        if (attached) {
            try {
                detach()
            } catch (error: Exception) {
                failure(error)
            }
        }
    }

    private fun requested(size: Pair<Int, Int>): Boolean = synchronized(lock) {
        !closed && desired == size
    }
}
