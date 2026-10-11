package eu.kanade.tachiyomi.ui.discovery

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.presentation.discovery.EditorialHomeAction
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.Navigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.entries.QuickLibraryAdd
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.discovery.CatalogAnime
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Owned by the page: a save must survive closing the full-screen browser or swiping to the next work. */
@Composable
internal fun rememberFeaturedLibraryActions(active: Boolean): FeaturedLibraryActions {
    val scope = rememberCoroutineScope()
    val navigator = LocalNavigator.currentOrThrow
    val enabled = rememberUpdatedState(active)
    return remember(navigator, scope) { FeaturedLibraryActions(navigator, scope, enabled) }
}

internal class FeaturedLibraryActions(
    private val navigator: Navigator,
    private val scope: CoroutineScope,
    private val active: State<Boolean>,
) {
    private val add by lazy { QuickLibraryAdd() }
    private var saving by mutableStateOf(false)

    @Composable
    fun anime(id: Long, favorite: Boolean): EditorialHomeAction = action(Kind.VIDEO, id, favorite)

    @Composable
    fun manga(manga: Manga): EditorialHomeAction = action(Kind.READING, manga.id, manga.favorite)

    @Composable
    fun catalog(item: CatalogAnime): EditorialHomeAction = button(saved = false) {
        // A catalogue work may have several local versions. Let the existing resolver ask when ambiguous.
        navigator.push(CatalogDetailScreen(item.id.value, item.id.provider, addToLibraryOnOpen = true))
    }

    @Composable
    private fun action(kind: Kind, id: Long, favorite: Boolean): EditorialHomeAction = key(kind, id) {
        val changes = remember(kind, id) {
            flow {
                when (kind) {
                    Kind.VIDEO -> emitAll(Injekt.get<GetAnime>().subscribe(id).map { it.favorite })
                    Kind.READING -> emitAll(Injekt.get<GetManga>().subscribe(id).map { it.favorite })
                }
            }.distinctUntilChanged().catch { error ->
                if (error is CancellationException) throw error
                logcat(LogPriority.WARN, error)
            }.flowOn(Dispatchers.IO)
        }
        val saved by changes.collectAsStateWithLifecycle(initialValue = favorite)
        button(saved) {
            if (saved) {
                details(kind, id, addOnOpen = false)
            } else {
                save(kind, id)
            }
        }
    }

    @Composable
    private fun button(saved: Boolean, onClick: () -> Unit) = EditorialHomeAction(
        label = stringResource(if (saved) R.string.home_featured_saved else R.string.home_featured_library),
        icon = if (saved) Icons.Filled.Check else Icons.Filled.Add,
        enabled = active.value && !saving,
        keepPreviewOpen = !saved,
        onClick = { if (active.value && !saving) onClick() },
    )

    private fun save(kind: Kind, id: Long) {
        val origin = navigator.lastItem
        saving = true
        scope.launch {
            try {
                val complete = withContext(Dispatchers.IO) {
                    when (kind) {
                        Kind.VIDEO -> add.anime(id)
                        Kind.READING -> add.manga(id)
                    }
                }
                if (!complete && active.value && navigator.lastItem == origin) {
                    details(kind, id, addOnOpen = true)
                }
            } finally {
                saving = false
            }
        }
    }

    private fun details(kind: Kind, id: Long, addOnOpen: Boolean) {
        when (kind) {
            Kind.VIDEO -> navigator.push(AnimeScreen(id, fromSource = true, addToLibraryOnOpen = addOnOpen))
            Kind.READING -> navigator.push(MangaScreen(id, fromSource = true, addToLibraryOnOpen = addOnOpen))
        }
    }

    private enum class Kind { VIDEO, READING }
}
