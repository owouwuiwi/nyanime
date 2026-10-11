package eu.kanade.tachiyomi.ui.discovery

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.data.discovery.HomeViewingSignals
import eu.kanade.tachiyomi.data.discovery.LocalHomeItem
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

internal enum class DiscoveryLead { FEATURED, RESUME }

internal fun discoveryLeadOrder(resumeFirst: Boolean): List<DiscoveryLead> =
    if (resumeFirst) {
        listOf(DiscoveryLead.RESUME, DiscoveryLead.FEATURED)
    } else {
        listOf(DiscoveryLead.FEATURED, DiscoveryLead.RESUME)
    }

@Composable
internal fun rememberHomeViewingSignals(items: List<LocalHomeItem>?, editorial: Boolean): HomeViewingSignals {
    val incognito = remember { Injekt.get<BasePreferences>().incognitoMode() }
    val private by incognito.changes().collectAsState(initial = incognito.get())
    return remember(items, editorial, private) {
        HomeViewingSignals.fromHistory(items.orEmpty(), System.currentTimeMillis(), editorial && !private)
    }
}

@Composable
internal fun KeepDiscoveryStartVisible(state: LazyListState, resumeFirst: Boolean) {
    val previous = remember(state) { mutableStateOf(resumeFirst) }
    LaunchedEffect(state, resumeFirst) {
        // Lazy lists preserve the old anchor key when history arrives; do not jump away from a reader's scroll.
        val promoted = resumeFirst && !previous.value
        previous.value = resumeFirst
        if (promoted &&
            !state.isScrollInProgress &&
            state.firstVisibleItemIndex <= 1 &&
            state.firstVisibleItemScrollOffset == 0
        ) {
            state.requestScrollToItem(0)
        }
    }
}
