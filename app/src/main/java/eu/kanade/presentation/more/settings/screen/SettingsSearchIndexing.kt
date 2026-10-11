package eu.kanade.presentation.more.settings.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.Flow

/** Building the search catalog must not perform work intended for a screen the user has opened. */
internal val LocalSettingsSearchIndexing = staticCompositionLocalOf { false }

/** Only for secondary text and menu contents. Row identity, title and availability must not depend on these. */
@Composable
internal fun <T> settingsDisplayValue(initial: T, source: () -> Flow<T>): T {
    if (LocalSettingsSearchIndexing.current) return initial
    return remember { source() }.collectAsState(initial).value
}
