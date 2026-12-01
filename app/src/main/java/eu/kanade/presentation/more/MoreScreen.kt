// Modified for Nyanime.
package eu.kanade.presentation.more

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GetApp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VideoSettings
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.model.NavStyle
import eu.kanade.presentation.theme.NyanimeMark
import eu.kanade.presentation.theme.LocalDarkTheme
import eu.kanade.presentation.util.Tab
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.presentation.util.formatEpisodeNumber
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.common.Constants
import eu.kanade.tachiyomi.ui.addon.AddonMoreActions
import eu.kanade.tachiyomi.ui.browse.BrowseTab
import eu.kanade.tachiyomi.ui.history.HistoriesTab
import eu.kanade.tachiyomi.ui.home.LocalFloatingNavigationInset
import eu.kanade.tachiyomi.ui.more.DownloadQueueState
import eu.kanade.tachiyomi.ui.more.MoreRecentActivity
import eu.kanade.tachiyomi.ui.more.ReadyAppUpdateSurface
import eu.kanade.tachiyomi.ui.watch.WatchTogetherActivity
import eu.kanade.tachiyomi.ui.watch.rememberRoomText
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import androidx.compose.ui.res.pluralStringResource as androidPluralStringResource
import androidx.compose.ui.res.stringResource as androidStringResource

private val TwoPanelWidth = 720.dp
private val MaxContentWidth = 1060.dp
private val SectionShape = RoundedCornerShape(24.dp)

internal class MoreActions(
    val openEntry: (MoreRecentActivity) -> Unit,
    val openTab: (Tab) -> Unit,
    val openDownloads: () -> Unit,
    val openCategories: () -> Unit,
    val openStats: () -> Unit,
    val openDataAndStorage: () -> Unit,
    val openPlayerSettings: () -> Unit,
    val openSettings: () -> Unit,
    val openAbout: () -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MoreScreen(
    recentActivity: @Composable () -> MoreRecentActivity?,
    downloadQueue: @Composable () -> DownloadQueueState,
    downloadedOnly: Boolean,
    onDownloadedOnlyChange: (Boolean) -> Unit,
    incognitoMode: Boolean,
    onIncognitoModeChange: (Boolean) -> Unit,
    navStyle: NavStyle,
    actions: MoreActions,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val roomText = rememberRoomText()
    val dockInset = LocalFloatingNavigationInset.current

    val density = LocalDensity.current
    val windowWidth = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    val wide = windowWidth >= TwoPanelWidth && density.fontScale <= 1.3f
    val inlineActivityActions = windowWidth >= 350.dp && density.fontScale <= 1.15f
    val horizontalTools = windowWidth >= 360.dp && density.fontScale <= 1.1f
    val baseColor = MaterialTheme.colorScheme.background
    val dark = LocalDarkTheme.current
    val ambientColor = if (dark) Color(0xFF3B1826) else Color(0xFFFFE9CF)
    val extraTabs = navStyle.overflowTabs.filterNot { it == BrowseTab || it == HistoriesTab }
    // Keep the cover and shortcuts ready when they briefly leave the scroll viewport.
    val cacheWindow = remember { LazyLayoutCacheWindow(ahead = 72.dp, behind = 600.dp) }
    val listState = rememberLazyListState(cacheWindow = cacheWindow)

    Scaffold { contentPadding ->
        Box(
            Modifier.fillMaxSize().padding(contentPadding).drawWithCache {
                val atmosphere = Brush.radialGradient(
                    0f to ambientColor,
                    .72f to baseColor,
                    1f to baseColor,
                    center = Offset(size.width * .76f, 0f),
                    radius = size.width * 1.46f,
                )
                onDrawBehind { drawRect(atmosphere, size = Size(size.width, minOf(size.height, size.width * 1.3f))) }
            },
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier.widthIn(max = MaxContentWidth).fillMaxWidth(),
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 14.dp,
                    end = 16.dp,
                    bottom = dockInset + 20.dp,
                ),
            ) {
                item(key = "more-title") {
                    Row(
                        Modifier.padding(bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        NyanimeMark(Modifier.size(24.dp))
                        Text(
                            stringResource(MR.strings.label_more),
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                }
                item(key = "more-ready-update") {
                    ReadyAppUpdateSurface(allowDismiss = false)
                }
                item(key = "more-activity") {
                    if (wide) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            MoreActivityCard(recentActivity(), actions, inlineActivityActions, Modifier.weight(3f))
                            MoreQuickActions(downloadQueue, actions, horizontal = false, modifier = Modifier.weight(2f))
                        }
                    } else {
                        MoreActivityCard(
                            recentActivity(),
                            actions,
                            inlineActivityActions,
                            Modifier.padding(bottom = 12.dp),
                        )
                    }
                }
                if (!wide) {
                    item(key = "more-actions") {
                        MoreQuickActions(downloadQueue, actions, horizontal = horizontalTools)
                    }
                }
                moreHeading("more-modes", R.string.more_modes)
                moreGroupRow("more-offline", GroupPosition.First) {
                    MoreModeRow(
                        title = stringResource(MR.strings.label_downloaded_only),
                        subtitle = stringResource(MR.strings.downloaded_only_summary),
                        icon = Icons.Outlined.CloudOff,
                        checked = downloadedOnly,
                        onCheckedChange = onDownloadedOnlyChange,
                    )
                }
                moreGroupRow("more-incognito", GroupPosition.Last) {
                    MoreModeRow(
                        title = stringResource(MR.strings.pref_incognito_mode),
                        subtitle = stringResource(AYMR.strings.pref_incognito_mode_summary),
                        icon = Icons.Outlined.VisibilityOff,
                        checked = incognitoMode,
                        onCheckedChange = onIncognitoModeChange,
                    )
                }

                moreHeading("more-management", R.string.more_management)
                moreGroupRow("more-categories", GroupPosition.First) {
                    MoreRow(
                        stringResource(AYMR.strings.general_categories),
                        Icons.AutoMirrored.Outlined.Label,
                        actions.openCategories,
                    )
                }
                moreGroupRow("more-storage", if (extraTabs.isEmpty()) GroupPosition.Last else GroupPosition.Middle) {
                    MoreRow(stringResource(MR.strings.label_data_storage), Icons.Outlined.Storage, actions.openDataAndStorage)
                }
                extraTabs.forEachIndexed { index, tab ->
                    moreGroupRow("more-tab-${tab.key}", if (index == extraTabs.lastIndex) GroupPosition.Last else GroupPosition.Middle) {
                        MoreRow(tab.options.title, navStyle.overflowIcon(tab), { actions.openTab(tab) })
                    }
                }

                item(key = "more-rooms-and-addons") {
                    Column(Modifier.padding(top = 14.dp).moreGlassPanel(SectionShape)) {
                        MoreRow(
                            roomText(R.string.room_more_title),
                            Icons.Outlined.PeopleOutline,
                            { context.startActivity(Intent(context, WatchTogetherActivity::class.java)) },
                            roomText(R.string.room_more_hint),
                        )
                        AddonMoreActions()
                    }
                }

                moreHeading("more-support", R.string.more_support)
                moreGroupRow("more-player", GroupPosition.First) {
                    MoreRow(stringResource(AYMR.strings.label_player_settings), Icons.Outlined.VideoSettings, actions.openPlayerSettings)
                }
                moreGroupRow("more-about") {
                    MoreRow(stringResource(MR.strings.pref_category_about), Icons.Outlined.Info, actions.openAbout)
                }
                moreGroupRow("more-help", GroupPosition.Last) {
                    MoreRow(
                        stringResource(MR.strings.label_help),
                        Icons.AutoMirrored.Outlined.HelpOutline,
                        { uriHandler.openUri(Constants.URL_HELP) },
                    )
                }
            }
        }
    }
}

