package eu.kanade.tachiyomi.ui.discovery.manga

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.discovery.MangaGenreLabels
import eu.kanade.tachiyomi.data.discovery.MangaHomeRegistry
import eu.kanade.tachiyomi.ui.browse.manga.source.browse.BrowseMangaSourceScreen
import eu.kanade.tachiyomi.util.system.LocaleHelper
import it.lorelore.nyanime.presentation.design.components.CenteredActivityIndicator
import tachiyomi.domain.discovery.SourceHomeListing
import tachiyomi.domain.discovery.SourceHomeSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Revalidates the installed sources instead of storing an old snapshot in navigation. */
internal data object MangaHomeBrowseSourcesScreen : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val registry = remember { Injekt.get<MangaHomeRegistry>().observe() }
        val preferences = remember { Injekt.get<BasePreferences>().downloadedOnly() }
        val listing by registry.collectAsStateWithLifecycle(SourceHomeListing())
        val offline by preferences.changes().collectAsStateWithLifecycle(preferences.get())
        Scaffold(
            topBar = {
                AppBar(
                    title = stringResource(R.string.manga_editorial_browse_sources),
                    navigateUp = { navigator.pop() },
                )
            },
        ) { padding ->
            val modifier = Modifier.fillMaxSize().padding(padding)
            when {
                offline -> Text(
                    stringResource(R.string.home_downloaded_manga_hint),
                    Modifier.padding(padding).padding(20.dp),
                )
                listing.loading -> CenteredActivityIndicator(modifier)
                listing.browseSources.isEmpty() -> Text(
                    stringResource(R.string.manga_editorial_sources_empty),
                    Modifier.padding(padding).padding(20.dp),
                )
                else -> LazyColumn(modifier, contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(listing.browseSources, key = { it.id }) { source ->
                        ListItem(
                            headlineContent = { Text(source.name) },
                            supportingContent = { Text(LocaleHelper.getSourceDisplayName(source.language, context)) },
                            trailingContent = { Icon(Icons.AutoMirrored.Outlined.ArrowForward, null) },
                            modifier = Modifier.clickable {
                                navigator.push(BrowseMangaSourceScreen(source.id, ""))
                            },
                        )
                    }
                }
            }
        }
    }
}

internal val MangaHomeState.canBrowse: Boolean
    get() = !initializing && !offline && (selected != null || hasBrowseSources)

internal val MangaHomeState.filterArchiveProviders: List<SourceHomeSource>
    get() = if (canBrowse) activeProviders.filter { it.browseFilters.isNotEmpty() } else emptyList()

internal fun MangaHomeState.archiveDestination(homeId: String, genre: String? = null): Screen? {
    if (!canBrowse) return null
    val searchable = activeProviders.filter { it.search != null }
    if (searchable.size > 1) return MangaHomeSearchScreen(genre, homeId)
    val source = searchable.singleOrNull() ?: selected
        ?: return MangaHomeBrowseSourcesScreen.takeIf { hasBrowseSources && genre == null }
    val filters = if (genre == null) {
        source.search?.selections.orEmpty()
    } else {
        source.categories.firstOrNull {
            MangaGenreLabels.key(it.title) == MangaGenreLabels.key(genre)
        }?.selections ?: return null
    }
    return BrowseMangaSourceScreen(source.id, "", filters)
}
