package eu.kanade.tachiyomi.ui.search

import eu.kanade.tachiyomi.data.search.privateSearchSession
import it.lorelore.nyanime.presentation.main.HomeCategory
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.search.ExtensionSearchAdapter
import tachiyomi.domain.search.SearchMedium
import tachiyomi.domain.search.SearchPage
import tachiyomi.domain.search.SearchTitle

class SearchInteractionTest {
    private val source = UnifiedSearchRoute(
        "video:1",
        SearchMedium.VIDEO,
        1,
        "First",
        "en",
        "cinema",
        "Cinema",
        extension = "public",
    )
    private val other = source.copy(key = "video:2", source = 2L, category = "other", extension = "private")
    private val search = UnifiedSearchState(
        open = true,
        initializing = false,
        input = " Title ",
        query = "Title",
        routes = listOf(source, other),
        category = source.category,
        extensions = listOf(UnifiedSearchExtension("public", "First", SearchMedium.VIDEO)),
    )

    @Test
    fun rememberOnlySubmittedQueriesWithARestorablePublicScope() {
        fun UnifiedSearchState.remember() = canRememberQuery { _, id -> id == other.source }
        assertTrue(search.remember())
        assertFalse(search.copy(category = null).remember())
        assertFalse(search.copy(category = "missing").remember())
        assertFalse(search.copy(input = "Title draft").remember())
        assertFalse(search.copy(selectedExtensions = setOf("public")).remember())
        assertFalse(search.copy(initializing = true).remember())
        assertFalse(search.copy(offline = true).remember())
        assertFalse(search.copy(open = false).remember())
    }

    @Test
    fun lastQueryOnlyReopensAfterCheckingTheCurrentScopeAndNeverReplacesTypedText() {
        val empty = search.copy(
            category = null,
            input = "",
            query = "",
            categories = listOf(HomeCategory(source.category, source.categoryTitle)),
        )
        fun UnifiedSearchState.restore(category: String = source.category.orEmpty(), genres: Set<String> = emptySet()) =
            restoreRememberedSearch("Saved", category, genres, { emptyList() }) { _, id -> id == other.source }

        assertEquals("Saved", empty.restore()?.query)
        assertEquals(source.category, empty.restore()?.category)
        assertEquals(null, empty.restore(category = ""))
        assertEquals(null, empty.restore(category = "removed"))
        assertEquals(null, empty.restore(genres = setOf("removed")))
        assertEquals(null, empty.copy(routes = listOf(other)).restore())
        assertEquals(null, empty.copy(initializing = true).restore())
        assertEquals(null, empty.copy(input = "typing").restore())
    }

    @Test
    fun changingFiltersDoesNotConvertAPrivateQueryIntoAPublicSuggestion() = runBlocking {
        val privateQuery = SearchRequests.prepare(search, previouslyPrivate = true) { _, _ -> false }
        val publicQuery = SearchRequests.prepare(search) { _, _ -> false }
        assertEquals(publicQuery.routes, privateQuery.routes)
        assertTrue(privateQuery.scopes.getValue(source.medium).privateSession)
        assertFalse(publicQuery.scopes.getValue(source.medium).privateSession)
    }

    @Test
    fun searchButtonCountsSelectedGenresAndExtensionsOnly() {
        val empty = search.copy(selectedGenres = emptySet(), selectedExtensions = emptySet())
        assertEquals(0, empty.filterState().activeCount)
        val filtered = empty.copy(selectedGenres = setOf("drama", "fantasy"), selectedExtensions = setOf("private"))
        assertEquals(3, filtered.filterState().activeCount)
        assertEquals(1, filtered.copy(selectedGenres = emptySet()).filterState().activeCount)
    }

    @Test
    fun activeExtensionIsNamedOnlyWhenUnambiguous() {
        assertEquals(null, search.filterState().extensionName)
        val selected = search.copy(selectedExtensions = setOf("public"))
        assertEquals("First", selected.filterState().extensionName)
        val multiple = search.copy(selectedExtensions = setOf("public", "private")).filterState()
        assertEquals(null, multiple.extensionName)
        assertEquals(2, multiple.extensionCount)
    }

    @Test
    fun removingTheLastSelectedSourceOrCategoryRequiresConfirmationBeforeWidening() {
        val scoped = search.copy(selectedExtensions = setOf("first", "second"))
        assertTrue(scoped.lostSearchScope(source.category, emptySet(), emptySet()))
        assertTrue(scoped.lostSearchScope(null, setOf("first"), emptySet()))
        assertFalse(scoped.lostSearchScope(source.category, setOf("first"), emptySet()))
        assertFalse(scoped.copy(input = "").lostSearchScope(null, emptySet(), emptySet()))
        val genres = search.copy(selectedGenres = setOf("adventure", "drama"))
        assertTrue(genres.lostSearchScope(source.category, emptySet(), setOf("drama")))
    }

