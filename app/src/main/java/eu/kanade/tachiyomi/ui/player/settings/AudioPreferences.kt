// Modified for Nyanime.
package eu.kanade.tachiyomi.ui.player.settings

import dev.icerock.moko.resources.StringResource
import okio.ByteString.Companion.encodeUtf8
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum
import tachiyomi.i18n.aniyomi.AYMR

class AudioPreferences(
    private val preferenceStore: PreferenceStore,
) {
    fun headphoneCinema() = preferenceStore.getBoolean("player_headphone_cinema", false)

    fun preferredAudioLanguages() = preferenceStore.getString("pref_audio_lang", "")
    fun preferOriginalAudio() = preferenceStore.getBoolean("pref_player_prefer_original_audio", false)

    fun showAudioLanguage(anime: Anime) = preferenceStore.getString(
        "pref_player_show_audio_" + "${anime.source}:${anime.url}".encodeUtf8().sha256().hex(),
        "",
    )
    fun enablePitchCorrection() = preferenceStore.getBoolean("pref_audio_pitch_correction", true)
    fun audioChannels() = preferenceStore.getEnum("pref_audio_config", AudioChannels.AutoSafe)
    fun volumeBoostCap() = preferenceStore.getInt("pref_audio_volume_boost_cap", 100)

    // Non-preferences

    fun audioDelay() = preferenceStore.getInt("pref_audio_delay", 0)
}

internal suspend fun GetAnime.audioPreferenceEntry(anime: Anime): Anime =
    anime.parentId?.let { await(it) }?.takeIf { it.source == anime.source && it.url.isNotBlank() } ?: anime

enum class AudioChannels(val titleRes: StringResource, val property: String, val value: String) {
    Auto(AYMR.strings.pref_player_audio_channels_auto, "audio-channels", "auto"),
    AutoSafe(AYMR.strings.pref_player_audio_channels_auto_safe, "audio-channels", "auto-safe"),
    Mono(AYMR.strings.pref_player_audio_channels_mono, "audio-channels", "mono"),
    Stereo(AYMR.strings.pref_player_audio_channels_stereo, "audio-channels", "stereo"),
    ReverseStereo(AYMR.strings.pref_player_audio_channels_reverse_stereo, "af", "pan=[stereo|c0=c1|c1=c0]"),
}
