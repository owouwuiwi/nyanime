package eu.kanade.tachiyomi.ui.player.session

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlaybackVideoGeometryTest {
    @Test
    fun pipCanUseObservedHeightBeforeAspectAndRespectRotationInEitherOrder() {
        val geometry = PlaybackVideoGeometry()
        geometry.height(720)
        assertTrue(geometry.hasVideo)
        assertNull(geometry.aspect)
        geometry.rotation(90)
        geometry.aspect(16.0 / 9.0)
        assertEquals(9.0 / 16.0, geometry.aspect)
        geometry.rotation(-90)
        assertEquals(9.0 / 16.0, geometry.aspect)
        geometry.rotation(180)
        assertEquals(16.0 / 9.0, geometry.aspect)
        geometry.reset()
        assertFalse(geometry.hasVideo)
        assertNull(geometry.aspect)
    }

    @Test
    fun malformedAndMissingDimensionsCannotEnablePip() {
        val geometry = PlaybackVideoGeometry()
        geometry.height(-1)
        assertFalse(geometry.hasVideo)
        listOf(Double.NaN, Double.POSITIVE_INFINITY, -1.0, 0.0, 1_000.0).forEach {
            geometry.aspect(it)
            assertNull(geometry.aspect)
        }
    }
}
