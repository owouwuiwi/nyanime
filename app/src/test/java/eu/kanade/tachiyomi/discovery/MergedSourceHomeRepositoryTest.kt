package eu.kanade.tachiyomi.discovery

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.data.discovery.MergedSourceHomeRepository
import tachiyomi.data.discovery.mergeHomeCards
import tachiyomi.domain.discovery.SectionState
import tachiyomi.domain.discovery.SourceHomeAccess
import tachiyomi.domain.discovery.SourceHomeFilter
import tachiyomi.domain.discovery.SourceHomeGroup
import tachiyomi.domain.discovery.SourceHomeGroupAccess
import tachiyomi.domain.discovery.SourceHomePage
import tachiyomi.domain.discovery.SourceHomePresentation
import tachiyomi.domain.discovery.SourceHomeRepository
import tachiyomi.domain.discovery.SourceHomeRequest
import tachiyomi.domain.discovery.SourceHomeSection
import tachiyomi.domain.discovery.SourceHomeSource
import tachiyomi.domain.discovery.homePresentation
import tachiyomi.domain.entries.anime.model.Anime
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference

class MergedSourceHomeRepositoryTest {
    @Test fun interruptedAndIncompatibleProvidersCannotLeaveHealthyRowsLoading() = runBlocking {
        val request = SourceHomeRequest("popular")
        for (scenario in 0..3) {
            val merged = MergedSourceHomeRepository({ source ->
                when {
                    source == first -> provider { flowOf(page(item(first.id, first.id))) }
                    scenario == 0 -> provider { emptyFlow() }
                    scenario == 1 -> provider { flowOf(SectionState()) }
                    scenario == 2 -> throw NoSuchMethodError("API")
                    else -> provider { error("Unavailable") }
                }
            }, { access })
            val result = merged.observe(access, request).last()
            assertFalse(result.loading)
            assertEquals(listOf(first.id), result.data!!.items.map { it.source })
            assertTrue(result.error.orEmpty().startsWith("Due:"))
        }
    }

    @Test fun browseAndFilterCursorsCannotInheritTheEndOfAnotherCatalogue() = runBlocking {
        val filter = SourceHomeFilter("Category", SourceHomeFilter.Kind.MULTIPLE, listOf("Adventure"))
        val sources = listOf(first, second).map { it.copy(search = shelf, browseFilters = listOf(filter)) }
        val current = access.copy(
            group = access.group!!.copy(providers = sources),
            providers = sources.map { SourceHomeAccess(it) },
        )
        // Each provider runs in its own collector on Dispatchers.IO.
        val calls = CopyOnWriteArrayList<Pair<Long, SourceHomeRequest>>()
        val merged = MergedSourceHomeRepository({ source ->
            provider { request ->
                calls += source.id to request
                flowOf(page())
            }
        }, { current })
        suspend fun assertPage(request: SourceHomeRequest, vararg expected: Long) {
            calls.clear()
            val result = merged.observe(current, request).last()
            assertNull(result.error)
            assertFalse(result.loading)
            assertEquals(expected.sorted().map { it to request }, calls.sortedBy { it.first })
        }

        val initial = SourceHomeRequest("popular")
        val browse = initial.copy(page = 2, browse = true)
        assertPage(initial, first.id, second.id)
        assertPage(initial.copy(page = 2))
        assertPage(browse, first.id, second.id)
        assertPage(browse.copy(page = 3))

        val search = SourceHomeRequest(SourceHomeRequest.SEARCH, browse = true)
        val filtered = search.copy(page = 2, filters = mapOf(filter.name to filter.options))
        assertPage(search, first.id, second.id)
        assertPage(search.copy(page = 2))
        assertPage(filtered, first.id, second.id)
        assertPage(filtered.copy(page = 3))
    }

    @Test fun selectedDateOnlyQueriesCapableProvidersAndKeepsItsOwnPagination() = runBlocking {
        val dated = second.copy(sections = listOf(shelf.copy(dateFilter = "Date")))
        val current = access.copy(
            group = access.group!!.copy(providers = listOf(first, dated)),
            providers = listOf(SourceHomeAccess(first), SourceHomeAccess(dated)),
        )
        val calls = CopyOnWriteArrayList<Pair<Long, SourceHomeRequest>>()
        val merged = MergedSourceHomeRepository({ source ->
            provider { request ->
                calls += source.id to request
                flowOf(page())
            }
        }, { current })
        assertTrue(current.group!!.sections.single().supportsDate)
        val tomorrow = SourceHomeRequest("popular", date = "2026-09-12")
        merged.observe(current, tomorrow).last()
        merged.observe(current, tomorrow.copy(page = 2)).last()
        merged.observe(current, tomorrow.copy(page = 2, date = "2026-09-13")).last()
        assertEquals(listOf(2L to tomorrow, 2L to tomorrow.copy(page = 2, date = "2026-09-13")), calls)
    }

