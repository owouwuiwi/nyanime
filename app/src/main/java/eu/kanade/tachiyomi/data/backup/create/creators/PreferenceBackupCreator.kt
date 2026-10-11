// Modified for Nyanime.
package eu.kanade.tachiyomi.data.backup.create.creators

import android.content.Context
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.preferenceKey
import eu.kanade.tachiyomi.data.backup.BackupPreferencePolicy
import eu.kanade.tachiyomi.data.backup.models.BackupPreference
import eu.kanade.tachiyomi.data.backup.models.BackupSourcePreferences
import eu.kanade.tachiyomi.data.backup.models.BooleanPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.FloatPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.IntPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.LongPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.StringPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.StringSetPreferenceValue
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.preferenceKey
import eu.kanade.tachiyomi.source.sourcePreferences
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.io.IOException

class PreferenceBackupCreator(
    private val animeSourceManager: AnimeSourceManager? = Injekt.get(),
    private val mangaSourceManager: MangaSourceManager? = Injekt.get(),
    private val preferenceStore: PreferenceStore = Injekt.get(),
    private val offlineContext: Context? = null,
) {

    fun createApp(includePrivatePreferences: Boolean): List<BackupPreference> {
        val settings = preferenceStore.getAll().toBackupPreferences()
        return if (includePrivatePreferences) settings else settings.filterNot { Preference.isPrivate(it.key) }
    }

    fun createSource(includePrivatePreferences: Boolean): List<BackupSourcePreferences> {
        val keys = linkedSetOf<String>()
        animeSourceManager?.getAll().orEmpty().filterIsInstance<ConfigurableAnimeSource>()
            .mapTo(keys) { it.preferenceKey() }
        mangaSourceManager?.getCatalogueSources().orEmpty().filterIsInstance<ConfigurableSource>()
            .mapTo(keys) { it.preferenceKey() }
        // Disabled extensions and sources still loading on a cold start can have saved settings.
        val context = offlineContext
        if (context != null && (includePrivatePreferences || animeSourceManager == null)) {
            val directory = File(context.dataDir, "shared_prefs")
            if (directory.exists()) {
                val names = directory.list() ?: throw IOException("Impossibile leggere le impostazioni delle fonti.")
                val pattern = Regex("""(source_-?[0-9]+)\.xml(?:\.bak)?""")
                names.mapNotNullTo(keys) { pattern.matchEntire(it)?.groupValues?.get(1) }
            }
        }
        return keys.mapNotNull { key ->
            val preferences = context?.getSharedPreferences(key, Context.MODE_PRIVATE) ?: sourcePreferences(key)
            createSourceGroup(key, preferences.all, includePrivatePreferences).takeIf { it.prefs.isNotEmpty() }
        }
    }

    internal fun createSourceGroup(
        sourceKey: String,
        values: Map<String, *>,
        includePrivatePreferences: Boolean,
    ): BackupSourcePreferences {
        val settings = values.toBackupPreferences()
        return BackupSourcePreferences(
            sourceKey,
            if (includePrivatePreferences) settings else settings.filterNot(BackupPreferencePolicy::isPrivateSource),
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, *>.toBackupPreferences(): List<BackupPreference> {
        return this
            .filterKeys(BackupPreferencePolicy::isPortable)
            .mapNotNull { (key, value) ->
                when (value) {
                    is Int -> BackupPreference(key, IntPreferenceValue(value))
                    is Long -> BackupPreference(key, LongPreferenceValue(value))
                    is Float -> BackupPreference(key, FloatPreferenceValue(value))
                    is String -> BackupPreference(key, StringPreferenceValue(value))
                    is Boolean -> BackupPreference(key, BooleanPreferenceValue(value))
                    is Set<*> -> (value as? Set<String>)?.let {
                        BackupPreference(key, StringSetPreferenceValue(it))
                    }
                    else -> null
                }
            }
    }
}
