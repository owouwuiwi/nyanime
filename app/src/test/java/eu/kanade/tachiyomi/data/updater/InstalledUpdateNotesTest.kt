package eu.kanade.tachiyomi.data.updater

import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

class InstalledUpdateNotesTest {
    private var savedRange = ""
    private var lastMigratedCode = 323
    private val store = mockk<PreferenceStore> {
        every { getInt(Preference.appStateKey("last_version_code"), 0) } returns mockk {
            every { get() } answers { lastMigratedCode }
        }
        every { getString(Preference.appStateKey("pending_installed_update_notes"), "") } returns mockk {
            every { get() } answers { savedRange }
            every { set(any()) } answers { savedRange = firstArg() }
            every { delete() } answers { savedRange = "" }
        }
    }

    @Test
    fun `keep the earliest unread version across restarts and upgrades`() {
        InstalledUpdateNotes(store).recordUpgrade(previousCode = 323, installedCode = 324)
        assertNull(InstalledUpdateNotes(store).fromVersionCode(installedCode = 324, migratedThisLaunch = false))
        assertEquals(323, InstalledUpdateNotes(store).fromVersionCode(installedCode = 324, migratedThisLaunch = true))
        lastMigratedCode = 324
        assertEquals(323, InstalledUpdateNotes(store).fromVersionCode(installedCode = 324, migratedThisLaunch = false))

        InstalledUpdateNotes(store).recordUpgrade(previousCode = 324, installedCode = 326)
        lastMigratedCode = 326
        InstalledUpdateNotes(store).acknowledge(installedCode = 324)
        assertEquals(323, InstalledUpdateNotes(store).fromVersionCode(installedCode = 326, migratedThisLaunch = false))
        InstalledUpdateNotes(store).acknowledge(installedCode = 326)
        assertNull(InstalledUpdateNotes(store).fromVersionCode(installedCode = 326, migratedThisLaunch = false))
    }

    @Test
    fun `installing fresh or downgrading does not create or consume notes`() {
        val notes = InstalledUpdateNotes(store)
        notes.recordUpgrade(previousCode = 0, installedCode = 324)
        assertNull(notes.fromVersionCode(installedCode = 324, migratedThisLaunch = true))

        notes.recordUpgrade(previousCode = 323, installedCode = 326)
        lastMigratedCode = 326
        notes.recordUpgrade(previousCode = 326, installedCode = 324)
        assertNull(notes.fromVersionCode(installedCode = 324, migratedThisLaunch = false))
        assertEquals(323, notes.fromVersionCode(installedCode = 326, migratedThisLaunch = false))
    }
}
