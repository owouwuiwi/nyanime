package it.lorelore.nyanime.presentation.main

enum class SearchArtworkKind {
    Video,
    Manga,
    Novel,
    Live,
}

data class SearchResultCard(
    val key: String,
    val title: String,
    val badge: String,
    val fallbackBadge: Int,
    val kind: SearchArtworkKind,
    val targetCount: Int,
)

data class SearchResultsState(
    val cards: List<SearchResultCard> = emptyList(),
    val anyCards: Boolean = false,
    val categoryLabel: String? = null,
    val queryLabel: String = "",
    val inputDiffers: Boolean = false,
    val exploring: Boolean = true,
    val initializing: Boolean = true,
    val loading: Boolean = false,
    val more: Boolean = false,
    val failures: Int = 0,
    val exact: Boolean = false,
    val offline: Boolean = false,
    val assistanceAvailable: Boolean = false,
    val assistanceLoading: Boolean = false,
    val correctedQueries: List<String> = emptyList(),
    val genreFiltersActive: Boolean = false,
    val extensionFiltersActive: Boolean = false,
    val otherCount: Int = 0,
    val scrollRevision: Int = 0,
) {
    val narrowed: Boolean get() = otherCount > 0
    val canPage: Boolean
        get() = more && !loading && !initializing && !offline && !inputDiffers && !exploring && !narrowed
}

sealed interface SearchResultsAction {
    data class Open(val key: String) : SearchResultsAction
    data class ViewportChanged(val nearEnd: Boolean, val reading: Boolean) : SearchResultsAction
    data object ChooseCategory : SearchResultsAction
    data object OpenAssistance : SearchResultsAction
    data object ShowOtherTitles : SearchResultsAction
    data object ClearGenres : SearchResultsAction
    data object ClearExtensions : SearchResultsAction
    data object ClearCategory : SearchResultsAction
    data object Retry : SearchResultsAction
    data object LoadMore : SearchResultsAction
}

data class SearchResultMotion(val enterMillis: Int, val placementMillis: Int, val exitMillis: Int)
