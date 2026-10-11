package eu.kanade.presentation.entries.anime.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.audioPreferenceEntry
import eu.kanade.tachiyomi.ui.player.utils.LanguageTags
import eu.kanade.tachiyomi.ui.player.utils.ORIGINAL_AUDIO
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.model.Anime
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
internal fun ShowAudioLanguageDialog(anime: Anime, onDismiss: () -> Unit) {
    val preferences = remember { Injekt.get<AudioPreferences>() }
    val getAnime = remember { Injekt.get<GetAnime>() }
    val show by produceState<Anime?>(null, anime.id, anime.parentId) {
        value = getAnime.audioPreferenceEntry(anime)
    }
    val pref = show?.let(preferences::showAudioLanguage)
    val current = pref?.get().orEmpty()
    val languages = remember(current) {
        (LanguageTags.COMMON_AUDIO_LANGUAGES + listOfNotNull(LanguageTags.normalize(current)))
            .distinct().sortedBy { LanguageTags.displayName(it) }
    }
    val options = listOf(
        "" to stringResource(R.string.player_show_audio_use_default),
        ORIGINAL_AUDIO to stringResource(R.string.player_show_audio_original),
    ) + languages.map { it to LanguageTags.displayName(it) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.player_show_audio_language)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 320.dp).selectableGroup()) {
                items(options, key = { it.first }) { (code, label) ->
                    ListItem(
                        headlineContent = { Text(label) },
                        leadingContent = { RadioButton(selected = code == current, onClick = null) },
                        modifier = Modifier.fillMaxWidth().selectable(
                            selected = code == current,
                            enabled = pref != null,
                            role = Role.RadioButton,
                            onClick = {
                                if (code.isEmpty()) pref?.delete() else pref?.set(code)
                                onDismiss()
                            },
                        ),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}
