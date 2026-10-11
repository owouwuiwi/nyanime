package eu.kanade.tachiyomi.ui.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ReaderSurfaceTest {
    @Test
    fun explicitPaperColorIsIndependentOfTheApplicationTheme() {
        for (night in listOf(false, true)) {
            assertEquals(ReaderSurface.WHITE, ReaderSurface.forTheme(0, night))
            assertEquals(ReaderSurface.BLACK, ReaderSurface.forTheme(1, night))
            assertEquals(ReaderSurface.GRAY, ReaderSurface.forTheme(2, night))
            assertEquals(ReaderSurface.BLACK, ReaderSurface.forTheme(-1, night))
        }
        assertEquals(ReaderSurface.WHITE, ReaderSurface.forTheme(3, false))
        assertEquals(ReaderSurface.GRAY, ReaderSurface.forTheme(3, true))
    }

    @Test
    fun systemIconsStayReadableOnTheBrightestAndDarkestPageEdges() {
        for (surface in ReaderSurface.entries) {
            val icon = if (surface.darkIcons) Color.Black else Color.White
            for (page in listOf(Color.Black, Color.White)) {
                val background = surface.protection.compositeOver(page).luminance()
                val light = maxOf(icon.luminance(), background)
                val dark = minOf(icon.luminance(), background)
                assertTrue((light + 0.05f) / (dark + 0.05f) >= 4.5f, "$surface over $page")
            }
        }
    }
}
