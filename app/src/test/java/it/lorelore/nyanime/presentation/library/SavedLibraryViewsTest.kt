package it.lorelore.nyanime.presentation.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.TriState
import tachiyomi.domain.category.model.Category

class SavedLibraryViewsTest {
    @Test
    fun `native view preserves filter polarity and order`() {
        val saved = SavedLibraryView(
            "Anime in corso",
            LibraryViewSettings(
                quickFilter = LibraryQuickFilter.CONTINUE,
                order = "LAST_SEEN,DESCENDING",
                filters = mapOf(
                    LibraryViewFilter.STARTED to TriState.ENABLED_IS,
                    LibraryViewFilter.COMPLETED to TriState.ENABLED_NOT,
                ),
                trackers = mapOf(2 to TriState.ENABLED_IS),
            ),
        )

        assertEquals(listOf(saved), SavedLibraryViews.decode(SavedLibraryViews.save(emptySet(), saved)))
    }

    @Test
    fun `removing a mixed view preserves other views and unrecognized records`() {
        val removed = SavedLibraryView(
            "Manga da recuperare",
            LibraryViewSettings(
                LibraryQuickFilter.CONTINUE,
                UnifiedLibraryOrder.MOST_UNVIEWED.name,
                LibraryViewCollection("manga", listOf("Da recuperare")),
            ),
        )
        val remaining = SavedLibraryView(
            "Novità",
            LibraryViewSettings(LibraryQuickFilter.NEWS, UnifiedLibraryOrder.TITLE.name),
        )
        val original = SavedLibraryViews.save(SavedLibraryViews.save(setOf("unrecognized"), remaining), removed)

        val after = SavedLibraryViews.remove(original, removed)

        assertEquals(listOf(remaining), SavedLibraryViews.decode(after))
        assertEquals(2, after.size)
    }

    @Test
    fun `renaming keeps settings while updating replaces them under the same name`() {
        val settings = LibraryViewSettings(LibraryQuickFilter.CONTINUE, UnifiedLibraryOrder.TITLE.name)
        val original = SavedLibraryView("In corso", settings)
        val renamed = original.copy(name = "Da continuare")
        val updated = renamed.copy(settings = settings.copy(order = UnifiedLibraryOrder.MOST_UNVIEWED.name))
        val records = SavedLibraryViews.save(setOf("unrecognized"), original)

        val afterRename = SavedLibraryViews.replace(records, original, renamed)
        assertEquals(listOf(renamed), SavedLibraryViews.decode(afterRename))
        val afterUpdate = SavedLibraryViews.replace(afterRename, renamed, updated)
        assertEquals(SavedLibraryViews.save(setOf("unrecognized"), updated), afterUpdate)
        assertEquals(afterUpdate, SavedLibraryViews.replace(afterUpdate, renamed, original))
    }

    @Test
    fun `rename rejects case insensitive collisions without dropping either view`() {
        val settings = LibraryViewSettings(LibraryQuickFilter.CONTINUE, UnifiedLibraryOrder.TITLE.name)
        val first = SavedLibraryView("In corso", settings)
        val second = first.copy(name = "Novità")
        val records = SavedLibraryViews.save(SavedLibraryViews.save(emptySet(), first), second)

        assertEquals(records, SavedLibraryViews.replace(records, first, first.copy(name = "novità")))
        val renamed = first.copy(name = "In Corso")
        assertEquals(
            listOf(renamed, second),
            SavedLibraryViews.decode(SavedLibraryViews.replace(records, first, renamed)),
        )
    }

    @Test
    fun `category paths survive database ID changes and distinguish equal child names`() {
        val original = listOf(category(1, "Seguiti"), category(2, "Azioni", parent = 1))
        val restored = listOf(
            category(6, "Seguiti"),
            category(7, "Azioni", parent = 6),
            category(8, "Archiviati"),
            category(9, "Azioni", parent = 8),
        )
        val reference = collectionReferences("anime", original).getValue("anime:2")

        assertEquals(
            "anime:7",
            collectionReferences("anime", restored).entries.single { it.value == reference }.key,
        )
    }

    private fun category(id: Long, name: String, parent: Long? = null) =
        Category(id, name, order = id, flags = 0, hidden = false, parentId = parent)
}
