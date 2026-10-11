// Modified for Nyanime.
package eu.kanade.domain.source.service

import eu.kanade.domain.source.interactor.SetMigrateSorting
import eu.kanade.tachiyomi.util.system.LocaleHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum
import tachiyomi.domain.library.model.LibraryDisplayMode
import java.util.Locale

class SourcePreferences(
    private val preferenceStore: PreferenceStore,
) {

    fun tolerantSearch() = preferenceStore.getBoolean("tolerant_title_search", true)
    fun onlineSearchAssistance() = preferenceStore.getBoolean("online_title_search_assistance", true)

    // Published preference keys remain stable across implementation renames.
    fun rememberUnifiedSearch() = preferenceStore.getBoolean("remember_atlas_search", false)
    fun unifiedSearchKeyboardOnOpen() = preferenceStore.getBoolean("atlas_keyboard_on_open", false)
    fun liveUnifiedSearch() = preferenceStore.getBoolean("live_atlas_search", true)
    internal fun savedSourceSearches(sourceId: Long, anime: Boolean) = preferenceStore.getString(
        Preference.appStateKey("saved_source_searches_${if (anime) "anime" else "manga"}_$sourceId"),
        "[]",
    )
    fun lastUnifiedSearchQuery() = preferenceStore.getString(Preference.appStateKey("last_atlas_query"), "")
    fun lastUnifiedSearchCategory() = preferenceStore.getString(Preference.appStateKey("last_atlas_category"), "")
    fun lastUnifiedSearchGenres() = preferenceStore.getStringSet(
        Preference.appStateKey("last_atlas_genres"),
        emptySet(),
    )

    // Common options

    fun sourceDisplayMode() = preferenceStore.getObject(
        "pref_display_mode_catalogue",
        LibraryDisplayMode.default,
        LibraryDisplayMode.Serializer::serialize,
        LibraryDisplayMode.Serializer::deserialize,
    )

    private val sourceLanguages by lazy {
        SourceLanguagePreference(
            preferenceStore.getStringSet("source_languages", LocaleHelper.getDefaultEnabledLanguages()),
            preferenceStore.getStringSet(
                Preference.appStateKey("source_language_defaults"),
                LocaleHelper.baseSourceLanguages,
            ),
        )
    }

    fun enabledLanguages(): Preference<Set<String>> = sourceLanguages

    internal fun onAppLanguageChanged(language: String?) {
        if (!language.isNullOrBlank()) sourceLanguages.include(setOf(language))
    }

    /** Seed regional defaults only while the user is still using the default language selection. */
    internal fun seedSourceSublanguages(
        available: Sequence<String>,
        deviceLanguage: String = Locale.getDefault().language,
    ) {
        if (deviceLanguage.isBlank() || sourceLanguages.isSet()) return
        val regional = available.filter { it != deviceLanguage && it.startsWith(deviceLanguage) }.toSet()
        if (regional.isNotEmpty()) sourceLanguages.include(regional)
    }

    fun showNsfwSource() = preferenceStore.getBoolean("show_nsfw_source", true)

    fun migrationSortingMode() = preferenceStore.getEnum(
        "pref_migration_sorting",
        SetMigrateSorting.Mode.ALPHABETICAL,
    )

    fun migrationSortingDirection() = preferenceStore.getEnum(
        "pref_migration_direction",
        SetMigrateSorting.Direction.ASCENDING,
    )

    fun animeExtensionRepos() = preferenceStore.getStringSet("anime_extension_repos", emptySet())

    fun mangaExtensionRepos() = preferenceStore.getStringSet("extension_repos", emptySet())

    fun trustedExtensions() = preferenceStore.getStringSet(
        Preference.appStateKey("trusted_extensions"),
        emptySet(),
    )

    fun globalSearchFilterState() = preferenceStore.getBoolean(
        Preference.appStateKey("has_filters_toggle_state"),
        false,
    )

    // Mixture Sources

    fun disabledAnimeSources() = preferenceStore.getStringSet("hidden_anime_catalogues", emptySet())
    fun disabledMangaSources() = preferenceStore.getStringSet("hidden_catalogues", emptySet())

    fun incognitoAnimeExtensions() = preferenceStore.getStringSet(INCOGNITO_ANIME_EXTENSIONS, emptySet())
    fun incognitoMangaExtensions() = preferenceStore.getStringSet(INCOGNITO_MANGA_EXTENSIONS, emptySet())

    fun pinnedAnimeSources() = preferenceStore.getStringSet("pinned_anime_catalogues", emptySet())
    fun pinnedMangaSources() = preferenceStore.getStringSet("pinned_catalogues", emptySet())

    fun lastUsedAnimeSource() = preferenceStore.getLong(
        Preference.appStateKey("last_anime_catalogue_source"),
        -1,
    )
    fun lastUsedMangaSource() = preferenceStore.getLong(
        Preference.appStateKey("last_catalogue_source"),
        -1,
    )

    fun animeExtensionUpdatesCount() = preferenceStore.getInt("animeext_updates_count", 0)
    fun mangaExtensionUpdatesCount() = preferenceStore.getInt("ext_updates_count", 0)

    fun hideInAnimeLibraryItems() = preferenceStore.getBoolean(
        "browse_hide_in_anime_library_items",
        false,
    )

    fun hideInMangaLibraryItems() = preferenceStore.getBoolean(
        "browse_hide_in_library_items",
        false,
    )

    // SY -->

    // fun enableSourceBlacklist() = preferenceStore.getBoolean("eh_enable_source_blacklist", true)

    // fun sourcesTabCategories() = preferenceStore.getStringSet("sources_tab_categories", mutableSetOf())

    // fun sourcesTabCategoriesFilter() = preferenceStore.getBoolean("sources_tab_categories_filter", false)

    // fun sourcesTabSourcesInCategories() = preferenceStore.getStringSet("sources_tab_source_categories", mutableSetOf())

    fun dataSaver() = preferenceStore.getEnum("data_saver", DataSaver.NONE)

    fun dataSaverIgnoreJpeg() = preferenceStore.getBoolean("ignore_jpeg", false)

    fun dataSaverIgnoreGif() = preferenceStore.getBoolean("ignore_gif", true)

    fun dataSaverImageQuality() = preferenceStore.getInt("data_saver_image_quality", 80)

    fun dataSaverImageFormatJpeg() = preferenceStore.getBoolean(
        "data_saver_image_format_jpeg",
        false,
    )

    fun dataSaverServer() = preferenceStore.getString("data_saver_server", "")

    fun dataSaverColorBW() = preferenceStore.getBoolean("data_saver_color_bw", false)

    fun dataSaverExcludedSources() = preferenceStore.getStringSet("data_saver_excluded", emptySet())

    fun dataSaverDownloader() = preferenceStore.getBoolean("data_saver_downloader", true)

    enum class DataSaver {
        NONE,
        BANDWIDTH_HERO,
        WSRV_NL,
        RESMUSH_IT,
    }
    // SY <--

    companion object {
        internal const val INCOGNITO_ANIME_EXTENSIONS = "incognito_anime_extensions"
        internal const val INCOGNITO_MANGA_EXTENSIONS = "incognito_manga_extensions"
    }
}

/** A locale change must not remove an implicit content language or override an explicit selection. */
private class SourceLanguagePreference(
    private val selected: Preference<Set<String>>,
    private val remembered: Preference<Set<String>>,
) : Preference<Set<String>> by selected {
    private val defaults = MutableStateFlow(remembered.get())

    init {
        // A service can read the preference before AppCompat attaches the activity's locale.
        include(selected.defaultValue())
    }

    @Synchronized
    fun include(languages: Set<String>) {
        if (selected.isSet() || defaults.value.containsAll(languages)) return
        val updated = defaults.value + languages
        remembered.set(updated)
        defaults.value = updated
    }

    override fun defaultValue() = defaults.value

    override fun get() = if (selected.isSet()) selected.get() else defaultValue()

    // Saving the current defaults explicitly changes which other languages can appear in the Home.
    override fun changes() = combine(selected.changes(), defaults) { _, _ -> get() to isSet() }
        .distinctUntilChanged()
        .map { it.first }

    override fun stateIn(scope: CoroutineScope) = changes().stateIn(scope, SharingStarted.Eagerly, get())
}