    @Test fun mergedFeedsPreserveDifferentEpisodesOfOneSeries() = runBlocking {
        val a = item(11, 1)
        val cards = listOf("ep9", "ep8", "ep9").map { id ->
            a.copy(memo = SourceHomePresentation(id = id).attachTo(a.memo))
        }
        val merged = MergedSourceHomeRepository({ source ->
            provider { flowOf(if (source.id == 1L) page(*cards.toTypedArray()) else page()) }
        }, { access })
        val result = merged.observe(access, SourceHomeRequest("popular")).last()
        assertEquals(listOf("ep9", "ep8"), result.data!!.items.map { it.homePresentation?.id })
        assertTrue(result.data!!.items.all { it.id == 11L })
    }

    private val shelf = SourceHomeSection("popular", "Popolari", emptyMap())
    private val first =
        SourceHomeSource(
            1,
            "v1",
            listOf(shelf),
            emptyList(),
            title = "Cartoni",
            sourceName = "Uno",
            homeId = "cartoons",
        )
    private val second = first.copy(id = 2, key = "two", sourceName = "Due")
    private val access = SourceHomeGroupAccess(
        SourceHomeGroup("cartoons", "Cartoni", listOf(first, second)),
        listOf(SourceHomeAccess(first), SourceHomeAccess(second)),
    )
    private fun item(
        id: Long,
        source: Long,
    ) = Anime.create().copy(id = id, source = source, url = "/$id", title = "Titolo uguale")
    private fun page(
        vararg items: Anime,
        next: Boolean = false,
    ) = SectionState(SourceHomePage(items.toList(), next), loading = false)
    private fun provider(
        load: (SourceHomeRequest) -> Flow<SectionState<SourceHomePage>>,
    ) = object : SourceHomeRepository {
        override fun observe(access: SourceHomeAccess, request: SourceHomeRequest, refresh: Boolean) = load(request)
    }

    @Test fun interleavesSourcesWithoutConfusingHomonymousTitles() = runBlocking {
        val a = item(11, 1)
        val b = item(12, 1)
        val c = item(21, 2)
        val merged = MergedSourceHomeRepository({ source ->
            provider { flowOf(if (source.id == 1L) page(a, a, b) else page(c)) }
        }, { access })
        val result = merged.observe(access, SourceHomeRequest("popular")).last()
        assertEquals(listOf(a, c, b), result.data!!.items)
        assertFalse(result.loading)
    }

    @Test fun homePreservesCompleteTitleVariantsWhileWorkLevelMergingRemainsAvailable() = runBlocking {
        val a = item(11, 1).copy(title = "Name: Season 2")
        val b = item(21, 2).copy(title = "Name Season Two")
        val left = a.copy(memo = SourceHomePresentation(catalogIds = mapOf("catalog" to 42)).attachTo(a.memo))
        val right = b.copy(memo = SourceHomePresentation(catalogIds = mapOf("catalog" to 42)).attachTo(b.memo))
        val merged = MergedSourceHomeRepository({ source ->
            provider { flowOf(page(if (source.id == 1L) left else right)) }
        }, { access })
        val cards = merged.observe(access, SourceHomeRequest("popular")).last().data!!.items
        assertEquals(2, cards.size)
        val work = mergeHomeCards(listOf(left, right)).single()
        assertEquals(listOf(1L, 2L), work.homePresentation!!.choices.map { it.sourceId })
    }

    @Test fun conflictingCatalogueIdsNeverMergeHomonymousSeasons() = runBlocking {
        val a = item(11, 1).copy(
            memo = SourceHomePresentation(catalogIds = mapOf("catalog" to 42))
                .attachTo(item(11, 1).memo),
        )
        val b = item(21, 2).copy(
            memo = SourceHomePresentation(catalogIds = mapOf("catalog" to 43))
                .attachTo(item(21, 2).memo),
        )
        val merged = MergedSourceHomeRepository({ source ->
            provider { flowOf(page(if (source.id == 1L) a else b)) }
        }, { access })
        assertEquals(2, merged.observe(access, SourceHomeRequest("popular")).last().data!!.items.size)
    }

