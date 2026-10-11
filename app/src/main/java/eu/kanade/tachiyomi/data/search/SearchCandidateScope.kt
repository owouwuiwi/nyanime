package eu.kanade.tachiyomi.data.search

import tachiyomi.domain.search.LexicalTitleMatcher
import tachiyomi.domain.search.SearchCandidateProvider
import tachiyomi.domain.search.SearchMedium
import tachiyomi.domain.search.SearchSession
import tachiyomi.domain.search.SearchTitle

/** Source dictionaries are shared, but a suggestion must belong to this search's allowed scope. */
internal data class SearchCandidateScope(
    val medium: SearchMedium,
    val sources: Set<Long>?,
    val privateSession: Boolean,
) {
    fun allows(candidate: SearchTitle): Boolean {
        if (privateSession || candidate.medium != medium) return false
        if (sources == null) return true
        // Catalogue metadata and local documents have no extension identity.
        val source = candidate.sourceId ?: return candidate.origin != "extension"
        return source in sources
    }
}

/** Explicit source searches keep their paging cursors, without access to the shared dictionary or catalogue. */
internal fun privateSearchSession(
    query: String,
    medium: SearchMedium,
    exact: Boolean,
    allowNetwork: Boolean,
) = SearchSession(
    query,
    medium,
    provider = PrivateCandidates,
    matcher = LexicalTitleMatcher(),
    enabled = false,
    online = false,
    exact = exact,
    allowNetwork = allowNetwork,
)

private object PrivateCandidates : SearchCandidateProvider {
    override suspend fun candidates(query: String, medium: SearchMedium, online: Boolean) = emptyList<SearchTitle>()
    override suspend fun remember(items: List<SearchTitle>) = Unit
}
