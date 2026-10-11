package eu.kanade.tachiyomi.ui.interests

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.tachiyomi.data.discovery.FeaturedHomeCards
import eu.kanade.tachiyomi.data.discovery.MangaHomeItem
import eu.kanade.tachiyomi.data.discovery.SourceHomeSourceChoice
import eu.kanade.tachiyomi.data.interests.HomeInterestState
import eu.kanade.tachiyomi.data.interests.HomeInterests
import eu.kanade.tachiyomi.data.interests.HomeRecommender
import eu.kanade.tachiyomi.data.interests.InterestEntry
import eu.kanade.tachiyomi.data.interests.InterestMedia
import eu.kanade.tachiyomi.data.interests.Suggestion
import eu.kanade.tachiyomi.ui.discovery.SourceHomeScreenModel
import eu.kanade.tachiyomi.ui.discovery.manga.MangaHomeScreenModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import tachiyomi.domain.discovery.homePresentation
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private fun Anime.videoEntry() = InterestEntry(InterestMedia.VIDEO, source, id)
private fun MangaHomeItem.suggestionKey() = "${manga.source}:${manga.id}"
private fun Manga.mangaEntry() = InterestEntry(InterestMedia.MANGA, source, id)

/** SourceHomeChoice has no genres or library flag. Resolve the actual edition from the feed only. */
internal fun HomeRecommender.videoSuggestions(
    candidates: Sequence<Anime>,
    preferredId: (Anime) -> Long,
): List<Suggestion<Anime>> {
    val cards = candidates.take(HomeRecommender.MAX_CANDIDATES).toList()
    val editions = cards.groupBy(Anime::videoEntry)
    val checked = mutableMapOf<InterestEntry, Boolean>()
    fun permitted(entry: InterestEntry) = checked.getOrPut(entry) {
        editions[entry]?.all { allowsCandidate(entry, it.genre.orEmpty(), it.favorite) }
            ?: allowsCandidate(entry, emptyList(), saved = false)
    }

    val resolved = cards.asSequence().mapNotNull { card ->
        val choices = card.homePresentation?.choices.orEmpty()
        val parent = card.parentId?.takeIf { it > 0L }
        if (parent != null && !permitted(InterestEntry(InterestMedia.VIDEO, card.source, parent))) {
            return@mapNotNull null
        }
        if (!permitted(card.videoEntry())) return@mapNotNull null
        if (choices.isEmpty()) return@mapNotNull card
        val identities = choices.map { InterestEntry(InterestMedia.VIDEO, it.sourceId, it.animeId) }
        if (!identities.all(::permitted)) return@mapNotNull null
        val preferred = preferredId(card)
        val actual = if (preferred == card.id) {
            card
        } else {
            val entry = identities.singleOrNull { it.entryId == preferred } ?: return@mapNotNull null
            editions[entry]?.firstOrNull() ?: return@mapNotNull null
        }
        // The Home click handler also resolves preferences. Pin only this suggestion to the edition
        // that was actually scored, leaving the original editorial card and its choices intact.
        val presentation = actual.homePresentation ?: return@mapNotNull actual
        actual.copy(memo = presentation.copy(choices = emptyList()).attachTo(actual.memo))
    }
    return suggest(
        media = InterestMedia.VIDEO,
        candidates = resolved,
        entry = Anime::videoEntry,
        genres = { it.genre.orEmpty() },
        saved = Anime::favorite,
        key = FeaturedHomeCards::key,
    )
}

