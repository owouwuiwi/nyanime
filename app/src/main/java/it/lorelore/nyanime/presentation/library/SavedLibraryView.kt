package it.lorelore.nyanime.presentation.library

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.TriState
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.model.CategoryTree
import tachiyomi.domain.library.service.LibraryPreferences

@Serializable
internal data class SavedLibraryView(val name: String, val settings: LibraryViewSettings)

@Serializable
internal data class LibraryViewSettings(
    val quickFilter: LibraryQuickFilter,
    val order: String,
    val collection: LibraryViewCollection? = null,
    val filters: Map<LibraryViewFilter, TriState> = emptyMap(),
    val trackers: Map<Int, TriState> = emptyMap(),
)

@Serializable
internal data class LibraryViewCollection(val medium: String, val categoryPath: List<String> = emptyList())

internal fun collectionReferences(medium: String, categories: List<Category>): Map<String, LibraryViewCollection> {
    val tree = CategoryTree(categories)
    return categories.associate { category ->
        val path = if (category.isSystemCategory) emptyList() else tree.pathTo(category.id).map { it.name }
        "$medium:${category.id}" to LibraryViewCollection(medium, path)
    }
}

@Serializable
internal enum class LibraryViewFilter { DOWNLOADED, UNVIEWED, STARTED, BOOKMARKED, COMPLETED, INTERVAL }

internal enum class UnifiedLibraryOrder {
    AUTOMATIC,
    TITLE,
    MOST_UNVIEWED,
    ;

    companion object {
        fun restore(name: String) = entries.firstOrNull { it.name == name } ?: AUTOMATIC
    }
}

internal object SavedLibraryViews {
    private val json = Json { ignoreUnknownKeys = true }

    fun decode(values: Set<String>): List<SavedLibraryView> = values.mapNotNull {
        runCatching { json.decodeFromString<SavedLibraryView>(it) }.getOrNull()
    }.sortedBy { it.name.lowercase() }

    fun save(values: Set<String>, view: SavedLibraryView): Set<String> =
        values + json.encodeToString(SavedLibraryView.serializer(), view)

    fun replace(values: Set<String>, original: SavedLibraryView, replacement: SavedLibraryView): Set<String> {
        val views = decode(values)
        if (original !in views || views.any { it != original && it.name.equals(replacement.name, ignoreCase = true) }) {
            return values
        }
        return save(remove(values, original), replacement)
    }

    fun remove(values: Set<String>, view: SavedLibraryView): Set<String> = values.filterNotTo(mutableSetOf()) {
        runCatching { json.decodeFromString<SavedLibraryView>(it) }.getOrNull() == view
    }
}

internal fun LibraryPreferences.captureNativeView(
    anime: Boolean,
    trackerIds: List<Int>,
    quickFilter: LibraryQuickFilter,
    order: String,
) = LibraryViewSettings(
    quickFilter = quickFilter,
    order = order,
    filters = viewFilters(anime).mapValues { (_, preference) -> preference.get() },
    trackers = trackerIds.associateWith { viewTracker(anime, it).get() },
)

internal fun LibraryPreferences.applyNativeView(anime: Boolean, trackerIds: List<Int>, view: LibraryViewSettings) {
    viewFilters(anime).forEach { (filter, preference) ->
        preference.set(view.filters[filter] ?: TriState.DISABLED)
    }
    trackerIds.forEach { id -> viewTracker(anime, id).set(view.trackers[id] ?: TriState.DISABLED) }
}

private fun LibraryPreferences.viewFilters(anime: Boolean): Map<LibraryViewFilter, Preference<TriState>> = mapOf(
    LibraryViewFilter.DOWNLOADED to if (anime) filterDownloadedAnime() else filterDownloadedManga(),
    LibraryViewFilter.UNVIEWED to if (anime) filterUnseen() else filterUnread(),
    LibraryViewFilter.STARTED to if (anime) filterStartedAnime() else filterStartedManga(),
    LibraryViewFilter.BOOKMARKED to if (anime) filterBookmarkedAnime() else filterBookmarkedManga(),
    LibraryViewFilter.COMPLETED to if (anime) filterCompletedAnime() else filterCompletedManga(),
    LibraryViewFilter.INTERVAL to filterIntervalCustom(),
)

private fun LibraryPreferences.viewTracker(anime: Boolean, id: Int) =
    if (anime) filterTrackedAnime(id) else filterTrackedManga(id)