    @Test fun aSharedSecondaryIdCannotBridgeConflictingPrimaryIds() = runBlocking {
        fun card(id: Long, source: Long, ids: Map<String, Long>): Anime {
            val anime = item(id, source)
            return anime.copy(memo = SourceHomePresentation(catalogIds = ids).attachTo(anime.memo))
        }
        val firstCard = card(11, 1, mapOf("primary" to 10L))
        val bridge = card(21, 2, mapOf("primary" to 10L, "secondary" to 20L))
        val conflicting = card(31, 3, mapOf("primary" to 11L, "secondary" to 20L))
        val third = second.copy(id = 3, key = "three", sourceName = "Tre")
        val group = access.copy(
            group = access.group!!.copy(providers = listOf(first, second, third)),
            providers = listOf(SourceHomeAccess(first), SourceHomeAccess(second), SourceHomeAccess(third)),
        )
        val merged = MergedSourceHomeRepository({ source ->
            provider {
                flowOf(
                    page(
                        when (source.id) {
                            1L -> firstCard
                            2L -> bridge
                            else -> conflicting
                        },
                    ),
                )
            }
        }, { group })
        val cards = merged.observe(group, SourceHomeRequest("popular")).last().data!!.items
        assertEquals(2, cards.size)
        assertEquals(listOf(1L, 2L), cards.first().homePresentation!!.choices.map { it.sourceId })
    }

    @Test fun laterPagesMergeChoicesWithoutLosingEarlierSources() {
        fun card(id: Long, source: Long, catalogueId: Long): Anime {
            val anime = item(id, source)
            return anime.copy(
                memo = SourceHomePresentation(catalogIds = mapOf("catalog" to catalogueId))
                    .attachTo(anime.memo),
            )
        }
        val firstPage = mergeHomeCards(listOf(card(11, 1, 42)))
        val secondPage = mergeHomeCards(firstPage + card(21, 2, 42))
        val thirdPage = mergeHomeCards(secondPage + card(31, 3, 42))
        assertEquals(1, thirdPage.size)
        assertEquals(listOf(1L, 2L, 3L), thirdPage.single().homePresentation!!.choices.map { it.sourceId })
        assertEquals(3, mergeHomeCards(thirdPage + card(32, 3, 42) + card(41, 4, 43)).size)
    }

    @Test fun searchOnlyQueriesProvidersThatAcceptChosenFilter() = runBlocking {
        val filter = SourceHomeFilter("Genre", SourceHomeFilter.Kind.MULTIPLE, listOf("Fantasy"))
        val limited = first.copy(search = shelf, browseFilters = listOf(filter))
        val other = second.copy(search = shelf, browseFilters = emptyList())
        val group = access.copy(
            group = SourceHomeGroup("cartoons", "Cartoni", listOf(limited, other)),
            providers = listOf(SourceHomeAccess(limited), SourceHomeAccess(other)),
        )
        val queried = CopyOnWriteArrayList<Long>()
        val merged = MergedSourceHomeRepository({ source ->
            provider {
                queried += source.id
                flowOf(page(item(source.id, source.id)))
            }
        }, { group })
        merged.observe(
            group,
            SourceHomeRequest(SourceHomeRequest.SEARCH, filters = mapOf("Genre" to listOf("Fantasy"))),
        ).last()
        assertEquals(listOf(1L), queried)
    }

    @Test fun failingProviderKeepsHealthyResultsAndNamesOnlyTheFailedSource() = runBlocking {
        val merged = MergedSourceHomeRepository({ source ->
            provider {
                flowOf(if (source.id == 1L) page(item(1, 1)) else SectionState(loading = false, error = "Errore"))
            }
        }, { access })
        val result = merged.observe(access, SourceHomeRequest("popular")).last()
        assertEquals(1, result.data!!.items.size)
        assertEquals("Due: Errore", result.error)
    }

    @Test fun slowProviderDoesNotDelayHealthyCards() = runBlocking {
        val never = CompletableDeferred<Unit>()
        val merged = MergedSourceHomeRepository({ source ->
            provider {
                if (source.id == 1L) {
                    flowOf(page(item(1, 1)))
                } else {
                    flow {
                        never.await()
                        emit(page())
                    }
                }
            }
        }, { access })
        val result = withTimeout(2_000) {
            merged.observe(access, SourceHomeRequest("popular")).first { it.data?.items?.isNotEmpty() == true }
        }
        assertTrue(result.loading)
        assertEquals(1, result.data!!.items.size)
    }

    @Test fun unavailableOrOfflineGroupNeverLoadsProviders() = runBlocking {
        val merged = MergedSourceHomeRepository({ error("Must not fetch") }, { access.copy(group = null) })
        assertNull(merged.observe(access, SourceHomeRequest("popular")).last().data)
        val offline = access.copy(offline = true)
        assertNull(merged.observe(offline, SourceHomeRequest("popular")).last().data)
    }

    @Test fun removedSourceCannotLeakLateResults() = runBlocking {
        val current = AtomicReference(access)
        val merged =
            MergedSourceHomeRepository({
                provider {
                    flow {
                        current.set(access.copy(group = null))
                        emit(page(item(1, 1)))
                    }
                }
            }, { current.get() })
        assertNull(merged.observe(access, SourceHomeRequest("popular")).last().data)
    }