private enum class GroupPosition { First, Middle, Last }

private val FirstRowShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
private val LastRowShape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)

private fun LazyListScope.moreHeading(key: String, title: Int) {
    item(key = key, contentType = "more-heading") {
        Text(
            androidStringResource(title),
            Modifier.padding(start = 4.dp, top = 16.dp, bottom = 7.dp).semantics { heading() },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

private fun LazyListScope.moreGroupRow(
    key: String,
    position: GroupPosition = GroupPosition.Middle,
    content: @Composable () -> Unit,
) {
    item(key = key, contentType = "more-group-row") {
        val shape = when (position) {
            GroupPosition.First -> FirstRowShape
            GroupPosition.Middle -> null
            GroupPosition.Last -> LastRowShape
        }
        val panel = if (shape == null) {
            Modifier.background(morePanelTint())
        } else {
            Modifier.moreGlassPanel(shape)
        }
        Column(panel) {
            if (position != GroupPosition.First) MoreDivider()
            content()
        }
    }
}

@Composable
private fun MoreQuickActions(
    downloadQueue: @Composable () -> DownloadQueueState,
    actions: MoreActions,
    horizontal: Boolean,
    modifier: Modifier = Modifier,
) {
    val downloadLabel = androidStringResource(R.string.download_hub_title)
    val storeLabel = androidStringResource(R.string.store_title)
    val settingsLabel = stringResource(MR.strings.label_settings)
    val status = downloadQueue().description()
    val openStore = { actions.openTab(BrowseTab) }
    MoreQuickGlassPanel(modifier.fillMaxWidth(), SectionShape) {
        if (horizontal) {
            Column {
                Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    MoreShortcut(downloadLabel, Icons.Outlined.GetApp, actions.openDownloads, Modifier.weight(1f))
                    MoreShortcut(storeLabel, Icons.Outlined.Explore, openStore, Modifier.weight(1f))
                    MoreShortcut(settingsLabel, Icons.Outlined.Settings, actions.openSettings, Modifier.weight(1f))
                }
                if (status != null) {
                    Text(
                        status,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            Column {
                MoreRow(downloadLabel, Icons.Outlined.GetApp, actions.openDownloads, status)
                MoreDivider()
                MoreRow(storeLabel, Icons.Outlined.Explore, openStore)
                MoreDivider()
                MoreRow(settingsLabel, Icons.Outlined.Settings, actions.openSettings)
            }
        }
    }
}

@Composable
private fun MoreShortcut(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    Column(
        modifier.height(84.dp)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        MoreIconWell(icon, emphasized = pressed || focused)
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DownloadQueueState.description(): String? {
    if (pending == 0) return null
    val count = androidPluralStringResource(R.plurals.download_hub_count, pending, pending)
    val status = when (phase) {
        DownloadQueueState.Phase.Idle, DownloadQueueState.Phase.Queued -> return count
        DownloadQueueState.Phase.Paused -> stringResource(MR.strings.paused)
        DownloadQueueState.Phase.Waiting -> androidStringResource(R.string.download_hub_waiting)
        DownloadQueueState.Phase.Downloading -> androidStringResource(R.string.download_hub_in_progress)
    }
    return androidStringResource(R.string.download_hub_status_count, status, count)
}

@Composable
private fun MoreRow(title: String, icon: ImageVector, onClick: () -> Unit, subtitle: String? = null) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    Row(
        Modifier.fillMaxWidth()
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .heightIn(min = 57.dp).padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MoreIconWell(icon, emphasized = pressed || focused)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun MoreDivider() {
    HorizontalDivider(Modifier.padding(start = 60.dp, end = 14.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .46f))
}
