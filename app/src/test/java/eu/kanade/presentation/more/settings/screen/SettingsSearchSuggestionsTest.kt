package eu.kanade.presentation.more.settings.screen

import it.lorelore.nyanime.settings.meaning.relatedSettingIndices
import it.lorelore.nyanime.settings.meaning.shouldSuggestSettings
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.sqrt

class SettingsSearchSuggestionsTest {
    private val catalog = SettingsSearchIndex(
        listOf(
            "backup-and-restore-actions" to "Backup e ripristino",
            "watch-and-read-history" to "Cronologia",
            "__APP_STATE_incognito_mode" to "Modalità incognito",
            "reader-scroll" to "Sensibilità per nascondere il menu allo scorrimento",
            "delete-chapters" to "Elimina capitoli",
        ),
        title = { it.second },
        details = { "" },
        rowId = { "pref:${it.first}:0" },
    )

    @Test
    fun `a matching intent or keyword never starts a second suggestion list`() {
        listOf(
            "voglio salvare la libreria",
            "nascondere quello che guardo",
            "I want to save my library",
            "Hide what I watch",
            "Cronologia",
            "Backup",
        ).forEach { query ->
            val results = catalog.search(query)
            assertTrue(results.isNotEmpty(), query)
            assertFalse(shouldSuggestSettings(query, hasDocuments = true, hasMatches = results.isNotEmpty()), query)
        }
    }

    @Test
    fun `a meaningful unmatched query still uses the installed model`() {
        val query = "cambia il colore dei menu"
        val results = catalog.search(query)
        assertTrue(results.isEmpty())
        assertTrue(shouldSuggestSettings(query, hasDocuments = true, hasMatches = results.isNotEmpty()))
        assertFalse(shouldSuggestSettings(query, hasDocuments = false, hasMatches = false))
        assertFalse(shouldSuggestSettings(" ? ... ", hasDocuments = true, hasMatches = false))
        assertFalse(shouldSuggestSettings("a b c", hasDocuments = true, hasMatches = false))
    }

    private val query = floatArrayOf(1f, 0f)
    private fun vector(similarity: Float) = floatArrayOf(similarity, sqrt(1f - similarity * similarity))

    @Test
    fun `two close results at most with stable tie order`() {
        val close = listOf(vector(0.69f), vector(0.72f), vector(0.74f), vector(0.72f), vector(0.51f))
        assertArrayEquals(intArrayOf(2, 1), relatedSettingIndices(query, close))
        assertArrayEquals(intArrayOf(1), relatedSettingIndices(query, listOf(vector(0.60f), vector(0.70f))))
    }

    @Test
    fun `weak or invalid candidates cannot fill empty slots`() {
        val invalid = listOf(vector(0.47f), floatArrayOf(1f), floatArrayOf(Float.POSITIVE_INFINITY, 0f))
        assertArrayEquals(intArrayOf(), relatedSettingIndices(query, invalid))
        assertArrayEquals(intArrayOf(3), relatedSettingIndices(query, invalid + listOf(vector(0.73f))))
    }
}
