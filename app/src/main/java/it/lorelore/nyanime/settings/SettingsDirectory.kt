package it.lorelore.nyanime.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.screen.SettingsSearchTarget
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.Screen
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.theme.cinemaPanel
import eu.kanade.presentation.util.LocalBackPress
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import androidx.compose.ui.res.stringResource as androidStringResource

internal data class SettingsDestination(
    @StringRes val group: Int,
    val titleRes: StringResource,
    val icon: ImageVector,
    val screen: Screen,
)

/** Only the directory owns navigation. The same row can also represent a search suggestion. */
@Composable
internal fun SettingsDirectory(
    title: String,
    items: List<SettingsDestination>,
    twoPane: Boolean,
    search: () -> Screen,
) {
    val cinema = LocalCinemaGlass.current
    val colors = MaterialTheme.colorScheme
    val navigator = LocalNavigator.currentOrThrow
    val back = checkNotNull(LocalBackPress.current)
    val selectedIndex = if (twoPane) {
        // Search replaces itself with its result, leaving the previously open pane below it.
        val destination = navigator.items
            .map { (it as? SettingsSearchTarget)?.destination ?: it }
            .lastOrNull { route -> items.any { it.screen::class == route::class } }
        items.indexOfFirst { it.screen.javaClass == destination?.javaClass }
    } else {
        -1
    }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex.coerceAtLeast(0))
    LaunchedEffect(selectedIndex) {
        if (selectedIndex >= 0 && state.layoutInfo.visibleItemsInfo.none { it.index == selectedIndex }) {
            state.scrollToItem(selectedIndex)
        }
    }

    Scaffold(
        topBarScrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(),
        topBar = { behavior ->
            AppBar(
                title = title,
                navigateUp = back::invoke,
                scrollBehavior = behavior,
                actions = {
                    IconButton(onClick = { navigator.push(search()) }) {
                        Icon(Icons.Outlined.Search, stringResource(MR.strings.action_search))
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { padding ->
        LazyColumn(state = state, contentPadding = padding) {
            itemsIndexed(
                items = items,
                key = { _, item -> item.screen.javaClass.name },
                contentType = { _, item -> item.group },
            ) { index, item ->
                val first = items.getOrNull(index - 1)?.group != item.group
                val last = items.getOrNull(index + 1)?.group != item.group
                Column(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = if (twoPane) 12.dp else 16.dp)
                        .padding(bottom = if (index == items.lastIndex) 24.dp else 0.dp),
                ) {
                    if (first) {
                        Text(
                            androidStringResource(item.group),
                            Modifier.padding(horizontal = if (cinema) 0.dp else 12.dp)
                                .padding(top = 18.dp, bottom = 8.dp).semantics { heading() },
                            style = if (cinema) {
                                MaterialTheme.typography.titleLarge
                            } else {
                                MaterialTheme.typography.titleSmall
                            },
                            color = if (cinema) colors.onSurface else colors.onSurfaceVariant,
                            fontWeight = if (cinema) FontWeight.ExtraBold else null,
                        )
                    }
                    val top = if (first) 20.dp else 0.dp
                    val bottom = if (last) 20.dp else 0.dp
                    val shape = RoundedCornerShape(top, top, bottom, bottom)
                    Surface(
                        modifier = if (cinema) {
                            // Draw the outer rim only, keeping each lazy row independently addressable.
                            Modifier.background(colors.onSurface.copy(alpha = .085f), shape)
                                .padding(1.dp, if (first) 1.dp else 0.dp, 1.dp, if (last) 1.dp else 0.dp)
                        } else {
                            Modifier
                        },
                        shape = shape,
                        color = when {
                            index == selectedIndex -> colors.primaryContainer
                            cinema -> colors.cinemaPanel
                            else -> colors.surfaceContainer
                        },
                    ) {
                        Column {
                            SettingsSectionRow(
                                title = stringResource(item.titleRes),
                                icon = item.icon,
                                isSelected = if (twoPane) index == selectedIndex else null,
                                onClick = {
                                    if (!twoPane) {
                                        navigator.push(item.screen)
                                    } else if (index != selectedIndex || navigator.canPop) {
                                        navigator.replaceAll(item.screen)
                                    }
                                },
                            )
                            if (!last) {
                                HorizontalDivider(
                                    Modifier.padding(start = 62.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
