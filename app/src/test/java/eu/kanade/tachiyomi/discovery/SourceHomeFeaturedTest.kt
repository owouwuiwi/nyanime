package eu.kanade.tachiyomi.discovery

import eu.kanade.tachiyomi.data.discovery.HomeViewingSignals
import eu.kanade.tachiyomi.data.discovery.SourceHomeFeatured
import eu.kanade.tachiyomi.data.discovery.SourceHomeSourceChoice
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.data.discovery.mergeHomeCards
import tachiyomi.domain.discovery.SectionState
import tachiyomi.domain.discovery.SourceHomeAccess
import tachiyomi.domain.discovery.SourceHomeGroup
import tachiyomi.domain.discovery.SourceHomeGroupAccess
import tachiyomi.domain.discovery.SourceHomePage
import tachiyomi.domain.discovery.SourceHomePresentation
import tachiyomi.domain.discovery.SourceHomeSection
import tachiyomi.domain.discovery.SourceHomeSectionGroup
import tachiyomi.domain.discovery.SourceHomeSource
import tachiyomi.domain.discovery.homePresentation
import tachiyomi.domain.entries.anime.model.Anime

class SourceHomeFeaturedTest {
    private val trending = SourceHomeSection("trending", "A", emptyMap())
    private val picks = SourceHomeSection("picks", "B", emptyMap(), "featured")
    private val posters = SourceHomeSection("posters", "C", emptyMap())
    private val viewing = HomeViewingSignals.fromHistory(emptyList(), 0, personalized = false)

    @Test
    fun `three and ten declared cards sharing two works show all eleven in source order`() {
        val access = access(provider(1, trending, picks, posters))
        val sections = mapOf(
            picks.id to page((2L..11L).map { card(it) }),
            trending.id to page((1L..3L).map { card(it) }),
            posters.id to page(listOf(card(12))),
        )
        for (editorial in listOf(true, false)) {
            val featured = requireNotNull(SourceHomeFeatured.create(access, editorial))
            assertEquals(listOf("trending", "picks"), featured.requests(access, sections, retry = false))
            val result = featured.collect(sections, viewing)
            assertEquals((1L..11L).toList(), result.data!!.items.map { it.id })
            assertNull(result.data?.title)
            assertFalse(result.loading)
            val rows = access.group!!.rows.filterNot(featured::replaces)
            assertEquals(listOf("posters"), rows.map { it.sections.single().id })
        }
    }

    @Test
    fun `repeated anchor keeps the original episode and the other provider and preserves edition labels`() {
        val access = access(provider(1, trending, picks), provider(2, picks))
        val featured = requireNotNull(SourceHomeFeatured.create(access, true))
        val original = card(1, target = "first")
        val edition = original.copy(title = "Other edition")
        val other = card(2, source = 2, target = "alternate").copy(title = original.title)
        val later = mergeHomeCards(
            listOf(card(1, target = "later"), other),
            preserveTitleVariants = true,
        )
        val sections = mapOf(trending.id to page(listOf(original)), picks.id to page(later + edition))
        val result = featured.collect(sections, viewing).data!!.items
        assertEquals(listOf(original.title, edition.title), result.map { it.title })
        assertEquals(listOf(1L, 2L), result.first().homePresentation!!.choices.map { it.animeId })
        assertEquals("first", SourceHomeSourceChoice.episodeTarget(result.first(), 1))
        assertEquals("alternate", SourceHomeSourceChoice.episodeTarget(result.first(), 2))
        assertNull(SourceHomeSourceChoice.episodeTarget(result.last(), 2))
    }

    @Test
    fun `one request per shared id only for the selected category and provider`() {
        val dated = picks.copy(id = "calendar", dateFilter = "date")
        val access = access(provider(1, trending, picks, dated), provider(2, picks))
        val all = requireNotNull(SourceHomeFeatured.create(access, true))
        assertEquals(listOf("trending", "picks"), all.requests(access, emptyMap(), false))
        val selected = access.forProvider("2")
        val onlySecond = requireNotNull(SourceHomeFeatured.create(selected, true))
        assertEquals(listOf("picks"), onlySecond.requests(selected, emptyMap(), false))
        val sections = mapOf(
            "trending" to page(listOf(card(1))),
            "picks" to page(listOf(card(2, source = 2), card(3))),
            "calendar" to page(listOf(card(4))),
        )
        assertTrue(all.requests(selected, sections, false).isEmpty())
        assertTrue(onlySecond.snapshot(access, sections).isEmpty())
        assertTrue(all.snapshot(access.copy(group = access.group!!.copy(id = "elsewhere")), sections).isEmpty())
        val data = onlySecond.collect(onlySecond.snapshot(selected, sections), viewing).data!!
        assertEquals(listOf(2L), data.items.map { it.id })
        assertNull(SourceHomeFeatured.create(access.forProvider("missing"), true))
        assertNull(SourceHomeFeatured.create(access.copy(offline = true), true))
        assertNull(SourceHomeFeatured.create(access.copy(loading = true), true))
        assertNull(SourceHomeFeatured.create(access(provider(1, dated)), true))
    }

