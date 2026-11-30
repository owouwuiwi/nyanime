package eu.kanade.tachiyomi.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.MediaGlassSelector
import eu.kanade.presentation.components.MediaSelectorPalette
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
import it.lorelore.nyanime.navigation.FloatingNavigationItem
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
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                if (modern) {
                    ModernLibraryHeader(
                        medium = medium,
                        onAll = ::showAll,
                        onAnime = ::showAnime,
                        onManga = ::showManga,
                        onNovel = ::showNovels,
                    )
                } else {
                    LegacyLibraryHeader(
                        medium = medium,
                        onAll = ::showAll,
                        onAnime = ::showAnime,
                        onManga = ::showManga,
                        onNovel = ::showNovels,
                    )
                }
                LibraryMediumContent(medium)
            }
        }
    }
}

private enum class LibraryMedium(val tint: Color) {
    All(MediaSelectorPalette.all),
    Anime(MediaSelectorPalette.anime),
    Manga(MediaSelectorPalette.manga),
    Novel(MediaSelectorPalette.novel),
    ;

    @Composable
    fun label(): String = when (this) {
        All -> androidx.compose.ui.res.stringResource(eu.kanade.tachiyomi.R.string.library_medium_all)
        Anime -> "Anime"
        Manga -> "Manga"
        Novel -> androidx.compose.ui.res.stringResource(eu.kanade.tachiyomi.R.string.novel_library)
    }
}

@Composable
private fun ModernLibraryHeader(
    medium: LibraryMedium,
    onAll: () -> Unit,
    onAnime: () -> Unit,
    onManga: () -> Unit,
    onNovel: () -> Unit,
) {
    val tabs = LibraryMedium.entries.map { option ->
        FloatingNavigationItem(
            label = option.label(),
            testTag = "library_medium_${option.name.lowercase()}",
            tint = option.tint,
            onClick = when (option) {
                LibraryMedium.All -> onAll
                LibraryMedium.Anime -> onAnime
                LibraryMedium.Manga -> onManga
                LibraryMedium.Novel -> onNovel
            },
        )
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text(
            androidx.compose.ui.res.stringResource(eu.kanade.tachiyomi.R.string.library_your_space),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
        Text(
            stringResource(MR.strings.label_library),
            Modifier.padding(top = 5.dp, bottom = 20.dp),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
        )
        MediaGlassSelector(tabs, medium.ordinal)
    }
}

@Composable
private fun LegacyLibraryHeader(
    medium: LibraryMedium,
    onAll: () -> Unit,
    onAnime: () -> Unit,
    onManga: () -> Unit,
    onNovel: () -> Unit,
) {
    Text(
        stringResource(MR.strings.label_library),
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
        style = MaterialTheme.typography.headlineMedium,
    )
    PrimaryTabRow(selectedTabIndex = medium.ordinal) {
        Tab(
            selected = medium == LibraryMedium.All,
            onClick = onAll,
            selectedContentColor = MaterialTheme.colorScheme.primary,
            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            text = { Text(androidx.compose.ui.res.stringResource(eu.kanade.tachiyomi.R.string.library_medium_all)) },
        )
        Tab(
            selected = medium == LibraryMedium.Anime,
            onClick = onAnime,
            selectedContentColor = MaterialTheme.colorScheme.primary,
            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            text = { Text("Anime") },
        )
        Tab(
            selected = medium == LibraryMedium.Manga,
            onClick = onManga,
            selectedContentColor = MaterialTheme.colorScheme.primary,
            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            text = { Text("Manga") },
        )
        Tab(
            selected = medium == LibraryMedium.Novel,
            onClick = onNovel,
            text = { Text(androidx.compose.ui.res.stringResource(eu.kanade.tachiyomi.R.string.novel_library)) },
        )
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
