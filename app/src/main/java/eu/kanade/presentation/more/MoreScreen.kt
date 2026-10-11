// Modified for Nyanime.
package eu.kanade.presentation.more

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.GetApp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VideoSettings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.vectorResource
import eu.kanade.domain.ui.model.NavStyle
import eu.kanade.presentation.more.settings.widget.SwitchPreferenceWidget
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.common.Constants
import eu.kanade.tachiyomi.ui.browse.BrowseTab
import eu.kanade.tachiyomi.ui.more.DownloadQueueState
import eu.kanade.tachiyomi.ui.more.ReadyAppUpdateSurface
import eu.kanade.tachiyomi.ui.watch.rememberRoomText
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import androidx.compose.ui.res.pluralStringResource as androidPluralStringResource
import androidx.compose.ui.res.stringResource as androidStringResource

internal class MoreActions(
    val openTab: (Tab) -> Unit,
    val openDownloads: () -> Unit,
    val openCategories: () -> Unit,
    val openStats: () -> Unit,
    val openDataAndStorage: () -> Unit,
    val openPlayerSettings: () -> Unit,
    val openSettings: () -> Unit,
    val openAbout: () -> Unit,
)

@Composable
internal fun MoreScreen(
    downloadQueue: @Composable () -> DownloadQueueState,
    downloadedOnly: Boolean,
    onDownloadedOnlyChange: (Boolean) -> Unit,
    incognitoMode: Boolean,
    onIncognitoModeChange: (Boolean) -> Unit,
    navStyle: NavStyle,
    actions: MoreActions,
) {
    val text = rememberRoomText()
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val shortcuts = (listOf(BrowseTab) + navStyle.overflowTabs).distinct()

    Scaffold { contentPadding ->
        ScrollbarLazyColumn(
            modifier = Modifier.padding(contentPadding),
            contentPadding = PaddingValues(bottom = eu.kanade.tachiyomi.ui.home.LocalFloatingNavigationInset.current),
        ) {
            item {
                LogoHeader()
            }
            item(key = "ready-app-update") {
                ReadyAppUpdateSurface(allowDismiss = false)
            }
            item {
                TextPreferenceWidget(
                    title = text(R.string.room_more_title),
                    subtitle = text(R.string.room_more_hint),
                    icon = Icons.Outlined.PeopleOutline,
                    onPreferenceClick = {
                        context.startActivity(
                            android.content.Intent(
                                context,
                                eu.kanade.tachiyomi.ui.watch.WatchTogetherActivity::class.java,
                            ),
                        )
                    },
                )
            }

            item(key = "addon-actions") { eu.kanade.tachiyomi.ui.addon.AddonMoreActions() }

            item { HorizontalDivider() }

            item {
                SwitchPreferenceWidget(
                    title = stringResource(MR.strings.label_downloaded_only),
                    subtitle = stringResource(MR.strings.downloaded_only_summary),
                    icon = Icons.Outlined.CloudOff,
                    checked = downloadedOnly,
                    onCheckedChanged = onDownloadedOnlyChange,
                )
            }
            item {
                SwitchPreferenceWidget(
                    title = stringResource(MR.strings.pref_incognito_mode),
                    subtitle = stringResource(AYMR.strings.pref_incognito_mode_summary),
                    icon = ImageVector.vectorResource(R.drawable.ic_glasses_24dp),
                    checked = incognitoMode,
                    onCheckedChanged = onIncognitoModeChange,
                )
            }

            shortcuts.forEach { tab ->
                item(key = "more-tab-${tab.key}") {
                    TextPreferenceWidget(
                        title = tab.options.title,
                        icon = navStyle.overflowIcon(tab),
                        onPreferenceClick = { actions.openTab(tab) },
                    )
                }
            }

            item {
                val downloadQueueState = downloadQueue()
                val phase = when (downloadQueueState.phase) {
                    DownloadQueueState.Phase.Idle, DownloadQueueState.Phase.Queued -> null
                    DownloadQueueState.Phase.Paused -> stringResource(MR.strings.paused)
                    DownloadQueueState.Phase.Waiting -> androidStringResource(R.string.download_hub_waiting)
                    DownloadQueueState.Phase.Downloading -> androidStringResource(R.string.download_hub_in_progress)
                }
                TextPreferenceWidget(
                    title = androidStringResource(R.string.download_hub_title),
                    subtitle = if (downloadQueueState.pending > 0) {
                        val queued = androidPluralStringResource(
                            R.plurals.download_hub_count,
                            downloadQueueState.pending,
                            downloadQueueState.pending,
                        )
                        if (phase == null) queued else androidStringResource(R.string.download_hub_status_count, phase, queued)
                    } else {
                        null
                    },
                    icon = Icons.Outlined.GetApp,
                    onPreferenceClick = actions.openDownloads,
                )
            }
            item {
                TextPreferenceWidget(
                    title = stringResource(AYMR.strings.general_categories),
                    icon = Icons.AutoMirrored.Outlined.Label,
                    onPreferenceClick = actions.openCategories,
                )
            }
            item {
                TextPreferenceWidget(
                    title = stringResource(MR.strings.label_stats),
                    icon = Icons.Outlined.QueryStats,
                    onPreferenceClick = actions.openStats,
                )
            }
            item {
                TextPreferenceWidget(
                    title = stringResource(MR.strings.label_data_storage),
                    icon = Icons.Outlined.Storage,
                    onPreferenceClick = actions.openDataAndStorage,
                )
            }

            item { HorizontalDivider() }

            item {
                TextPreferenceWidget(
                    title = stringResource(MR.strings.label_settings),
                    icon = Icons.Outlined.Settings,
                    onPreferenceClick = actions.openSettings,
                )
            }
            item {
                TextPreferenceWidget(
                    title = stringResource(AYMR.strings.label_player_settings),
                    icon = Icons.Outlined.VideoSettings,
                    onPreferenceClick = actions.openPlayerSettings,
                )
            }
            item {
                TextPreferenceWidget(
                    title = stringResource(MR.strings.pref_category_about),
                    icon = Icons.Outlined.Info,
                    onPreferenceClick = actions.openAbout,
                )
            }
            item {
                TextPreferenceWidget(
                    title = stringResource(MR.strings.label_help),
                    icon = Icons.AutoMirrored.Outlined.HelpOutline,
                    onPreferenceClick = { uriHandler.openUri(Constants.URL_HELP) },
                )
            }
        }
    }
}
