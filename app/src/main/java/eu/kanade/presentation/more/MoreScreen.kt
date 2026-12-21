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
import androidx.compose.material.icons.outlined.Tune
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
import eu.kanade.presentation.theme.LocalNyanimeStyle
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
    val openInterests: () -> Unit,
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
    val modern = LocalNyanimeStyle.current

    Scaffold { contentPadding ->
        ScrollbarLazyColumn(
            modifier = Modifier.padding(contentPadding),
            contentPadding = PaddingValues(bottom = eu.kanade.tachiyomi.ui.home.LocalFloatingNavigationInset.current),
        ) {
            item(key = "more-header") { MoreHeader(actions.openSettings) }
            item(key = "ready-app-update") { ReadyAppUpdateSurface(allowDismiss = false) }
            item(key = "more-shortcuts") {
                val links = shortcuts.map { tab ->
                    MoreLink(tab.options.title, navStyle.overflowIcon(tab), { actions.openTab(tab) })
                }
                MoreShortcuts(links)
            }
            item(key = "more-personal") {
                MoreLinks(
                    listOf(
                        MoreLink(
                            androidStringResource(R.string.interests_title),
                            Icons.Outlined.Tune,
                            actions.openInterests,
                            androidStringResource(R.string.interests_subtitle),
                        ),
                        MoreLink(
                            text(R.string.room_more_title),
                            Icons.Outlined.PeopleOutline,
                            {
                                context.startActivity(
                                    android.content.Intent(
                                        context,
                                        eu.kanade.tachiyomi.ui.watch.WatchTogetherActivity::class.java,
                                    ),
                                )
                            },
                            text(R.string.room_more_hint),
                        ),
                    ),
                )
            }
            item(key = "addon-actions") { eu.kanade.tachiyomi.ui.addon.AddonMoreActions() }
            item(key = "more-modes") {
                if (!modern) HorizontalDivider()
                MoreGroup {
                    SwitchPreferenceWidget(
                        title = stringResource(MR.strings.label_downloaded_only),
                        subtitle = stringResource(MR.strings.downloaded_only_summary),
                        icon = Icons.Outlined.CloudOff,
                        checked = downloadedOnly,
                        onCheckedChanged = onDownloadedOnlyChange,
                    )
                    SwitchPreferenceWidget(
                        title = stringResource(MR.strings.pref_incognito_mode),
                        subtitle = stringResource(AYMR.strings.pref_incognito_mode_summary),
                        icon = ImageVector.vectorResource(R.drawable.ic_glasses_24dp),
                        checked = incognitoMode,
                        onCheckedChanged = onIncognitoModeChange,
                    )
                }
            }
            item(key = "media-settings") {
                MoreLinks(
                    title = androidStringResource(R.string.settings_group_collection),
                    items = listOf(
                        MoreLink(
                            androidStringResource(R.string.download_hub_title),
                            Icons.Outlined.GetApp,
                            actions.openDownloads,
                            downloadSubtitle(downloadQueue()),
                        ),
                        MoreLink(
                            stringResource(AYMR.strings.general_categories),
                            Icons.AutoMirrored.Outlined.Label,
                            actions.openCategories,
                        ),
                        MoreLink(stringResource(MR.strings.label_stats), Icons.Outlined.QueryStats, actions.openStats),
                        MoreLink(
                            stringResource(MR.strings.label_data_storage),
                            Icons.Outlined.Storage,
                            actions.openDataAndStorage,
                        ),
                    ),
                )
            }
            item(key = "system-settings") {
                MoreLinks(
                    title = androidStringResource(R.string.settings_group_system),
                    items = listOfNotNull(
                        if (!modern) {
                            MoreLink(
                                stringResource(MR.strings.label_settings),
                                Icons.Outlined.Settings,
                                actions.openSettings,
                            )
                        } else {
                            null
                        },
                        MoreLink(
                            stringResource(AYMR.strings.label_player_settings),
                            Icons.Outlined.VideoSettings,
                            actions.openPlayerSettings,
                        ),
                        MoreLink(
                            stringResource(MR.strings.pref_category_about),
                            Icons.Outlined.Info,
                            actions.openAbout,
                        ),
                        MoreLink(
                            stringResource(MR.strings.label_help),
                            Icons.AutoMirrored.Outlined.HelpOutline,
                            { uriHandler.openUri(Constants.URL_HELP) },
                        ),
                    ),
                )
            }
        }
    }
}

@Composable
private fun downloadSubtitle(queue: DownloadQueueState): String? {
    if (queue.pending <= 0) return null
    val phase = when (queue.phase) {
        DownloadQueueState.Phase.Idle, DownloadQueueState.Phase.Queued -> null
        DownloadQueueState.Phase.Paused -> stringResource(MR.strings.paused)
        DownloadQueueState.Phase.Waiting -> androidStringResource(R.string.download_hub_waiting)
        DownloadQueueState.Phase.Downloading -> androidStringResource(R.string.download_hub_in_progress)
    }
    val queued = androidPluralStringResource(R.plurals.download_hub_count, queue.pending, queue.pending)
    return if (phase == null) queued else androidStringResource(R.string.download_hub_status_count, phase, queued)
}
