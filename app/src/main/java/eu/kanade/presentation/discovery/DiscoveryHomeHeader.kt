package eu.kanade.presentation.discovery

import eu.kanade.presentation.theme.LocalLiquidGlass
import eu.kanade.tachiyomi.util.system.DeviceUtil
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalAbsoluteTonalElevation
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTonalElevationEnabled
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isContainer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.motion.modernMotionEnabled
import eu.kanade.presentation.motion.posterForeground
import eu.kanade.presentation.theme.LocalNyanimeStyle
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.tachiyomi.R
import tachiyomi.domain.discovery.HomeSourceBrandMark
import tachiyomi.domain.discovery.SourceHomeGroup
import androidx.compose.ui.res.stringResource as androidStringResource
import it.lorelore.nyanime.presentation.main.HomeCategory
import it.lorelore.nyanime.presentation.main.HomeContentSwitch

internal val homeCategoryBrandWidth = 88.dp
internal val homeCategoryBrandHeight = 24.dp

@Composable
fun DiscoveryHomeHeader(
    selectedHome: String?,
    onSelect: (String?) -> Unit,
    onBack: (() -> Unit)?,
    onSearch: (() -> Unit)?,
    onRefresh: () -> Unit,
    homes: List<SourceHomeGroup>,
    logo: SourceHomeLogo? = null,
    artworkRefreshKey: Int = 0,
    onUpdates: (() -> Unit)? = null,
    hasUpdates: Boolean = false,
    categoryOrder: String = "",
    onPrioritizeCategory: (HomeCategory) -> Unit = {},
    nativeFallback: Boolean = false,
    categoryChoices: List<HomeCategory>? = null,
    categoryBranding: Map<String?, HomeSourceBrandMark> = emptyMap(),
) {
    if (!LocalNyanimeStyle.current) {
        return eu.kanade.presentation.discovery.legacy.DiscoveryHomeHeader(
            selectedHome,
            onSelect,
            onBack,
            onSearch,
            onRefresh,
            homes,
            logo,
            artworkRefreshKey,
            onUpdates,
            hasUpdates,
            nativeFallback,
            categoryBranding,
        )
    }
    val host = LocalDiscoveryHeaderHost.current
    val fixedHeader = LocalHomeFixedHeader.current
    if (host != null && LocalHomeContentActive.current) {
        SideEffect { host.update(logo, artworkRefreshKey, hasUpdates, onUpdates) }
    }
    val colors = MaterialTheme.colorScheme
    val headerColor = if (fixedHeader) Color.Transparent else colors.background
    val background = if (headerColor == colors.surface && LocalTonalElevationEnabled.current) {
        colors.surfaceColorAtElevation(LocalAbsoluteTonalElevation.current)
    } else {
        headerColor
    }
    val foreground = if (!fixedHeader) Modifier.posterForeground(zIndex = 3f) else Modifier
    CompositionLocalProvider(LocalContentColor provides contentColorFor(headerColor)) {
        Column(
            foreground.background(background)
                .semantics {
                    @Suppress("DEPRECATION")
                    isContainer = true
                }
                .pointerInput(Unit) {}
                .then(if (host == null) Modifier.statusBarsPadding() else Modifier),
        ) {
            if (host == null) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(min = 54.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onBack != null) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.ArrowBack,
                                    androidStringResource(R.string.home_back),
                                )
                            }
                        }
                        SourceHomeWordmark(
                            logo,
                            Modifier.weight(1f).padding(start = 4.dp),
                            refreshKey = artworkRefreshKey,
                        )
                        HomeHeaderActions(onUpdates, hasUpdates)
                    }
                }
            }
            val choices = categoryChoices ?: remember(homes, categoryOrder, nativeFallback) {
                HomeCategories.choices(homes, categoryOrder, nativeFallback)
            }
            val contentActive = LocalHomeContentActive.current
            val useGlass = LocalLiquidGlass.current
            val context = LocalContext.current
            val supportsRefraction = remember(context) {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !DeviceUtil.isLowRamDevice(context)
            }
            val labelWidths = remember(categoryBranding) { categoryBranding.mapValues { homeCategoryBrandWidth } }
            HomeContentSwitch(
                selectedHome = selectedHome,
                choices = choices,
                contentActive = contentActive,
                motionEnabled = modernMotionEnabled() && contentActive,
                refractionEnabled = useGlass && supportsRefraction && LocalView.current.isHardwareAccelerated,
                useGlass = useGlass,
                prioritizeLabel = { androidStringResource(R.string.home_prioritize, it) },
                onSelect = onSelect,
                onPrioritizeCategory = onPrioritizeCategory,
                labelWidths = labelWidths,
                labelContent = { category, color, style ->
                    HomeSourceBrandLabel(
                        brand = categoryBranding[category.id],
                        label = category.title,
                        color = color,
                        style = style,
                        imageHeight = homeCategoryBrandHeight,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                },
            )
        }
    }
}

@Composable
private fun HomeHeaderActions(onUpdates: (() -> Unit)?, hasUpdates: Boolean) {
    val motion = appMotionEnabled()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Crossfade(
                targetState = onUpdates != null && hasUpdates,
                animationSpec = tween(if (motion) 160 else 0),
                label = "homeUpdatesAction",
            ) { visible ->
                if (visible) {
                    IconButton(onClick = { onUpdates?.invoke() }) {
                        Icon(
                            Icons.Outlined.Adjust,
                            contentDescription = androidStringResource(R.string.home_updates),
                        )
                    }
                }
            }
        }
        eu.kanade.tachiyomi.ui.watch.WatchTogetherButton()
        it.lorelore.nyanime.notifications.NotificationAccessWarningButton()
    }
}

@PreviewLightDark
@Preview(widthDp = 320, fontScale = 1.5f)
@Composable
private fun NyanimeHomeHeaderPreview() {
    TachiyomiPreviewTheme {
        DiscoveryHomeHeader(
            null,
            {},
            null,
            {},
            {},
            homes = listOf(SourceHomeGroup("cartoons", "Cartoni", emptyList())),
        )
    }
}
