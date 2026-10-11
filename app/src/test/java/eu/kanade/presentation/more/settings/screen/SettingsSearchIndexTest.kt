package eu.kanade.presentation.more.settings.screen

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SettingsSearchIndexTest {
    private data class Row(val title: String, val details: String)

    private val video = Row("Qualità video", "Lettore › Riproduzione • Solo con Wi-Fi")
    private val appearance = Row("Luminosità", "Aspetto › Modalità scura")
    private val index = SettingsSearchIndex(listOf(video, appearance), Row::title, Row::details)

    @Test
    fun `words may match across titles breadcrumbs and summaries in any order`() {
        assertEquals(listOf(video), index.search("  WI fi   QUALITA lettore  "))
        assertEquals(listOf(appearance), index.search("modalita\u0300 luminosita SCURA"))
        assertTrue(index.search("lettore scura").isEmpty())
    }

    @Test
    fun `exact matches precede title matches then related labels`() {
        val exact = Row("Video", "Display")
        val related = Row("Colore", "Video")
        val ranked = SettingsSearchIndex(listOf(related, video, exact), Row::title, Row::details)
        assertEquals(listOf(exact, video, related), ranked.search("ViDeO"))
    }

    @Test
    fun `all matching rows remain reachable even with identical labels`() {
        val rows = List(25) { Row("Audio", "Lettore") }
        val all = SettingsSearchIndex(rows, Row::title, Row::details)
        assertEquals(rows, all.search("audio"))
        assertTrue(all.search("...").isEmpty())
        assertTrue(all.search("  ").isEmpty())
    }
}