    @Test fun paginationStopsEachSourceIndependentlyAndRefreshRestartsIt() = runBlocking {
        val calls = CopyOnWriteArrayList<Pair<Long, Int>>()
        val merged = MergedSourceHomeRepository({ source ->
            provider { request ->
                calls += source.id to request.page
                flowOf(page(item(source.id * 10 + request.page, source.id), next = source.id == 2L))
            }
        }, { access })
        merged.observe(access, SourceHomeRequest("popular")).last()
        merged.observe(access, SourceHomeRequest("popular", 2)).last()
        assertFalse(1L to 2 in calls)
        assertTrue(2L to 2 in calls)
        merged.observe(access, SourceHomeRequest("popular", 2), refresh = true).last()
        assertTrue(1L to 2 in calls)
    }

    @Test fun mergedSectionsAreUniqueAndOnlySupportedSourcesAreQueried() = runBlocking {
        val extra = SourceHomeSection("recent", "Recenti", emptyMap())
        val changed = second.copy(sections = listOf(shelf, extra))
        val group = access.copy(
            group = access.group!!.copy(providers = listOf(first, changed)),
            providers = listOf(SourceHomeAccess(first), SourceHomeAccess(changed)),
        )
        assertEquals(listOf("popular", "recent"), group.group!!.sections.map { it.id })
        val merged = MergedSourceHomeRepository({ source ->
            assertEquals(2L, source.id)
            provider { flowOf(page(item(2, 2))) }
        }, { group })
        assertEquals(2L, merged.observe(group, SourceHomeRequest("recent")).last().data!!.items.single().source)
    }

    @Test fun requestedSourceIsScopedAndStaleOrForgedChoicesAreRejected() = runBlocking {
        var current = access
        val calls = CopyOnWriteArrayList<Long>()
        val merged = MergedSourceHomeRepository({ source ->
            provider {
                calls += source.id
                flowOf(page(item(source.id, source.id)))
            }
        }, { current })
        val selected = access.forProvider(second.key)
        val request = SourceHomeRequest("popular")
        val result = merged.observe(selected, request).last()
        assertEquals(listOf(second.id), calls)
        assertEquals(listOf(second.id), result.data!!.items.map { it.source })
        assertEquals(second.key, selected.selectedProviderKey)

        assertNull(merged.observe(access.copy(selectedProviderKey = second.key), request).last().data)
        current = access.copy(
            group = access.group!!.copy(providers = listOf(first)),
            providers = listOf(SourceHomeAccess(first)),
        )
        assertNull(merged.observe(selected, request).last().data)
        assertEquals(listOf(second.id), calls)
        assertEquals(current, current.forHomeSelection(second.key))
        assertNull(current.forProvider(second.key).group)
        assertEquals(second.key, SourceHomeGroupAccess(loading = true).forHomeSelection(second.key).selectedProviderKey)
    }

    @Test fun singleAndAllSourcesKeepIndependentPagination() = runBlocking {
        val calls = CopyOnWriteArrayList<Pair<Long, Int>>()
        val merged = MergedSourceHomeRepository({ source ->
            provider { request ->
                calls += source.id to request.page
                flowOf(page(item(source.id * 10 + request.page, source.id)))
            }
        }, { access })
        val selected = access.forProvider(first.key)
        val request = SourceHomeRequest("popular")
        merged.observe(selected, request).last()
        merged.observe(selected, request.copy(page = 2)).last()
        assertEquals(listOf(first.id to 1), calls)

        calls.clear()
        merged.observe(access, request.copy(page = 2)).last()
        assertEquals(setOf(first.id to 2, second.id to 2), calls.toSet())
    }

    @Test fun mixedRefreshRecoversTheFailedSourceWithoutBlockingItsHealthyPeer() = runBlocking {
        var secondFails = true
        val merged = MergedSourceHomeRepository({ source ->
            provider {
                flowOf(
                    if (source == second && secondFails) {
                        SectionState(loading = false, error = "Offline")
                    } else {
                        page(item(source.id, source.id))
                    },
                )
            }
        }, { access })
        val request = SourceHomeRequest("popular")
        val partial = merged.observe(access, request).last()
        assertEquals(listOf(first.id), partial.data!!.items.map { it.source })
        assertEquals("Due: Offline", partial.error)
        val selected = merged.observe(access.forProvider(first.key), request).last()
        assertEquals(listOf(first.id), selected.data!!.items.map { it.source })
        assertNull(selected.error)

        secondFails = false
        val recovered = merged.observe(access, request, refresh = true).last()
        assertEquals(listOf(first.id, second.id), recovered.data!!.items.map { it.source })
        assertNull(recovered.error)
    }
}
