package eu.kanade.tachiyomi.ui.library.manga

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
import tachiyomi.domain.category.manga.interactor.SetMangaDisplayMode
import tachiyomi.domain.category.manga.interactor.SetSortModeForMangaCategory
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.manga.model.MangaLibrarySort
import tachiyomi.domain.library.manga.model.sort
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.service.LibraryPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.time.Duration.Companion.seconds

class MangaLibrarySettingsScreenModel(
    val preferences: BasePreferences = Injekt.get(),
    val libraryPreferences: LibraryPreferences = Injekt.get(),
    private val setMangaDisplayMode: SetMangaDisplayMode = Injekt.get(),
    private val setSortModeForCategory: SetSortModeForMangaCategory = Injekt.get(),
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
        toggleFilter { libraryPreferences.filterTrackedManga(id) }
    }

    fun setDisplayMode(mode: LibraryDisplayMode) {
        setMangaDisplayMode.await(mode)
    }

    internal fun captureView(category: Category?, quickFilter: LibraryQuickFilter): LibraryViewSettings {
        val order = if (libraryPreferences.categorizedDisplaySettings().get()) {
            category.sort
        } else {
            libraryPreferences.mangaSortingMode().get()
        }
        return libraryPreferences.captureNativeView(
            anime = false,
            trackerIds = trackerManager.loggedInTrackers().map { it.id.toInt() },
            quickFilter = quickFilter,
            order = MangaLibrarySort.Serializer.serialize(order),
        )
    }

    internal suspend fun applyView(category: Category?, view: LibraryViewSettings) = withContext(Dispatchers.IO) {
        val order = MangaLibrarySort.Serializer.deserialize(view.order)
        setSortModeForCategory.await(category, order.type, order.direction)
        libraryPreferences.applyNativeView(
            anime = false,
            trackerIds = trackerManager.loggedInTrackers().map { it.id.toInt() },
            view = view,
        )
    }

    fun setSort(
        category: Category?,
        mode: MangaLibrarySort.Type,
        direction: MangaLibrarySort.Direction,
    ) {
        screenModelScope.launchIO {
            setSortModeForCategory.await(category, mode, direction)
        }
    }
}
