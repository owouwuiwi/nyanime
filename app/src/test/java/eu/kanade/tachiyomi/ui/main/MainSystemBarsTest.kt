package eu.kanade.tachiyomi.ui.main

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import eu.kanade.presentation.discovery.homeCinemaColors
import eu.kanade.tachiyomi.ui.base.activity.prefersDarkSystemIcons
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MainSystemBarsTest {
    private val bars = MainSystemBars()
    private val cinema = homeCinemaColors(dark = true).background
    private val cinemaLight = homeCinemaColors(dark = false).background

    @Test
    fun systemIconsMatchTheCinemaAndBannerBackgrounds() {
        assertFalse(cinema.prefersDarkSystemIcons())
        assertTrue(cinemaLight.prefersDarkSystemIcons())
        assertFalse(Color(0xFFC43F00).prefersDarkSystemIcons())
        assertTrue(Color(0xFFFF3C21).prefersDarkSystemIcons())
        assertFalse(Color(0xFF875500).prefersDarkSystemIcons())
        assertTrue(Color(0xFFFFC878).prefersDarkSystemIcons())
        assertFalse(Color(0xFF393632).prefersDarkSystemIcons())
        assertTrue(Color(0xFFF5F5F5).prefersDarkSystemIcons())
    }

    @Test
    fun systemIconsMaintainContrastAcrossEveryGrayLevel() {
        for (shade in 0..255) {
            val surface = Color(shade, shade, shade)
            val icons = if (surface.prefersDarkSystemIcons()) Color.Black else Color.White
            val lighter = maxOf(icons.luminance(), surface.luminance())
            val darker = minOf(icons.luminance(), surface.luminance())
            assertTrue((lighter + 0.05f) / (darker + 0.05f) >= 4.5f, "Low contrast on $surface")
        }
    }

    @Test
    fun switchingCinemaToDaylightReplacesBothBarsEvenIfTheOldPageDisposesLate() {
        val previous = bars.attach(cinema)
        val release = bars.attach(cinemaLight)
        previous()
        assertEquals(MainSystemBars.Colors(cinemaLight, cinemaLight), resolve())
        release()
        assertEquals(MainSystemBars.Colors(Color.White, Color.White), resolve())
    }

    @Test
    fun bannersAndNavigationScrimsOwnOnlyTheBarTheyCover() {
        bars.attach(cinema)
        assertEquals(MainSystemBars.Colors(Color.Red, cinema), resolve(banner = Color.Red))
        assertEquals(MainSystemBars.Colors(cinema, Color.White), resolve(scrim = Color.White))
        assertEquals(MainSystemBars.Colors(Color.Red, Color.White), resolve(Color.Red, Color.White))
        assertEquals(MainSystemBars.Colors(cinema, cinema), resolve())
    }

    @Test
    fun expandingTheMiniPlayerCoversCinemaUntilItIsMinimizedAgain() {
        bars.attach(cinema)
        val page = bars.attach(Color.White, overlay = true)
        assertEquals(MainSystemBars.Colors(Color.White, Color.White), resolve(Color.Red, Color.Gray))
        page()
        assertEquals(MainSystemBars.Colors(cinema, cinema), resolve())
        assertEquals(MainSystemBars.Colors(Color.Red, Color.Gray), resolve(Color.Red, Color.Gray))
    }

    @Test
    fun fullscreenRotationAndDestinationChangesKeepTheTopLayerInControl() {
        val page = bars.attach(Color.White, overlay = true)
        val fullscreen = bars.attach(Color.Black, overlay = true)
        page()
        bars.attach(cinema)
        assertEquals(MainSystemBars.Colors(Color.Black, Color.Black), resolve())
        assertEquals(MainSystemBars.Colors(Color.White, Color.White), resolve(intro = true))
        fullscreen()
        assertEquals(MainSystemBars.Colors(cinema, cinema), resolve())
    }

    @Test
    fun introTemporarilyCoversHomeAndBanners() {
        bars.attach(cinema)
        assertEquals(MainSystemBars.Colors(Color.White, Color.White), resolve(Color.Red, Color.Gray, true))
        assertEquals(MainSystemBars.Colors(cinema, cinema), resolve())
    }

    @Test
    fun lateDisposalOfAnIdenticalScreenDoesNotClearTheNewSurface() {
        val previous = bars.attach(cinema)
        val current = bars.attach(cinema)
        previous()
        assertEquals(MainSystemBars.Colors(cinema, cinema), resolve())
        current()
        assertEquals(MainSystemBars.Colors(Color.White, Color.White), resolve())
    }

    @Test
    fun leavingHomeUsesTheCurrentThemeEvenIfItChangedWhileHomeWasOpen() {
        val release = bars.attach(cinema)
        assertEquals(MainSystemBars.Colors(cinema, cinema), resolve())
        release()
        assertEquals(
            MainSystemBars.Colors(Color.Black, Color.Black),
            bars.colors(Color.Black, null, null, false),
        )
    }

    private fun resolve(banner: Color? = null, scrim: Color? = null, intro: Boolean = false) =
        bars.colors(Color.White, banner, scrim, intro)
}