    @Test
    fun `a pending or failed section leaves the others usable and only failed sections retry`() {
        val access = access(provider(1, trending, picks, posters))
        val featured = requireNotNull(SourceHomeFeatured.create(access, true))
        val partial = mapOf(picks.id to page(listOf(card(2))), posters.id to page(listOf(card(3))))
        val pending = featured.collect(partial, viewing)
        assertTrue(pending.loading)
        assertEquals(listOf(2L), pending.data!!.items.map { it.id })
        val failure = SectionState<SourceHomePage>(loading = false, error = "temporary")
        val finished = partial + (trending.id to failure)
        val result = featured.collect(finished, viewing)
        assertFalse(result.loading)
        assertEquals("temporary", result.error)
        assertEquals(listOf(2L), result.data!!.items.map { it.id })
        assertEquals(listOf("trending"), featured.requests(access, finished, true))
        val failed = featured.collect(mapOf(trending.id to failure, picks.id to failure), viewing)
        assertNull(failed.data)
        assertEquals("temporary", failed.error)
    }

    @Test
    fun `a three work selection stays three before and after the other shelves load`() {
        val additions = posters.copy(id = "new", role = "additions")
        val access = access(provider(1, picks, posters, additions))
        val declared = mapOf(picks.id to page((1L..3L).map { card(it) }))
        val loaded = declared +
            mapOf(
                posters.id to page((4L..18L).map { card(it) }),
                additions.id to page(listOf(card(5), card(19))),
            )
        for (editorial in listOf(true, false)) {
            val plan = requireNotNull(SourceHomeFeatured.create(access, editorial))
            assertEquals(listOf("picks"), plan.requests(access, emptyMap(), retry = false))
            assertEquals(declared, plan.snapshot(access, loaded))
            for (sections in listOf(declared, loaded)) {
                val result = plan.collect(sections, viewing).data!!
                assertEquals(listOf(1L, 2L, 3L), result.items.map { it.id })
                assertEquals(picks.title, result.title)
            }
        }
    }

    @Test
    fun `an empty declared selection never promotes unrelated works even with personalization on`() {
        val access = access(provider(1, picks, posters))
        val plan = requireNotNull(SourceHomeFeatured.create(access, true))
        val personalized = HomeViewingSignals.fromHistory(
            emptyList(),
            0,
            personalized = true,
            genreWeights = mapOf("preferred" to 10.0),
        )
        val sections = mapOf(
            picks.id to page(emptyList()),
            posters.id to page(listOf(card(1).copy(genre = listOf("preferred")))),
        )
        assertEquals(setOf(picks.id), plan.snapshot(access, sections).keys)
        val result = plan.collect(sections, personalized)
        assertFalse(result.loading)
        assertTrue(result.data!!.items.isEmpty())
        assertTrue(plan.requests(access, sections, retry = true).isEmpty())
    }

    @Test
    fun `fallback requests only one plain poster row and does not replace grouped controls`() {
        val extra = posters.copy(id = "new", role = "additions")
        val ranking = posters.copy(id = "top", layout = "ranking")
        val access = access(provider(1, ranking, posters, extra))
        val featured = requireNotNull(SourceHomeFeatured.create(access, true))
        assertEquals(listOf("posters"), featured.requests(access, emptyMap(), false))
        assertTrue(access.group!!.rows.none(featured::replaces))
        val sections = mapOf(posters.id to page(listOf(card(1))), extra.id to page(listOf(card(2))))
        assertEquals(listOf(1L), featured.collect(sections, viewing).data!!.items.map { it.id })
        val group = SourceHomeSectionGroup("group", "Group", "A")
        val grouped = access(provider(1, picks.copy(group = group), trending.copy(group = group.copy(tab = "B"))))
        val plan = requireNotNull(SourceHomeFeatured.create(grouped, true))
        assertFalse(plan.replaces(grouped.group!!.rows.single()))
    }

    private fun access(vararg sources: SourceHomeSource) = SourceHomeGroupAccess(
        group = SourceHomeGroup("home", "Home", sources.toList()),
        providers = sources.map { SourceHomeAccess(it) },
    )

    private fun provider(id: Long, vararg sections: SourceHomeSection) =
        SourceHomeSource(id, "1", sections.toList(), emptyList(), homeId = "home")

    private fun page(items: List<Anime>) = SectionState(SourceHomePage(items, false), loading = false)

    private fun card(id: Long, source: Long = 1L, target: String? = null): Anime {
        val anime = Anime.create().copy(
            id = id,
            source = source,
            url = "/$id",
            title = "Work $id",
            thumbnailUrl = "https://example.org/$id.jpg",
        )
        if (target == null) return anime
        val presentation = SourceHomePresentation(catalogIds = mapOf("work" to 1L), episodeTarget = target)
        return anime.copy(memo = presentation.attachTo(anime.memo))
    }
}
