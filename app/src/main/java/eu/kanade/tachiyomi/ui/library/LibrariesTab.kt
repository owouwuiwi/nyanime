package eu.kanade.tachiyomi.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalFocusManager
import eu.kanade.presentation.components.MediaGlassSelector
import eu.kanade.presentation.motion.ModernMotion
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.motion.blockInactiveContent
import eu.kanade.presentation.navigation.TabOptions
import eu.kanade.presentation.navigation.rememberScreenModel
import eu.kanade.presentation.theme.LocalNyanimeStyle
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryScreenModel
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryTab
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryScreenModel
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryTab
import it.lorelore.nyanime.presentation.main.LibraryLabels
import it.lorelore.nyanime.presentation.main.LibraryMedium
import it.lorelore.nyanime.presentation.main.MainLibraryLayout
import kotlinx.coroutines.flow.MutableStateFlow
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.api.get
import eu.kanade.presentation.util.Tab as AppTab

/** One personal collection destination; discovery belongs to Home. */
data object LibrariesTab : AppTab {
    private val selectedMedium = MutableStateFlow(LibraryMedium.All)

    fun showAll() {
        selectedMedium.value = LibraryMedium.All
    }

    fun showAnime() {
        selectedMedium.value = LibraryMedium.Anime
    }

    fun showManga() {
        selectedMedium.value = LibraryMedium.Manga
    }

    fun showNovels() {
        selectedMedium.value = LibraryMedium.Novel
    }

    override val options: TabOptions
        @Composable get() = TabOptions(
            index = 1u,
            title = stringResource(MR.strings.label_library),
            icon = rememberVectorPainter(Icons.Outlined.CollectionsBookmark),
        )

    @Composable
    override fun Content() {
        val medium by selectedMedium.collectAsState()
        val modern = LocalNyanimeStyle.current
        LaunchedEffect(modern) {
            if (modern) {
                it.lorelore.nyanime.presentation.library.initializeLibraryLayout(
                    uy.kohesive.injekt.Injekt.get<tachiyomi.domain.library.service.LibraryPreferences>(),
                )
            }
        }
        val labels = LibraryLabels(
            title = stringResource(MR.strings.label_library),
            yourSpace = androidx.compose.ui.res.stringResource(eu.kanade.tachiyomi.R.string.library_your_space),
            all = androidx.compose.ui.res.stringResource(eu.kanade.tachiyomi.R.string.library_medium_all),
            novel = androidx.compose.ui.res.stringResource(eu.kanade.tachiyomi.R.string.novel_library),
        )
        MainLibraryLayout(
            medium = medium,
            modern = modern,
            labels = labels,
            onSelect = { selectedMedium.value = it },
            glassSelector = { tabs, selectedIndex -> MediaGlassSelector(tabs, selectedIndex) },
        ) {
            LibraryMediumContent(medium)
        }
    }
}

@Composable
private fun LibraryMediumContent(medium: LibraryMedium) {
    val motion = appMotionEnabled()
    val focus = LocalFocusManager.current
    val pages = rememberSaveableStateHolder()
    val animeModel = AnimeLibraryTab.rememberScreenModel { AnimeLibraryScreenModel() }
    val mangaModel = MangaLibraryTab.rememberScreenModel { MangaLibraryScreenModel() }
    var allVisited by rememberSaveable { mutableStateOf(medium == LibraryMedium.All) }
    LaunchedEffect(medium) {
        focus.clearFocus()
        if (medium == LibraryMedium.All) allVisited = true
        if (medium == LibraryMedium.All || medium == LibraryMedium.Novel) HomeScreen.showBottomNav(true)
    }
    // Keep the combined shelf's prepared data warm. Only visible lists are composed.
    val all = if (allVisited || medium == LibraryMedium.All) rememberAllLibrariesContent(animeModel, mangaModel) else null
    val pageTransition = updateTransition(medium, label = "personal-libraries")
    pageTransition.AnimatedContent(
        transitionSpec = {
            (
                if (motion) ModernMotion.enter(ModernMotion.RESIZE_MILLIS) togetherWith ExitTransition.KeepUntilTransitionsFinished
                else EnterTransition.None togetherWith ExitTransition.None
            ).using(null)
        },
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        // Repeated taps may interrupt an enter animation. Measure just the settled and requested lists.
        val active = page == medium
        if (active || page == pageTransition.currentState) {
            pages.SaveableStateProvider(page.name) {
                Surface(
                    Modifier.fillMaxSize().blockInactiveContent(active),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    when (page) {
                        LibraryMedium.All -> all?.invoke(active)
                        LibraryMedium.Anime -> AnimeLibraryTab.LibraryContent(active)
                        LibraryMedium.Manga -> MangaLibraryTab.LibraryContent(active)
                        LibraryMedium.Novel -> it.lorelore.nyanime.novel.ui.NovelShelfContent(active)
                    }
                }
            }
        }
    }
}
