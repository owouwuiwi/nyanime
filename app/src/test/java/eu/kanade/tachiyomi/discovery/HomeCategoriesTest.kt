package eu.kanade.tachiyomi.discovery

import eu.kanade.presentation.discovery.HomeCategories
import it.lorelore.nyanime.presentation.main.categoryPages
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.discovery.SourceHomeGroup

class HomeCategoriesTest {
    private val homes = listOf(
        SourceHomeGroup("video", "Video", emptyList()),
        SourceHomeGroup("reading", "Lettura", emptyList()),
        SourceHomeGroup("films", "Film", emptyList()),
    )

    @Test fun orderSurvivesMissingCategoryAndCyclesInVisibleOrder() {
        val initial = HomeCategories.choices(homes, "[]", nativeFallback = true)
        val saved = HomeCategories.moveFirst("[]", initial.first { it.id == "reading" })
        val visible = HomeCategories.choices(homes, saved, nativeFallback = true)
        assertEquals(listOf("reading", null, "films", "video"), visible.map { it.id })
        assertEquals(null, HomeCategories.next("reading", visible))
        assertEquals("films", HomeCategories.next(null, visible))
        assertEquals("reading", HomeCategories.next("video", visible))
        assertEquals("reading", HomeCategories.choices(homes.filterNot { it.id == "films" }, saved).first().id)
        assertEquals("reading", HomeCategories.choices(homes, saved).first().id)
    }

    @Test fun fiveCategoriesWithFourCompactMarksFitOnEvenANarrowPhone() {
        val widths = listOf(48f, 64f, 48f, 48f, 48f)
        assertEquals(listOf(widths.indices.toList()), categoryPages(widths, availableWidth = 288f, gap = 8f))
    }

    @Test fun oversizedCategoryListsContinueHorizontallyWithoutLosingCategories() {
        val widths = List(9) { 80f }
        val pages = categoryPages(widths, availableWidth = 288f, gap = 12f)
        assertEquals(listOf(listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8)), pages)
        assertEquals(listOf(listOf(0), listOf(1)), categoryPages(listOf(320f, 80f), 288f, 12f))
    }

    @Test fun noSourcesHaveNoCategoriesEvenWhenAnOldFallbackSelectionWasSaved() {
        assertTrue(HomeCategories.choices(emptyList(), "[\"default\"]").isEmpty())
        assertEquals(listOf(null), HomeCategories.choices(emptyList(), "", nativeFallback = true).map { it.id })
    }

    @Test fun declaredCategoriesDoNotAdvertiseAnUnavailableNativeFallback() {
        assertEquals(setOf("video", "reading", "films"), HomeCategories.choices(homes, "").map { it.id }.toSet())
    }
}
