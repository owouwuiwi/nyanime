package eu.kanade.tachiyomi.ui.main

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StartupIntroTimelineTest {
    @Test
    fun entranceMatchesTheWebsite() {
        assertEquals(0f, IntroFrame(40).shield)
        assertEquals(0f, IntroFrame(80).outline)
        assertEquals(0f, IntroFrame(120).haloAlpha)
        assertEquals(0f, IntroFrame(180).firstLine)
        assertEquals(0f, IntroFrame(420).secondLine)
        assertEquals(0f, IntroFrame(480).check)
        assertEquals(0f, IntroFrame(620).gradient)
        assertEquals(0f, IntroFrame(720).rule)
        assertEquals(0f, IntroFrame(840).subtitle)
        assertEquals(1f, IntroFrame(760).outline)
        assertEquals(1f, IntroFrame(860).check)
        assertEquals(1f, IntroFrame(1100).secondLine)
        assertEquals(1f, IntroFrame(1970).gradient)
        assertEquals(1f, IntroFrame(3500).stageAlpha)
    }

    @Test
    fun earlyTapAndNormalExitHaveTheSameChoreography() {
        for (start in listOf(100L, 2200L, 3500L)) {
            fun at(delta: Long) = IntroFrame(start + delta, start)
            assertTrue(at(279).capturesInput)
            assertFalse(at(280).capturesInput)
            assertEquals(1f, at(280).curtainAlpha)
            assertEquals(0f, at(500).stageAlpha)
            assertEquals(1f, at(560).rise)
            assertEquals(0f, at(560).haloAlpha)
            assertEquals(0f, at(1060).curtainAlpha)
            assertFalse(at(1159).finished)
            assertTrue(at(1160).finished)
        }
        assertFalse(IntroFrame(4659).finished)
        assertTrue(IntroFrame(4660).finished)
    }
}
