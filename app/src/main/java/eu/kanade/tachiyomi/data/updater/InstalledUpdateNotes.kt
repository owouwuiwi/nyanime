package eu.kanade.tachiyomi.data.updater

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

internal fun PreferenceStore.lastMigratedVersionCode() = getInt(Preference.appStateKey("last_version_code"), 0)

internal class InstalledUpdateNotes(private val store: PreferenceStore) {
    private val pending = store.getString(Preference.appStateKey("pending_installed_update_notes"), "")

    fun recordUpgrade(previousCode: Int, installedCode: Int) {
        if (previousCode !in 1 until installedCode) return
        val unread = read()?.takeIf { it.last <= installedCode }
        val first = minOf(previousCode, unread?.first ?: previousCode)
        pending.set("$first:$installedCode")
    }

    fun fromVersionCode(installedCode: Int, migratedThisLaunch: Boolean): Int? {
        if (!migratedThisLaunch && store.lastMigratedVersionCode().get() != installedCode) return null
        return read()?.takeIf { it.last == installedCode }?.first
    }

    fun acknowledge(installedCode: Int) {
        if (read()?.last == installedCode) pending.delete()
    }

    private fun read(): IntRange? {
        val value = pending.get()
        val from = value.substringBefore(':').toIntOrNull() ?: return null
        val through = value.substringAfter(':', "").toIntOrNull() ?: return null
        return if (from in 1 until through) from..through else null
    }
}
