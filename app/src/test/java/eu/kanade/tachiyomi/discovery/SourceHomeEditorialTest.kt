package eu.kanade.tachiyomi.discovery

import eu.kanade.tachiyomi.ui.discovery.EDITORIAL_RANKING_PERIODS_ROW
import eu.kanade.tachiyomi.ui.discovery.editorialEpisodeTarget
import eu.kanade.tachiyomi.ui.discovery.editorialRank
import eu.kanade.tachiyomi.ui.discovery.groupEditorialRankingPeriods
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import tachiyomi.domain.discovery.SourceHomeChoice
import tachiyomi.domain.discovery.SourceHomeGroup
import tachiyomi.domain.discovery.SourceHomePresentation
import tachiyomi.domain.discovery.SourceHomeSectionGroup
import tachiyomi.domain.entries.anime.model.Anime

class SourceHomeEditorialTest {
    @Test
    fun onlyADeclaredRankOrAnUnambiguousListPositionCanBeShown() {
        assertEquals(37, editorialRank(37, singleFeed = false, index = 3))
        assertEquals(4, editorialRank(null, singleFeed = true, index = 3))
        assertNull(editorialRank(null, singleFeed = false, index = 3))
        assertNull(editorialRank(-1, singleFeed = false, index = 3))
    }

    @Test
    fun combinesStandardUngroupedPeriodsWithoutChangingDeclaredTabs() {
        val month = standalone("top-month")
        val day = standalone("top-day")
        val week = standalone("top-week")
        val explicit = SourceHomeGroup.Row(
            "group:library",
            "Library picks",
            listOf(
                SourceHomeGroup.Section(
                    "top-all",
                    "Most watched",
                    layout = "ranking",
                    group = SourceHomeSectionGroup("library", "Library picks", "All"),
                ),
            ),
        )

        val grouped = groupEditorialRankingPeriods(listOf(month, explicit, day, week), "Rankings")

        assertEquals(listOf(EDITORIAL_RANKING_PERIODS_ROW, explicit.id), grouped.map { it.id })
        assertEquals(
            listOf(day.sections.single(), week.sections.single(), month.sections.single()),
            grouped.first().sections,
        )
        assertEquals(explicit, grouped.last())
        assertEquals("top-week", grouped.first().selected("top-week").id)
    }

    @Test
    fun doesNotCreatePeriodPickerForOnePeriodOrForUnrelatedCharts() {
        val inputs = listOf(standalone("top-day"), standalone("top-rated"))

        assertEquals(inputs, groupEditorialRankingPeriods(inputs, "Rankings"))
    }

    @Test
    fun releaseActionUsesOnlyTheDisplayedEditionsEpisode() {
        val displayed = Anime.create().copy(id = 1, source = 10, title = "Series")
        val other = SourceHomeChoice(2, 20, "Series", "/other/episode-22")
        val firstWithoutEpisode = SourceHomeChoice(1, 10, "Series")
        val presentation = SourceHomePresentation(choices = listOf(firstWithoutEpisode, other))
        val missing = displayed.copy(memo = presentation.attachTo(displayed.memo))

        assertNull(missing.editorialEpisodeTarget())

        val firstWithEpisode = firstWithoutEpisode.copy(episodeTarget = "/series/episode-21")
        val withEpisode = presentation.copy(choices = listOf(firstWithEpisode, other))
        val card = displayed.copy(memo = withEpisode.attachTo(displayed.memo))

        assertEquals("/series/episode-21", card.editorialEpisodeTarget())
    }

    private fun standalone(id: String) = SourceHomeGroup.Row(
        "section:$id",
        id,
        listOf(SourceHomeGroup.Section(id, id, layout = "ranking")),
    )
}
