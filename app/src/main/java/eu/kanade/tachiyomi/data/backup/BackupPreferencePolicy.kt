package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.models.BackupPreference
import eu.kanade.tachiyomi.data.backup.models.BackupSourcePreferences
import eu.kanade.tachiyomi.data.backup.models.BooleanPreferenceValue
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

/** Settings that remain meaningful after the database IDs and hardware change. */
object BackupPreferencePolicy {
    private val retiredPrefixes = listOf("back_tap_", Preference.appStateKey("back_tap_"))
    private val retiredKeys = setOf(
        "companion_enabled",
        "companion_frequency",
        "companion_character",
        "companion_tastes",
        "companion_dismissed",
        "personal_sync_enabled",
        Preference.appStateKey("personal_sync_enabled"),
        "automatically_trust_extensions",
        "nyanime_title_artwork_automatic",
        Preference.privateKey("fanart_personal_key"),
        Preference.appStateKey("title_artwork_choices_v1"),
        Preference.appStateKey("title_artwork_metadata_v1"),
    )

    fun isRetired(key: String): Boolean = key in retiredKeys || retiredPrefixes.any(key::startsWith)

    fun removeRetired(store: PreferenceStore) {
        store.getAll().keys.filter(::isRetired).forEach { store.getString(it).delete() }
    }

    private val portableAppStateKeys = setOf(
        Preference.appStateKey("has_filters_toggle_state"),
        Preference.appStateKey("last_anime_catalogue_source"),
        Preference.appStateKey("last_catalogue_source"),
    )

    private val deviceSpecificPrefixes = listOf(
        "cloud_backup_",
        "cloud_sync_",
        "remote_backup_",
        Preference.privateKey("anime4k_episode_profile_"),
        Preference.privateKey("anime4k_calibration_"),
    )

    // Extensions choose their own keys and may not use the app's private prefix. Split only
    // on word boundaries, including camelCase and APIKey. Never inspect or log the values.
    private val sourceKeyBoundary = Regex("(?<=[a-z])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])|[^\\p{L}]+")
    private val credentials = setOf(
        "password", "passwd", "pwd", "passphrase", "passcode", "pin", "secret", "clientsecret",
        "token", "tokens", "accesstoken", "refreshtoken", "authtoken", "idtoken", "bearer", "jwt",
        "auth", "oauth", "authorization", "authentication", "credentials", "credential",
        "apikey", "xapikey", "accesskey", "authkey", "privatekey", "secretkey", "clientkey",
        "session", "sessionid", "sessionkey", "cookie", "cookies", "phpsessid", "jsessionid", "cfclearance",
        "username", "email", "login", "userlogin", "csrf", "xsrf",
    )
    private val metadata = setOf(
        "enabled", "disabled", "visible", "visibility", "policy", "banner", "timeout",
        "expiry", "expires", "duration", "interval", "count", "method", "mode",
    )

    fun isPrivateSource(preference: BackupPreference): Boolean {
        if (Preference.isPrivate(preference.key)) return true
        if (preference.value is BooleanPreferenceValue) return false
        var previous = ""
        var sensitive = false
        for (part in sourceKeyBoundary.splitToSequence(preference.key)) {
            if (part.isEmpty()) continue
            val word = part.lowercase()
            if (word in credentials || previous + word in credentials) sensitive = true
            previous = word
        }
        return sensitive && previous !in metadata
    }

    fun containsPrivateSettings(app: List<BackupPreference>, sources: List<BackupSourcePreferences>) =
        app.any { Preference.isPrivate(it.key) } || sources.any { it.prefs.any(::isPrivateSource) }

    fun isPortable(key: String): Boolean =
        !isRetired(key) &&
            (!Preference.isAppState(key) || key in portableAppStateKeys) &&
            deviceSpecificPrefixes.none(key::startsWith)
}
