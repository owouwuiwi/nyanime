package eu.kanade.tachiyomi.ui.player.utils

import eu.kanade.tachiyomi.ui.player.PlayerViewModel.VideoTrack
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ShowAudioLanguageTest {
    private val original = VideoTrack(1, "Original audio (Japanese)", "jpn")
    private val dubbed = VideoTrack(2, "English dub", "en-US")
    private val off = VideoTrack(-1, "Off", null)

    @Test
    fun savesManualLanguageAndKeepsExplicitPreferenceAheadOfOriginalDefault() {
        assertEquals("en", dubbed.rememberedAudioChoice())
        assertEquals(dubbed, preferredShowAudio(listOf(original, dubbed, off), "en", originalByDefault = true))
        assertNull(off.rememberedAudioChoice())
    }

    @Test
    fun matchesOnlyUnambiguousExplicitOriginalTrack() {
        assertEquals(original, preferredShowAudio(listOf(original, dubbed), "", originalByDefault = true))
        assertEquals(ORIGINAL_AUDIO, original.rememberedAudioChoice())
        assertNull(preferredShowAudio(listOf(dubbed), ORIGINAL_AUDIO, originalByDefault = true))
        assertNull(preferredShowAudio(listOf(original, original.copy(id = 3)), ORIGINAL_AUDIO, originalByDefault = true))
    }
}
