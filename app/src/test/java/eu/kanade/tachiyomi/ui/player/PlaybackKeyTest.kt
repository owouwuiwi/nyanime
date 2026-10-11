package eu.kanade.tachiyomi.ui.player

import android.view.KeyEvent
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlaybackKeyTest {
    @Test
    fun backRemainsAnAndroidNavigationEvent() {
        assertFalse(forwardPlaybackKey(KeyEvent.KEYCODE_BACK) { error("Back reached MPV") })
    }

    @Test
    fun passthroughRespectsThePlayerResponseAndUserBindings() {
        assertFalse(forwardPlaybackKey(KeyEvent.KEYCODE_UNKNOWN) { false })
        assertTrue(forwardPlaybackKey(KeyEvent.KEYCODE_ESCAPE) { true })
    }
}
