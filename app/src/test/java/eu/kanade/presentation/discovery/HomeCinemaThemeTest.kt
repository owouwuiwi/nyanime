package eu.kanade.presentation.discovery

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import eu.kanade.presentation.theme.cinemaPanel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HomeCinemaThemeTest {
    @Test
    fun neutralSurfacesAndRedAccentFollowDayAndNightWithoutInheritingTheAppTint() {
        val day = homeCinemaColors(dark = false)
        val night = homeCinemaColors(dark = true)
        assertTrue(day.background.luminance() > .90f && day.onSurface.luminance() < .05f)
        assertTrue(night.background.luminance() < .01f && night.onSurface.luminance() > .9f)
        for (scheme in listOf(day, night)) {
            assertEquals(Color(0xFFE50914), scheme.primary)
            assertEquals(scheme.background, scheme.surface)
            for (surface in listOf(scheme.background, scheme.surfaceContainer, scheme.surfaceContainerHigh)) {
                val channels = listOf(surface.red, surface.green, surface.blue)
                assertTrue(channels.max() - channels.min() <= .035f)
                assertReadable(scheme.onSurface, surface)
                assertReadable(scheme.onSurfaceVariant, surface)
            }
            assertReadable(scheme.onPrimary, scheme.primary)
            assertReadable(scheme.onPrimaryContainer, scheme.primaryContainer)
            assertReadable(scheme.onSecondaryContainer, scheme.secondaryContainer)
        }
    }

    @Test
    fun navigationCardsKeepReadingAndSelectionContrastInBothModes() {
        val light = homeCinemaColors(dark = false)
        val dark = homeCinemaColors(dark = true)
        assertEquals(Color.White, light.cinemaPanel)
        assertEquals(dark.surfaceContainerLow, dark.cinemaPanel)
        for (scheme in listOf(light, dark)) {
            assertReadable(scheme.onSurface, scheme.cinemaPanel)
            assertReadable(scheme.onSurfaceVariant, scheme.cinemaPanel)
            assertReadable(scheme.onPrimaryContainer, scheme.cinemaPanel)
            assertReadable(scheme.surface, scheme.onSurface)
            assertReadable(scheme.onSurface, scheme.surfaceContainer)
        }
    }

    @Test
    fun daylightPillsRemainLegibleOnADarkBackdrop() {
        val day = homeCinemaColors(dark = false)
        val darkest = day.background.copy(alpha = .74f).compositeOver(Color.Black)
        val chip = day.surface.copy(alpha = .14f).compositeOver(darkest)
        assertReadable(day.onSurface.copy(alpha = .9f).compositeOver(chip), chip)
    }

    private fun assertReadable(ink: Color, paper: Color) {
        val high = maxOf(ink.luminance(), paper.luminance())
        val low = minOf(ink.luminance(), paper.luminance())
        assertTrue((high + .05f) / (low + .05f) >= 4.5f, "Low text contrast for $ink on $paper")
    }
}
