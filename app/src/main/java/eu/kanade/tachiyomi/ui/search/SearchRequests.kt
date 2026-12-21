package eu.kanade.tachiyomi.ui.search

import eu.kanade.tachiyomi.data.search.SearchCandidateScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import tachiyomi.domain.discovery.SourceHomeRequest
import tachiyomi.domain.search.SearchMedium

// Extension selections are temporary. Replaying a scoped query without them would send
// the text to sources that the user never selected.
internal fun UnifiedSearchState.canRememberQuery(isPrivate: (SearchMedium, Long) -> Boolean): Boolean =
    open &&
        !initializing &&
        !offline &&
        selectedExtensions.isEmpty() &&
        input.trim() == query &&
        scopedRoutes.let { routes ->
            routes.isNotEmpty() && routes.none { !it.tv && isPrivate(it.medium, it.source) }
        }

/** Revalidate saved text before exposing it or requesting anything from the current set of sources. */
internal fun UnifiedSearchState.restoreRememberedSearch(
    text: String,
    savedCategory: String,
    savedGenres: Set<String>,
    genresForCategory: (String?) -> List<UnifiedSearchGenre>,
    isPrivate: (SearchMedium, Long) -> Boolean,
): UnifiedSearchState? {
    if (initializing || !open || offline || input.isNotEmpty() || query.isNotEmpty()) return null
    val scope = savedCategory.takeIf(String::isNotBlank)
    if (scope != null && categories.none { it.id == scope }) return null
    val available = genresForCategory(scope)
    if (!available.map { it.key }.containsAll(savedGenres)) return null
    return copy(
        input = text,
        query = text.trim(),
        category = scope,
        genres = available,
        selectedGenres = savedGenres,
    ).takeIf { it.canRememberQuery(isPrivate) }
}

/** Automatic source refreshes must not replay text in a broader scope than the user chose. */
internal fun UnifiedSearchState.lostSearchScope(
    category: String?,
    extensions: Set<String>,
    genres: Set<String>,
): Boolean = input.isNotBlank() &&
    (
        (this.category != null && category == null) ||
            (selectedExtensions.isNotEmpty() && extensions.isEmpty()) ||
            !genres.containsAll(selectedGenres)
        )

/** Reuse the prepared scope. Only live exploration can retry without a text request. */
internal fun UnifiedSearchState.followUpRoutes(
    prepared: List<UnifiedSearchRoute>?,
    retry: Boolean,
): List<UnifiedSearchRoute> {
    if (!open || offline || initializing || preparing || input.trim() != query) return emptyList()
    if (!retry && (exploring || results.narrowed)) return emptyList()
    val candidates = prepared ?: if (exploring && retry) scopedRoutes.filter(UnifiedSearchRoute::tv) else emptyList()
    return candidates.filter { route ->
        val status = progress[route.key] ?: return@filter false
        !status.loading && (if (retry) status.error != null else status.more && status.error == null)
    }
}

internal class SearchRequests private constructor(
    val routes: List<UnifiedSearchRoute>,
    val byRoute: Map<String, SourceHomeRequest>,
    val privateSources: Map<SearchMedium, Long?>,
    val controls: String,
    previouslyPrivate: Boolean,
) {
    // One text query is shared across media. If it touches a private source, no other
    // medium may send that same text to optional catalogue assistance or retain it.
    val privateQuery = previouslyPrivate || privateSources.values.any { it != null }
    val scopes = routes.filterNot(UnifiedSearchRoute::tv).groupBy(UnifiedSearchRoute::medium)
        .mapValues { (medium, routes) ->
            SearchCandidateScope(medium, routes.mapTo(hashSetOf(), UnifiedSearchRoute::source), privateQuery)
        }
    private val targets = routes.asSequence().filterNot(UnifiedSearchRoute::tv).map { it.medium to it.source }.toSet()

    fun restrictToScope(entry: UnifiedSearchEntry): UnifiedSearchEntry? = when {
        entry.tvChannel != null -> entry
        (entry.medium to entry.source) !in targets -> null
        entry.targets.all { (it.medium to it.source) in targets } -> entry
        else -> entry.restrictTargets(targets)
    }

    companion object {
        suspend fun prepare(
            state: UnifiedSearchState,
            previouslyPrivate: Boolean = false,
            isPrivate: (SearchMedium, Long) -> Boolean,
        ): SearchRequests {
            val context = currentCoroutineContext()
            val routes = ArrayList<UnifiedSearchRoute>()
            val requests = LinkedHashMap<String, SourceHomeRequest>()
            val privateSources = LinkedHashMap<SearchMedium, Long?>()
            val filters = state.selected
            state.scopedRoutes.forEach { route ->
                context.ensureActive()
                val request = UnifiedSearchFilters.request(route, filters) ?: return@forEach
                routes += route
                requests[route.key] = request
                if (!route.tv && privateSources[route.medium] == null) {
                    privateSources[route.medium] = route.source.takeIf { isPrivate(route.medium, it) }
                }
            }
            return SearchRequests(
                routes,
                requests,
                privateSources,
                state.selectedGenres.sorted().joinToString("|"),
                previouslyPrivate,
            )
        }
    }
}
