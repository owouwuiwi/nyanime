package eu.kanade.tachiyomi.discovery

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.data.discovery.SavedSourceSearch
import eu.kanade.tachiyomi.data.discovery.restoreSearch
import eu.kanade.tachiyomi.data.discovery.snapshotForSearch
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SavedSourceSearchTest {
    @Test
    fun `anime replay restores query exact mode and nested filters`() {
        val group = object : AnimeFilter.Group<AnimeFilter<*>>(
            "Topics", listOf(object : AnimeFilter.TriState("Mystery", 2) {}),
        ) {}
        val sort = object : AnimeFilter.Sort("Sort", arrayOf("Title", "Date"), AnimeFilter.Sort.Selection(1, false)) {}
        val search = SavedSourceSearch("Recent", "A title", true, AnimeFilterList(group, sort).snapshotForSearch())
        val decoded = Json.decodeFromString<SavedSourceSearch>(Json.encodeToString(search))
        val topic = object : AnimeFilter.TriState("Mystery") {}
        val targetGroup = object : AnimeFilter.Group<AnimeFilter<*>>("Topics", listOf(topic)) {}
        val targetSort = object : AnimeFilter.Sort("Sort", arrayOf("Title", "Date")) {}

        assertEquals(search, decoded)
        assertTrue(AnimeFilterList(targetGroup, targetSort).restoreSearch(decoded.filters))
        assertEquals(2, topic.state)
        assertEquals(AnimeFilter.Sort.Selection(1, false), targetSort.state)
    }

    @Test
    fun `manga replay checks choices before changing any filter`() {
        val savedFilters = FilterList(
            object : Filter.Text("Title", "A title") {},
            object : Filter.Select<String>("Type", arrayOf("Any", "Manga", "Other"), 1) {},
        ).snapshotForSearch()
        val title = object : Filter.Text("Title") {}
        val type = object : Filter.Select<String>("Type", arrayOf("Any", "Other", "Manga")) {}

        assertFalse(FilterList(title, type).restoreSearch(savedFilters))
        assertEquals("", title.state)
        assertEquals(0, type.state)
    }

    @Test
    fun `a malformed recorded value leaves all current filters unchanged`() {
        val title = object : Filter.Text("Title") {}
        val checkbox = object : Filter.CheckBox("Available") {}
        val filters = FilterList(title, checkbox)
        val saved = filters.snapshotForSearch()

        assertFalse(filters.restoreSearch(listOf(saved[0].copy(state = "New title"), saved[1].copy(state = "other"))))
        assertEquals("", title.state)
        assertFalse(checkbox.state)
    }
}