    @Test
    fun paginationIsOnlyAvailableForSettledQueriesWithAUsableNextPage() {
        val more = UnifiedSearchProgress(more = true)
        val paged = search.copy(progress = mapOf(source.key to more))
        val view = paged.presentResults().view
        assertTrue(view.canPage)
        assertFalse(view.copy(loading = true).canPage)
        assertFalse(view.copy(initializing = true).canPage)
        assertFalse(view.copy(offline = true).canPage)
        assertFalse(view.copy(otherCount = 1).canPage)
        assertFalse(view.copy(inputDiffers = true).canPage)
        assertFalse(view.copy(exploring = true).canPage)
        assertFalse(paged.copy(progress = mapOf(source.key to more.copy(error = "offline"))).more)
        assertFalse(paged.copy(query = "", input = "").more)
        assertTrue(paged.copy(query = "", input = "", selectedGenres = setOf("selected")).more)
    }

    @Test
    fun pagingAndRetryTargetDifferentSourcesAndNeverSubmitDraftText() {
        val live = source.copy(key = "live", tv = true)
        val busy = source.copy(key = "loading")
        val prepared = listOf(source, live, busy)
        val request = search.copy(
            routes = prepared,
            progress = mapOf(
                source.key to UnifiedSearchProgress(more = true),
                live.key to UnifiedSearchProgress(error = "offline"),
                busy.key to UnifiedSearchProgress(more = true, loading = true),
            ),
        )
        assertEquals(listOf(source), request.followUpRoutes(prepared, retry = false))
        assertEquals(listOf(live), request.followUpRoutes(prepared, retry = true))
        assertTrue(request.copy(input = "Draft").followUpRoutes(prepared, retry = false).isEmpty())
        assertTrue(request.copy(offline = true).followUpRoutes(prepared, retry = true).isEmpty())
        assertTrue(request.followUpRoutes(null, retry = true).isEmpty())
        val exploring = request.copy(query = "", input = "")
        assertEquals(listOf(live), exploring.followUpRoutes(null, retry = true))
        assertTrue(exploring.followUpRoutes(null, retry = false).isEmpty())
    }

    @Test
    fun searchDictionaryAndAlternateTargetsUseOnlyEligibleSources() = runBlocking {
        val requests = SearchRequests.prepare(search) { _, _ -> false }
        val scope = requests.scopes.getValue(SearchMedium.VIDEO)
        val title = SearchTitle("title", "Title", SearchMedium.VIDEO, sourceId = source.source)
        assertTrue(scope.allows(title))
        assertFalse(scope.allows(title.copy(sourceId = other.source)))
        assertFalse(scope.allows(title.copy(sourceId = 999)))
        assertFalse(scope.allows(title.copy(medium = SearchMedium.MANGA)))
        assertFalse(scope.allows(title.copy(sourceId = null)))
        assertTrue(scope.allows(title.copy(sourceId = null, origin = "catalogue")))

        val visible = UnifiedSearchTarget(1, source.source, source.medium, "First")
        val removed = UnifiedSearchTarget(2, 999, source.medium, "Removed")
        val card = UnifiedSearchEntry(
            "key",
            source.medium,
            source.source,
            "/title",
            "Title",
            source.category,
            source.categoryTitle,
            targets = listOf(visible, removed),
        )
        assertEquals(listOf(visible), requests.restrictToScope(card)?.targets)
        assertEquals(null, requests.restrictToScope(card.copy(source = removed.source)))
    }

    @Test
    fun explicitIncognitoSearchKeepsOriginalQueryAndPagingAndHonorsOfflineMode() = runBlocking {
        val calls = mutableListOf<Pair<Int, String>>()
        val adapter = object : ExtensionSearchAdapter<String> {
            override val key = source.key
            override fun identity(item: String) = item
            override fun title(item: String) = SearchTitle(item, item, source.medium, sourceId = source.source)
            override suspend fun fetch(page: Int, query: String): SearchPage<String> {
                calls += page to query
                return SearchPage(listOf("item$page"), hasNextPage = page == 1)
            }
        }
        val query = "An unusual spelling"
        val session = privateSearchSession(query, source.medium, exact = false, allowNetwork = true)
        assertTrue(session.suggestions().isEmpty())
        assertEquals(SearchPage(listOf("item1"), true), session.search(adapter, 1))
        assertEquals(SearchPage(listOf("item2"), false), session.search(adapter, 2))
        assertTrue(session.suggestions().isEmpty())
        val offline = privateSearchSession(query, source.medium, exact = true, allowNetwork = false)
        assertTrue(offline.search(adapter, 1).items.isEmpty())
        assertEquals(listOf(1 to query, 2 to query), calls)
    }

    @Test
    fun aMixedPrivateQueryCannotLeakThroughSuggestionsForAnotherMedium() = runBlocking {
        val manga = other.copy(key = "manga:2", medium = SearchMedium.MANGA)
        val mixed = search.copy(category = null, routes = listOf(source, manga))
        val requests = SearchRequests.prepare(mixed) { medium, _ -> medium == SearchMedium.MANGA }
        assertEquals(2, requests.routes.size)
        assertEquals(2, requests.scopes.size)
        for ((medium, scope) in requests.scopes) {
            assertTrue(scope.privateSession)
            assertFalse(scope.allows(SearchTitle("catalogue", "Title", medium, origin = "catalogue")))
            assertFalse(scope.allows(SearchTitle("title", "Title", medium, sourceId = source.source)))
        }
    }
}
