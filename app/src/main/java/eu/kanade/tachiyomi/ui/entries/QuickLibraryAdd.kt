package eu.kanade.tachiyomi.ui.entries

import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.entries.manga.interactor.UpdateManga
import eu.kanade.domain.track.anime.interactor.AddAnimeTracks
import eu.kanade.domain.track.manga.interactor.AddMangaTracks
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.data.track.EnhancedAnimeTracker
import eu.kanade.tachiyomi.data.track.EnhancedMangaTracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.anime.interactor.SetAnimeCategories
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.category.manga.interactor.SetMangaCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.entries.anime.interactor.GetDuplicateLibraryAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.entries.manga.interactor.GetDuplicateLibraryManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.repository.MangaRepository
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Keep Home in place only when the normal add flow can finish without a dialog. */
internal class QuickLibraryAdd(
    animeAction: () -> LibraryAdd<Anime> = { animeLibraryAdd() },
    mangaAction: () -> LibraryAdd<Manga> = { mangaLibraryAdd() },
) {
    private val video by lazy(animeAction)
    private val comics by lazy(mangaAction)

    suspend fun anime(id: Long): Boolean = quick { video.add(id) }

    suspend fun manga(id: Long): Boolean = quick { comics.add(id) }

    private suspend fun quick(action: suspend () -> LibraryAddResult<*>): Boolean = try {
        action() is LibraryAddResult.Saved
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }
}

internal sealed interface LibraryAddResult<out T> {
    data class Saved(val openTracker: Boolean = false) : LibraryAddResult<Nothing>
    data class Duplicate<T>(val entry: T) : LibraryAddResult<T>
    data class ChooseCategories(val categories: List<Category>) : LibraryAddResult<Nothing>
    data object NeedsTrackingDialog : LibraryAddResult<Nothing>
    data object Failed : LibraryAddResult<Nothing>
}

/** Shared by Home and the detail screens. This operation has no removal path. */
internal class LibraryAdd<T>(
    private val load: suspend (Long) -> T,
    private val favorite: (T) -> Boolean,
    private val duplicate: suspend (T) -> T?,
    private val categories: suspend () -> List<Category>,
    private val defaultId: () -> Long,
    private val openTracker: (T) -> Boolean,
    private val save: suspend (Long) -> Boolean,
    private val categorize: suspend (Long, List<Long>) -> Unit,
    private val bind: suspend (T) -> Unit,
) {
    suspend fun add(
        id: Long,
        interactive: Boolean = false,
        checkDuplicate: Boolean = true,
        selectedCategories: List<Long>? = null,
    ): LibraryAddResult<T> {
        val entry = load(id)
        if (favorite(entry)) return LibraryAddResult.Saved()
        if (checkDuplicate) duplicate(entry)?.let { return LibraryAddResult.Duplicate(it) }
        val selection = selectedCategories ?: run {
            val choices = categories().filterNot { it.isSystemCategory }
            val default = defaultId()
            when {
                default == Category.UNCATEGORIZED_ID || choices.isEmpty() -> emptyList()
                choices.any { it.id == default } -> listOf(default)
                else -> return LibraryAddResult.ChooseCategories(choices)
            }
        }
        val tracking = openTracker(entry)
        if (tracking && !interactive) return LibraryAddResult.NeedsTrackingDialog
        // A second tap or another screen may have saved the title during duplicate/category checks.
        writeLock.withLock {
            if (favorite(load(id))) return LibraryAddResult.Saved()
            if (!save(id)) return LibraryAddResult.Failed
            categorize(id, selection)
        }
        bind(entry)
        return LibraryAddResult.Saved(openTracker = tracking)
    }

    private companion object {
        // Only local writes are serialized. Matching an enhanced tracker may involve network I/O.
        val writeLock = Mutex()
    }
}

internal fun animeLibraryAdd(
    repository: AnimeRepository = Injekt.get(),
    duplicates: GetDuplicateLibraryAnime = Injekt.get(),
    categories: GetAnimeCategories = Injekt.get(),
    preferences: LibraryPreferences = Injekt.get(),
    trackerPreferences: TrackPreferences = Injekt.get(),
    trackers: TrackerManager = Injekt.get(),
    sources: AnimeSourceManager = Injekt.get(),
    update: UpdateAnime = Injekt.get(),
    setCategories: SetAnimeCategories = Injekt.get(),
    tracks: AddAnimeTracks = Injekt.get(),
) = LibraryAdd(
    load = repository::getAnimeById,
    favorite = Anime::favorite,
    duplicate = { duplicates.await(it).firstOrNull() },
    categories = { categories.await() },
    defaultId = { preferences.defaultAnimeCategory().get().toLong() },
    openTracker = { entry ->
        trackerPreferences.trackOnAddingToLibrary().get() &&
            trackers.loggedInTrackers().any {
                (it as? EnhancedAnimeTracker)?.accept(sources.getOrStub(entry.source)) ?: true
            }
    },
    save = { id -> update.awaitUpdateFavorite(id, true) },
    categorize = setCategories::await,
    bind = { tracks.bindEnhancedTrackers(it, sources.getOrStub(it.source)) },
)

internal fun mangaLibraryAdd(
    repository: MangaRepository = Injekt.get(),
    duplicates: GetDuplicateLibraryManga = Injekt.get(),
    categories: GetMangaCategories = Injekt.get(),
    preferences: LibraryPreferences = Injekt.get(),
    trackerPreferences: TrackPreferences = Injekt.get(),
    trackers: TrackerManager = Injekt.get(),
    sources: MangaSourceManager = Injekt.get(),
    update: UpdateManga = Injekt.get(),
    setCategories: SetMangaCategories = Injekt.get(),
    tracks: AddMangaTracks = Injekt.get(),
) = LibraryAdd(
    load = repository::getMangaById,
    favorite = Manga::favorite,
    duplicate = { duplicates.await(it).firstOrNull() },
    categories = { categories.await() },
    defaultId = { preferences.defaultMangaCategory().get().toLong() },
    openTracker = { entry ->
        trackerPreferences.trackOnAddingToLibrary().get() &&
            trackers.loggedInTrackers().any {
                (it as? EnhancedMangaTracker)?.accept(sources.getOrStub(entry.source)) ?: true
            }
    },
    save = { id -> update.awaitUpdateFavorite(id, true) },
    categorize = setCategories::await,
    bind = { tracks.bindEnhancedTrackers(it, sources.getOrStub(it.source)) },
)
