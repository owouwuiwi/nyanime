package eu.kanade.tachiyomi.data.imported

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** Persisted storage names and catalogue keys retained across upgrades. */
internal object ImportedApkLegacyState {
    const val DIRECTORY = "rin"
    const val CATALOGUE_PREFS = "rin_state"
    const val MIGRATION_PREFS = "rin_migration"
    const val SCHEDULED_UPDATES = "rin-updates"
    const val SCHEDULED_RETRY = "rin-update-retry"
    const val ADDON_NAMESPACE_PREFIX = "rin-addon-"

    fun cataloguePackages(root: JsonObject) =
        listOf("packageList", "rinList", "rinAddons", "rinGuides", "rinTv").asSequence()
            .flatMap { key -> ((root[key] as? JsonObject)?.get("extensions") as? JsonArray).orEmpty() }
}
