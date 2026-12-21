// Modified for Nyanime.
package eu.kanade.presentation.more.settings.screen

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ChromeReaderMode
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GetApp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VideoSettings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import eu.kanade.presentation.more.settings.screen.about.AboutScreen
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.setting.PlayerSettingsScreen
import it.lorelore.nyanime.settings.SettingsDestination
import it.lorelore.nyanime.settings.SettingsDirectory
import it.lorelore.nyanime.settings.meaning.SettingsMeaningSearchScreen
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

object SettingsMainScreen : Screen() {
    @Composable
    override fun Content() {
        Content(twoPane = false)
    }

    @Composable
    fun Content(twoPane: Boolean) {
        SettingsDirectory(
            title = stringResource(MR.strings.label_settings),
            items = remember { destinations },
            twoPane = twoPane,
            search = { SettingsSearchScreen() },
        )
    }

    internal val destinations = listOfNotNull(
        SettingsDestination(
            group = R.string.settings_group_experience,
            titleRes = MR.strings.pref_category_appearance,
            icon = Icons.Outlined.Palette,
            screen = SettingsAppearanceScreen,
        ),
        SettingsDestination(
            group = R.string.settings_group_experience,
            titleRes = MR.strings.settings_meaning_title,
            icon = Icons.Outlined.Search,
            screen = SettingsMeaningSearchScreen,
        ),
        if (BuildConfig.UPDATER_ENABLED) {
            SettingsDestination(
                group = R.string.settings_group_experience,
                titleRes = AYMR.strings.pref_app_updates,
                icon = Icons.Outlined.SystemUpdate,
                screen = SettingsAppUpdatesScreen,
            )
        } else {
            null
        },
        SettingsDestination(
            group = R.string.settings_group_experience,
            titleRes = AYMR.strings.pref_release_notifications,
            icon = Icons.Outlined.NotificationsActive,
            screen = SettingsReleaseNotificationsScreen,
        ),
        SettingsDestination(
            group = R.string.settings_group_collection,
            titleRes = MR.strings.pref_category_library,
            icon = Icons.Outlined.CollectionsBookmark,
            screen = SettingsLibraryScreen,
        ),
        SettingsDestination(
            group = R.string.settings_group_collection,
            titleRes = MR.strings.pref_category_reader,
            icon = Icons.AutoMirrored.Outlined.ChromeReaderMode,
            screen = SettingsReaderScreen,
        ),
        SettingsDestination(
            group = R.string.settings_group_collection,
            titleRes = AYMR.strings.label_player_settings,
            icon = Icons.Outlined.VideoSettings,
            screen = PlayerSettingsScreen(mainSettings = true),
        ),
        SettingsDestination(
            group = R.string.settings_group_collection,
            titleRes = MR.strings.pref_category_downloads,
            icon = Icons.Outlined.GetApp,
            screen = SettingsDownloadScreen,
        ),
        SettingsDestination(
            group = R.string.settings_group_collection,
            titleRes = MR.strings.pref_category_tracking,
            icon = Icons.Outlined.Sync,
            screen = SettingsTrackingScreen,
        ),
        SettingsDestination(
            group = R.string.settings_group_collection,
            titleRes = MR.strings.browse,
            icon = Icons.Outlined.Explore,
            screen = SettingsBrowseScreen,
        ),
        SettingsDestination(
            group = R.string.settings_group_system,
            titleRes = MR.strings.label_data_storage,
            icon = Icons.Outlined.Storage,
            screen = SettingsDataScreen,
        ),
        SettingsDestination(
            group = R.string.settings_group_system,
            titleRes = MR.strings.pref_category_security,
            icon = Icons.Outlined.Security,
            screen = SettingsSecurityScreen,
        ),
        SettingsDestination(
            group = R.string.settings_group_system,
            titleRes = MR.strings.pref_category_advanced,
            icon = Icons.Outlined.Code,
            screen = SettingsAdvancedScreen,
        ),
        SettingsDestination(
            group = R.string.settings_group_system,
            titleRes = MR.strings.pref_category_about,
            icon = Icons.Outlined.Info,
            screen = AboutScreen,
        ),
    )
}
