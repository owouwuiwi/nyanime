package eu.kanade.tachiyomi.data.backup

import android.content.Context
import android.content.SharedPreferences
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.create.creators.PreferenceBackupCreator
import eu.kanade.tachiyomi.data.backup.models.BackupPreference
import eu.kanade.tachiyomi.data.backup.models.StringPreferenceValue
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import java.io.File

class BackupPreferencePolicyTest {
    @Test fun nonstandardSourceCredentialsRequirePrivateExportAndAreReportedOnImport() {
        val creator = PreferenceBackupCreator(null, null, mockk<PreferenceStore>())
        val values = mapOf(
            "source.password" to "sample",
            "access_token" to "sample",
            "clientSecret" to "sample",
            "HTTPAuthorization" to "sample",
            "providerAPIKey_1" to "sample",
            "XAPIKey" to "sample",
            "cookieJar" to setOf("sample"),
            "sessionId" to 123L,
            "refreshToken" to "sample",
            "user_name" to "sample",
            "cf_clearance" to "sample",
            Preference.privateKey("other") to true,
        )
        for (entry in values) {
            val one = mapOf(entry.key to entry.value)
            val public = creator.createSourceGroup("source_1", one, includePrivatePreferences = false)
            assertTrue(public.prefs.isEmpty(), entry.key)
            val complete = creator.createSourceGroup("source_1", one, includePrivatePreferences = true)
            assertEquals(entry.key, complete.prefs.single().key)
            assertTrue(BackupPreferencePolicy.containsPrivateSettings(emptyList(), listOf(complete)), entry.key)
        }
    }

    @Test fun ordinarySourcePreferencesArePreservedWithoutPrivateConsent() {
        val creator = PreferenceBackupCreator(null, null, mockk<PreferenceStore>())
        val values = mapOf(
            "author" to "sample",
            "tokenizer" to "words",
            "keyboard" to "dark",
            "apiVersion" to 2,
            "showPassword" to false,
            "allowCookies" to true,
            "cookie_policy" to "strict",
            "sessionTimeout" to 30,
            "quality" to "high",
        )
        val public = creator.createSourceGroup("source_1", values, includePrivatePreferences = false)
        val complete = creator.createSourceGroup("source_1", values, includePrivatePreferences = true)
        assertEquals(values.keys.toList(), public.prefs.map { it.key })
        assertEquals(complete, public)
        assertFalse(BackupPreferencePolicy.containsPrivateSettings(emptyList(), listOf(public)))
    }

    @Test fun completeBackupIncludesPrivateSettingsOfUnloadedSourcesOnce(@TempDir dataDir: File) {
        val directory = File(dataDir, "shared_prefs").apply { mkdirs() }
        for (name in listOf("source_-42.xml", "source_-42.xml.bak", "other.xml", "source_unknown.xml")) {
            File(directory, name).createNewFile()
        }
        val anime = mockk<AnimeSourceManager>()
        val manga = mockk<MangaSourceManager>()
        val context = mockk<Context>()
        val preferences = mockk<SharedPreferences>()
        every { anime.getAll() } returns emptyList()
        every { manga.getCatalogueSources() } returns emptyList()
        every { context.dataDir } returns dataDir
        every { context.getSharedPreferences("source_-42", Context.MODE_PRIVATE) } returns preferences
        every { preferences.all } returns mutableMapOf("password" to "sample")
        val creator = PreferenceBackupCreator(anime, manga, mockk<PreferenceStore>(), context)
        val source = creator.createSource(BackupOptions.complete().privateSettings).single()
        assertEquals("source_-42", source.sourceKey)
        assertEquals(BackupPreference("password", StringPreferenceValue("sample")), source.prefs.single())
        verify(exactly = 1) { context.getSharedPreferences(any(), any()) }
    }

    @Test fun completeAppBackupIncludesCredentialsAndExplicitOptOutExcludesThem() {
        val store = mockk<PreferenceStore>()
        val secret = Preference.privateKey("track_token_1")
        every { store.getAll() } returns mapOf("pref_theme" to "Dark", secret to "sample")
        val creator = PreferenceBackupCreator(null, null, store)
        val public = creator.createApp(includePrivatePreferences = false)
        assertEquals(listOf(BackupPreference("pref_theme", StringPreferenceValue("Dark"))), public)
        assertFalse(BackupPreferencePolicy.containsPrivateSettings(public, emptyList()))
        val complete = creator.createApp(includePrivatePreferences = BackupOptions.complete().privateSettings)
        assertTrue(BackupPreferencePolicy.containsPrivateSettings(complete, emptyList()))
        assertEquals(StringPreferenceValue("sample"), complete.single { it.key == secret }.value)
    }

