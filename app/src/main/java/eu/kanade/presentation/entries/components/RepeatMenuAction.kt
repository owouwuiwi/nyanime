package eu.kanade.presentation.entries.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.presentation.components.AppBar
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.track.repeat.RepeatEntry
import eu.kanade.tachiyomi.data.track.repeat.RepeatKind
import eu.kanade.tachiyomi.data.track.repeat.RepeatSessions
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
internal fun <T : Any> rememberRepeatMenuAction(
    entry: RepeatEntry,
    parts: List<T>,
    partUrl: (T) -> String,
    onOpen: (T, String) -> Unit,
): AppBar.OverflowAction? {
    if (entry.url.isBlank() || parts.isEmpty()) return null
    val partsByUrl = remember(parts) { parts.associateBy(partUrl).filterKeys(String::isNotBlank) }
    if (partsByUrl.isEmpty()) return null

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessions = remember { Injekt.get<RepeatSessions>() }
    val activeFlow = remember(sessions, entry) {
        sessions.revisions.map {
            try {
                sessions.active(entry) != null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
        }.distinctUntilChanged()
    }
    val active by activeFlow.collectAsStateWithLifecycle(initialValue = false)
    var opening by remember(entry) { mutableStateOf(false) }
    val title = when (entry.kind) {
        RepeatKind.Anime -> if (active) {
            R.string.entry_repeat_resume_anime
        } else {
            R.string.entry_repeat_start_anime
        }
        RepeatKind.Manga -> if (active) {
            R.string.entry_repeat_resume_manga
        } else {
            R.string.entry_repeat_start_manga
        }
    }
    return AppBar.OverflowAction(
        title = stringResource(title),
        onClick = {
            if (!opening) {
                opening = true
                scope.launch {
                    try {
                        val part = sessions.startOrResume(entry, partsByUrl.keys.toList())?.let(partsByUrl::get)
                        val session = sessions.active(entry)
                        if (part != null && session != null) {
                            onOpen(part, session.id)
                        } else {
                            context.toast(context.getString(R.string.entry_repeat_part_hidden))
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        context.toast(context.getString(R.string.entry_repeat_open_failed))
                    } finally {
                        opening = false
                    }
                }
            }
        },
    )
}
