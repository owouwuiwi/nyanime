package eu.kanade.tachiyomi.ui.player.session

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Only a foreground session can acquire its first window. A trip to the launcher must not
 * consume the timeout, and a real foreground timeout must not cancel the caller's selection.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun awaitPlaybackSurface(
    foreground: Flow<Boolean>,
    ready: StateFlow<Boolean>,
    timeoutMillis: Long = 10_000,
): Boolean = foreground.distinctUntilChanged()
    .mapLatest { visible ->
        if (!visible) return@mapLatest null
        withTimeoutOrNull(timeoutMillis) { ready.first { it } } ?: false
    }
    .filterNotNull()
    .first()
