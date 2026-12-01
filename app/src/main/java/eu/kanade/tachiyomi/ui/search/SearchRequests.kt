package eu.kanade.tachiyomi.ui.search

import tachiyomi.domain.search.SearchMedium
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import tachiyomi.domain.discovery.SourceHomeRequest

internal class SearchRequests private constructor(
    val routes: List<UnifiedSearchRoute>,
    val byRoute: Map<String, SourceHomeRequest>,
    val privateSources: Map<SearchMedium, Long?>,
    val controls: String,
) {
    companion object {
        suspend fun prepare(
            state: UnifiedSearchState,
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
            return SearchRequests(routes, requests, privateSources, state.selectedGenres.sorted().joinToString("|"))
        }
    }
}