internal fun HomeRecommender.mangaSuggestions(candidates: Sequence<MangaHomeItem>): List<Suggestion<MangaHomeItem>> {
    val cards = candidates.take(HomeRecommender.MAX_CANDIDATES).toList()
    // A feed can repeat the same identity across updates and shelves with different detail levels.
    // Apply the strictest metadata seen anywhere in the bounded set, including alternate editions.
    val blocked = hashSetOf<InterestEntry>()
    fun checkEdition(manga: Manga) {
        val entry = manga.mangaEntry()
        if (!allowsCandidate(entry, manga.genre.orEmpty(), manga.favorite)) blocked += entry
    }
    for (card in cards) {
        checkEdition(card.manga)
        card.sourceVariants.forEach { checkEdition(it.manga) }
    }
    return suggest(
        media = InterestMedia.MANGA,
        candidates = cards.asSequence().filter { item ->
            item.manga.mangaEntry() !in blocked && item.sourceVariants.none { it.manga.mangaEntry() in blocked }
        },
        entry = { it.manga.mangaEntry() },
        genres = { it.manga.genre.orEmpty() },
        saved = { it.manga.favorite },
        key = MangaHomeItem::suggestionKey,
    )
}

@Composable
internal fun homeInterestState(active: Boolean): HomeInterestState {
    if (!active) return HomeInterestState.Inactive
    val interests = remember { Injekt.get<HomeInterests>() }
    val snapshot by interests.state.collectAsStateWithLifecycle()
    return snapshot
}

/** Use only content the visible page has already obtained. No extra catalogue or source request. */
@Composable
internal fun VideoSuggestions(
    model: SourceHomeScreenModel,
    provider: String?,
    active: Boolean,
    refreshKey: Int,
    onOpen: (Anime) -> Unit,
) {
    if (!active) return
    val manager = remember { Injekt.get<HomeInterests>() }
    val context = LocalContext.current.applicationContext
    val suggestions = remember(model, provider, manager, context) {
        val sections = model.state.map { current ->
            if (current.access.offline || current.access.selectedProviderKey != provider) {
                emptyMap()
            } else {
                current.sections
            }
        }.distinctUntilChanged()
        combine(sections, manager.state) { rows, snapshot ->
            if (!snapshot.hasTopics) return@combine emptyList()
            val candidates = rows.values.asSequence().flatMap { it.data?.items.orEmpty() }
            manager.recommender(snapshot).videoSuggestions(candidates) { anime ->
                SourceHomeSourceChoice.preferredAnimeId(context, anime)
            }
        }.flowOn(Dispatchers.Default)
    }
    key(suggestions) {
        val items by suggestions.collectAsStateWithLifecycle(emptyList())
        SuggestedTitles(
            media = InterestMedia.VIDEO,
            suggestions = items,
            manager = manager,
            refreshKey = refreshKey,
            title = Anime::title,
            cover = { it },
            id = FeaturedHomeCards::key,
            onOpen = { anime ->
                val state = manager.state.value
                if (state.hasTopics) {
                    val ranker = manager.recommender(state)
                    if (ranker.allowsCandidate(anime.videoEntry(), anime.genre.orEmpty(), anime.favorite)) {
                        onOpen(anime)
                    }
                }
            },
        )
    }
}

@Composable
internal fun MangaSuggestions(
    model: MangaHomeScreenModel,
    active: Boolean,
    onOpen: (Manga) -> Unit,
) {
    if (!active) return
    val manager = remember { Injekt.get<HomeInterests>() }
    val suggestions = remember(model, manager) {
        val sections = model.state.map { current -> if (current.offline) emptyMap() else current.rows }
            .distinctUntilChanged()
        combine(sections, manager.state) { rows, snapshot ->
            if (!snapshot.hasTopics) return@combine emptyList()
            val candidates = rows.values.asSequence().flatMap { it.page?.items.orEmpty() }
            manager.recommender(snapshot).mangaSuggestions(candidates)
        }.flowOn(Dispatchers.Default)
    }
    key(suggestions) {
        val items by suggestions.collectAsStateWithLifecycle(emptyList())
        SuggestedTitles(
            media = InterestMedia.MANGA,
            suggestions = items,
            manager = manager,
            refreshKey = 0,
            title = { it.manga.title },
            cover = { it.manga },
            id = MangaHomeItem::suggestionKey,
            onOpen = { item ->
                val state = manager.state.value
                if (state.hasTopics && manager.recommender(state).mangaSuggestions(sequenceOf(item)).isNotEmpty()) {
                    onOpen(item.manga)
                }
            },
        )
    }
}