    @Test fun automaticTrustCannotReturnThroughAnOlderBackup() {
        assertTrue(BackupPreferencePolicy.isRetired("automatically_trust_extensions"))
        assertFalse(BackupPreferencePolicy.isPortable("automatically_trust_extensions"))
    }

    @Test fun retiredRemoteBackupSettingsStayOutOfPortableBackups() {
        assertFalse(BackupPreferencePolicy.isPortable("cloud_backup_interval_hours"))
        assertFalse(BackupPreferencePolicy.isPortable("cloud_backup_keep_copies"))
        assertFalse(BackupPreferencePolicy.isPortable(Preference.appStateKey("cloud_backup_enabled")))
        assertFalse(BackupPreferencePolicy.isPortable(Preference.appStateKey("cloud_backup_device_name")))
    }

    @Test fun portableSettingsSurviveADeviceMove() {
        assertTrue(BackupPreferencePolicy.isPortable("pref_theme"))
        assertTrue(BackupPreferencePolicy.isPortable(Preference.privateKey("track_token_1")))
        assertTrue(BackupPreferencePolicy.isPortable(Preference.appStateKey("has_filters_toggle_state")))
    }

    @Test fun localStateAndDatabaseIdBasedProfilesStayOnTheOriginalDevice() {
        assertFalse(BackupPreferencePolicy.isPortable(Preference.appStateKey("storage_dir")))
        assertFalse(BackupPreferencePolicy.isPortable(Preference.appStateKey("discovery_hidden_resume")))
        assertFalse(BackupPreferencePolicy.isPortable(Preference.appStateKey("trusted_extensions")))
        assertFalse(BackupPreferencePolicy.isPortable(Preference.privateKey("anime4k_episode_profile_1_12")))
        assertFalse(BackupPreferencePolicy.isPortable(Preference.privateKey("anime4k_calibration_gpu")))
    }

    @Test fun retiredGestureSettingsCannotReturnFromAnOlderBackup() {
        for (key in listOf(
            "back_tap_enabled",
            "back_tap_haptic",
            "back_tap_sensitivity",
            "back_tap_action_Reader",
            Preference.appStateKey("back_tap_calibration"),
        )) {
            assertTrue(BackupPreferencePolicy.isRetired(key))
            assertFalse(BackupPreferencePolicy.isPortable(key))
        }
        assertFalse(BackupPreferencePolicy.isRetired("reader_tap"))
        assertTrue(BackupPreferencePolicy.isPortable("player_longpress_action"))
    }

    @Test fun cleanupDeletesOnlyRetiredKeysWithoutReadingTheirDifferentValueTypes() {
        val store = mockk<PreferenceStore>()
        val calibrationKey = Preference.appStateKey("back_tap_calibration")
        every { store.getAll() } returns mapOf(
            "back_tap_enabled" to true,
            "back_tap_action_Player" to "PlayPause",
            calibrationKey to 1.2f,
            "reader_tap" to true,
            "pref_theme" to "Dark",
        )
        val removed = mutableSetOf<String>()
        val handle = mockk<Preference<String>>(relaxed = true)
        every { store.getString(any(), any()) } answers {
            removed.add(firstArg())
            handle
        }
        BackupPreferencePolicy.removeRetired(store)
        assertEquals(setOf("back_tap_enabled", "back_tap_action_Player", calibrationKey), removed)
        verify(exactly = 3) { handle.delete() }
        verify(exactly = 0) { handle.get() }
    }

    @Test fun retiredArtworkPreferencesCannotReturnThroughBackup() {
        val keys = setOf(
            "nyanime_title_artwork_automatic",
            Preference.privateKey("fanart_personal_key"),
            Preference.appStateKey("title_artwork_choices_v1"),
            Preference.appStateKey("title_artwork_metadata_v1"),
        )
        keys.forEach { key ->
            assertTrue(BackupPreferencePolicy.isRetired(key))
            assertFalse(BackupPreferencePolicy.isPortable(key))
        }
        val store = mockk<PreferenceStore>()
        every { store.getAll() } returns (keys.associateWith { "retired" } + ("pref_theme" to "Dark"))
        val handle = mockk<Preference<String>>(relaxed = true)
        every { store.getString(any(), any()) } returns handle
        BackupPreferencePolicy.removeRetired(store)
        keys.forEach { verify(exactly = 1) { store.getString(it, any()) } }
        verify(exactly = 0) { store.getString("pref_theme", any()) }
        verify(exactly = 4) { handle.delete() }
    }
}
