package eu.kanade.tachiyomi.ui.player.utils

import eu.kanade.tachiyomi.ui.player.PlayerViewModel.VideoTrack

internal const val ORIGINAL_AUDIO = "original"

private val originalTrackName = Regex(
    """^\s*(?:original(?:\s+audio)?|audio\s+originale)(?:\s*\([^)]*\))?\s*$""",
    RegexOption.IGNORE_CASE,
)

internal fun preferredShowAudio(
    tracks: List<VideoTrack>,
    choice: String,
    originalByDefault: Boolean,
): VideoTrack? {
    val available = tracks.filter { it.id != -1 }
    if (choice == ORIGINAL_AUDIO || (choice.isEmpty() && originalByDefault)) {
        return available.singleOrNull { originalTrackName.matches(it.name) }
    }
    val code = LanguageTags.normalize(choice) ?: return null
    return available.firstOrNull { it.audioLanguageCode() == code }
}

internal fun VideoTrack.audioLanguageCode(): String? =
    LanguageTags.normalize(language) ?: LanguageTags.normalize(name)

internal fun VideoTrack.rememberedAudioChoice(): String? = when {
    id == -1 -> null
    originalTrackName.matches(name) -> ORIGINAL_AUDIO
    else -> audioLanguageCode()
}
