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
import eu.kanade.tachiyomi.data.interests.HomeInterestState
import eu.kanade.tachiyomi.data.interests.HomeInterests
import eu.kanade.tachiyomi.data.interests.InterestChoice
import eu.kanade.tachiyomi.data.interests.InterestKey
import eu.kanade.tachiyomi.data.interests.InterestKind
import eu.kanade.tachiyomi.data.interests.InterestMedia
import eu.kanade.tachiyomi.ui.interests.homeInterestState
import eu.kanade.tachiyomi.ui.privacy.NsfwContentPolicy
import tachiyomi.domain.discovery.homePresentation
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
    val private by remember(incognito) { incognito.changes() }.collectAsState(initial = incognito.get())
    val interests = homeInterestState(editorial && !private)
    val manager = remember { Injekt.get<HomeInterests>() }
    return remember(items, interests, private, editorial) {
        val snapshot = interests.takeIf { editorial && !private && it.personalized } ?: HomeInterestState.Inactive
        val recommender = manager.recommender(snapshot)
        val videoGenres = snapshot.profile.topics.values.filter {
            it.key.media == InterestMedia.VIDEO && it.key.kind == InterestKind.GENRE
        }
        val genreWeights = videoGenres.filter { it.choice == InterestChoice.AUTO || it.choice == InterestChoice.MORE }
            .associate { it.key.value to it.strength }
        val muted = videoGenres.filter { it.choice == InterestChoice.EXCLUDE || it.choice == InterestChoice.LESS }
            .mapTo(hashSetOf()) { it.key }
        HomeViewingSignals.fromHistory(
            items = items.orEmpty(),
            now = System.currentTimeMillis(),
            personalized = snapshot.personalized,
            personalizedAfter = snapshot.after,
            canResume = { anime ->
                editorial && !private && manager.canShowProgress(anime.source, anime.genre.orEmpty())
            },
            genreWeights = genreWeights,
            allowed = { anime ->
                val labels = anime.genre.orEmpty()
                recommender.allows(InterestMedia.VIDEO, anime.source, labels) &&
                    anime.homePresentation?.choices.orEmpty().all {
                        recommender.allows(InterestMedia.VIDEO, it.sourceId, labels)
                    }
            },
            eligibleLabels = { labels ->
                !NsfwContentPolicy.isNsfw(false, labels) &&
                    labels.none { InterestKey.genre(InterestMedia.VIDEO, it) in muted }
            },
        )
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
