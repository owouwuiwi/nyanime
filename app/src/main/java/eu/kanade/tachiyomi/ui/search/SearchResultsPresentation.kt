package eu.kanade.tachiyomi.ui.search

import eu.kanade.tachiyomi.R
import it.lorelore.nyanime.presentation.main.SearchArtworkKind
import it.lorelore.nyanime.presentation.main.SearchResultCard
import it.lorelore.nyanime.presentation.main.SearchResultsState
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import tachiyomi.domain.search.SearchMedium

internal data class SearchResultsPresentation(
    val view: SearchResultsState = SearchResultsState(),
    val artwork: Map<String, Any?> = emptyMap(),
)

/** The ranked cards and their prepared drawing data are published as one search state. */
class UnifiedSearchResultSet private constructor(
    val cards: List<UnifiedSearchCard>,
    private val focused: UnifiedSearchResults,
    private val cardViews: List<SearchResultCard>,
    private val focusedViews: List<SearchResultCard>,
    internal val artwork: Map<String, Any?>,
) {
    private val all = UnifiedSearchResults(cards)

    internal fun results(includeOthers: Boolean) = if (includeOthers) all else focused

    internal fun views(includeOthers: Boolean) = if (includeOthers) cardViews else focusedViews

    companion object {
        val Empty = UnifiedSearchResultSet(
            emptyList(), UnifiedSearchResults(emptyList()), emptyList(), emptyList(), emptyMap(),
        )

        internal suspend fun prepare(
            cards: List<UnifiedSearchCard>,
            previous: UnifiedSearchResultSet = Empty,
        ): UnifiedSearchResultSet {
            if (cards.isEmpty()) return Empty
            if (cards == previous.cards) return previous
            val coroutine = currentCoroutineContext()
            val artwork = mutableMapOf<String, Any?>()
            val cardViews = cards.map { card ->
                coroutine.ensureActive()
                val entry = card.entry
                artwork[card.key] = entry.artwork
                SearchResultCard(
                    key = card.key,
                    title = entry.title,
                    badge = entry.categoryTitle,
                    fallbackBadge = when (entry.medium) {
                        SearchMedium.VIDEO -> R.string.unified_search_video
                        SearchMedium.MANGA -> R.string.unified_search_manga
                        SearchMedium.NOVEL -> R.string.novel_library
                    },
                    kind = when {
                        entry.tvChannel != null -> SearchArtworkKind.Live
                        entry.medium == SearchMedium.MANGA -> SearchArtworkKind.Manga
                        entry.medium == SearchMedium.NOVEL -> SearchArtworkKind.Novel
                        else -> SearchArtworkKind.Video
                    },
                    targetCount = card.targets.size,
                )
            }
            val focused = UnifiedSearchCards.results(cards)
            val focusedViews = if (focused.narrowed) {
                val includedKeys = focused.cards.mapTo(mutableSetOf(), UnifiedSearchCard::key)
                cardViews.filter { it.key in includedKeys }
            } else {
                cardViews
            }
            return UnifiedSearchResultSet(cards, focused, cardViews, focusedViews, artwork)
        }
    }
}

internal fun UnifiedSearchState.presentResults(): SearchResultsPresentation {
    if (!open) return SearchResultsPresentation()
    return SearchResultsPresentation(
        view = resultsView(resultSet.views(includeOthers), results.otherCount),
        artwork = resultSet.artwork,
    )
}

private fun UnifiedSearchState.resultsView(cards: List<SearchResultCard>, otherCount: Int) =
    SearchResultsState(
        cards = cards,
        anyCards = this.cards.isNotEmpty(),
        categoryLabel = categories.firstOrNull { it.id == category }?.title,
        queryLabel = query.ifBlank { input.trim() },
        inputDiffers = input.trim() != query,
        exploring = exploring,
        initializing = initializing,
        loading = loading,
        more = more,
        failures = failures,
        exact = exact,
        offline = offline,
        assistanceAvailable = assistance.isNotEmpty(),
        assistanceLoading = assistance.values.any { it.loading },
        correctedQueries = assistance.values.mapNotNull { it.correctedQuery }.distinct(),
        genreFiltersActive = selectedGenres.isNotEmpty(),
        extensionFiltersActive = selectedExtensions.isNotEmpty(),
        otherCount = otherCount,
        scrollRevision = scrollRevision,
    )
