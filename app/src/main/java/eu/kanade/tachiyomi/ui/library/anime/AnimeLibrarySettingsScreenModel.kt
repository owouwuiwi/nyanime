package eu.kanade.tachiyomi.ui.library.anime

import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.navigation.ScreenModel
import eu.kanade.presentation.navigation.screenModelScope
import eu.kanade.tachiyomi.data.track.TrackerManager
import it.lorelore.nyanime.presentation.library.LibraryQuickFilter
import it.lorelore.nyanime.presentation.library.LibraryViewSettings
import it.lorelore.nyanime.presentation.library.applyNativeView
import it.lorelore.nyanime.presentation.library.captureNativeView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.TriState
import tachiyomi.core.common.preference.getAndSet
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.category.anime.interactor.SetAnimeDisplayMode
import tachiyomi.domain.category.anime.interactor.SetSortModeForAnimeCategory
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.anime.model.AnimeLibrarySort
import tachiyomi.domain.library.anime.model.sort
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.service.LibraryPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.time.Duration.Companion.seconds

class AnimeLibrarySettingsScreenModel(
    val preferences: BasePreferences = Injekt.get(),
    val libraryPreferences: LibraryPreferences = Injekt.get(),
    private val setAnimeDisplayMode: SetAnimeDisplayMode = Injekt.get(),
    private val setSortModeForCategory: SetSortModeForAnimeCategory = Injekt.get(),
    private val trackerManager: TrackerManager = Injekt.get(),
) : ScreenModel() {

    val trackersFlow = trackerManager.loggedInTrackersFlow()
        .stateIn(
            scope = screenModelScope,
            started = SharingStarted.WhileSubscribed(5.seconds.inWholeMilliseconds),
            initialValue = trackerManager.loggedInTrackers(),
        )

    fun toggleFilter(preference: (LibraryPreferences) -> Preference<TriState>) {
        preference(libraryPreferences).getAndSet {
            it.next()
        }
    }

    fun toggleTracker(id: Int) {
        toggleFilter { libraryPreferences.filterTrackedAnime(id) }
    }

    fun setDisplayMode(mode: LibraryDisplayMode) {
        setAnimeDisplayMode.await(mode)
    }

    internal fun captureView(category: Category?, quickFilter: LibraryQuickFilter): LibraryViewSettings {
        val order = if (libraryPreferences.categorizedDisplaySettings().get()) {
            category.sort
        } else {
            libraryPreferences.animeSortingMode().get()
        }
        return libraryPreferences.captureNativeView(
            anime = true,
            trackerIds = trackerManager.loggedInTrackers().map { it.id.toInt() },
            quickFilter = quickFilter,
            order = AnimeLibrarySort.Serializer.serialize(order),
        )
    }

    internal suspend fun applyView(category: Category?, view: LibraryViewSettings) = withContext(Dispatchers.IO) {
        val order = AnimeLibrarySort.Serializer.deserialize(view.order)
        setSortModeForCategory.await(category, order.type, order.direction)
        libraryPreferences.applyNativeView(
            anime = true,
            trackerIds = trackerManager.loggedInTrackers().map { it.id.toInt() },
            view = view,
        )
    }

    fun setSort(
        category: Category?,
        mode: AnimeLibrarySort.Type,
        direction: AnimeLibrarySort.Direction,
    ) {
        screenModelScope.launchIO {
            setSortModeForCategory.await(category, mode, direction)
        }
    }
}
