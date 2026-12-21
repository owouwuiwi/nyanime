package eu.kanade.presentation.discovery

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CinemaHomeLayoutTest {
    @Test
    fun newestResumeCardFollowsAnInsertionOnlyAtTheStartOfAnIdleCarousel() {
        assertTrue(shouldRevealNewestResume(11, 12, 0, 0, false))
        assertFalse(shouldRevealNewestResume(11, 11, 0, 0, false))
        assertFalse(shouldRevealNewestResume(11, 12, 0, 1, false))
        assertFalse(shouldRevealNewestResume(11, 12, 1, 0, false))
        assertFalse(shouldRevealNewestResume(11, 12, 0, 0, true))
        assertFalse(shouldRevealNewestResume(null, 12, 0, 0, false))
        assertFalse(shouldRevealNewestResume(11, null, 0, 0, false))
    }

    @Test
    fun leavingAReplacedHeroDoesNotClearTheNewBackdrop() {
        val backdrop = FeaturedBackdrop()
        val previous = mutableStateOf<Painter?>(null)
        val current = mutableStateOf<Painter?>(null)
        backdrop.visible(previous, true)
        backdrop.visible(current, true)
        backdrop.visible(previous, false)
        assertSame(current, backdrop.current)
        backdrop.visible(current, false)
        assertNull(backdrop.current)
    }

    @Test
    fun portraitPostersRevealTheBeginningOfAnotherTitle() {
        for (dp in listOf(360, 390, 412, 430)) {
            val viewport = dp.dp
            val poster = HomeLayout.cinemaPosterWidth(viewport, 1f)
            val threePostersWithGaps = 16.dp + (poster + 12.dp) * 3
            assertTrue(threePostersWithGaps < viewport)
            assertTrue(threePostersWithGaps + poster > viewport)
        }
    }

    @Test
    fun widerCardsNeverOverflowAtLargeFontScales() {
        for (dp in listOf(120, 280, 320, 360, 420, 800, 1280)) {
            val viewport = dp.dp
            val available = viewport - 32.dp
            for (scale in listOf(.8f, 1f, 1.25f, 1.5f, 2f, 3f)) {
                assertTrue(HomeLayout.cinemaPosterWidth(viewport, scale) in 1.dp..available)
                assertTrue(WatchResumeLayout.landscapeWidth(viewport, scale) in 1.dp..available)
            }
        }
    }

    @Test
    fun singleInterruptedEpisodeKeepsBothInsetsAndTabletCardsStayBounded() {
        assertEquals(320.dp, WatchResumeLayout.width(360.dp, 1))
        assertEquals(380.dp, WatchResumeLayout.width(1200.dp, 1))
        assertEquals(244.dp, WatchResumeLayout.landscapeWidth(1200.dp, 1f))
        assertTrue(HomeLayout.cinemaPosterWidth(360.dp, 1.5f) > HomeLayout.cinemaPosterWidth(360.dp, 1f))
    }
}
