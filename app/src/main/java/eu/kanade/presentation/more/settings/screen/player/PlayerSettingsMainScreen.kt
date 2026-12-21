// Modified for Nyanime.
package eu.kanade.presentation.more.settings.screen.player

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import eu.kanade.presentation.more.settings.screen.SettingsSearchScreen
import eu.kanade.presentation.more.settings.screen.player.custombutton.PlayerSettingsCustomButtonScreen
import eu.kanade.presentation.more.settings.screen.player.editor.PlayerSettingsEditorScreen
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import it.lorelore.nyanime.settings.SettingsDestination
import it.lorelore.nyanime.settings.SettingsDirectory
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.icons.CustomIcons
import tachiyomi.presentation.core.icons.Magnet

class PlayerSettingsMainScreen(private val mainSettings: Boolean) : Screen() {
    @Composable
    override fun Content() {
        Content(twoPane = false)
    }

    @Composable
    fun Content(twoPane: Boolean) {
        SettingsDirectory(
            title = stringResource(if (mainSettings) AYMR.strings.label_player else AYMR.strings.label_player_settings),
            items = remember { destinations },
            twoPane = twoPane,
            search = { SettingsSearchScreen(isPlayer = true) },
        )
    }

    companion object {
        internal val destinations = listOf(
            SettingsDestination(
                group = R.string.settings_group_controls,
                titleRes = AYMR.strings.attention_title,
                icon = Icons.Outlined.PlayCircleOutline,
                screen = it.lorelore.nyanime.attention.AttentionSettingsScreen(),
            ),
            SettingsDestination(
                group = R.string.settings_group_controls,
                titleRes = AYMR.strings.pref_player_internal,
                icon = Icons.Outlined.PlayCircleOutline,
                screen = PlayerSettingsPlayerScreen,
            ),
            SettingsDestination(
                group = R.string.settings_group_controls,
                titleRes = AYMR.strings.pref_player_gestures,
                icon = Icons.Outlined.Gesture,
                screen = PlayerSettingsGesturesScreen,
            ),
            SettingsDestination(
                group = R.string.settings_group_playback,
                titleRes = AYMR.strings.pref_player_decoder,
                icon = Icons.Outlined.Memory,
                screen = PlayerSettingsDecoderScreen,
            ),
            SettingsDestination(
                group = R.string.settings_group_playback,
                titleRes = AYMR.strings.pref_player_subtitle,
                icon = Icons.Outlined.Subtitles,
                screen = PlayerSettingsSubtitleScreen,
            ),
            SettingsDestination(
                group = R.string.settings_group_playback,
                titleRes = AYMR.strings.pref_player_audio,
                icon = Icons.Outlined.Audiotrack,
                screen = PlayerSettingsAudioScreen,
            ),
            SettingsDestination(
                group = R.string.settings_group_expert,
                titleRes = AYMR.strings.pref_player_custom_button,
                icon = Icons.Outlined.Terminal,
                screen = PlayerSettingsCustomButtonScreen,
            ),
            SettingsDestination(
                group = R.string.settings_group_expert,
                titleRes = AYMR.strings.pref_player_editor,
                icon = Icons.Outlined.EditNote,
                screen = PlayerSettingsEditorScreen,
            ),
            SettingsDestination(
                group = R.string.settings_group_expert,
                titleRes = AYMR.strings.pref_player_torrents,
                icon = CustomIcons.Magnet,
                screen = PlayerSettingsTorrentScreen,
            ),
            SettingsDestination(
                group = R.string.settings_group_expert,
                titleRes = AYMR.strings.pref_player_advanced,
                icon = Icons.Outlined.Code,
                screen = PlayerSettingsAdvancedScreen,
            ),
        )
    }
}
