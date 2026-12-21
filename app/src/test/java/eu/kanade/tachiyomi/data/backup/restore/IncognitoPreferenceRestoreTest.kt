package eu.kanade.tachiyomi.data.backup.restore

import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.data.backup.models.BackupPreference
import eu.kanade.tachiyomi.data.backup.models.StringPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.StringSetPreferenceValue
import eu.kanade.tachiyomi.data.backup.restore.restorers.PreferenceRestorer
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore.InMemoryPreference
import tachiyomi.core.common.preference.PreferenceStore

class IncognitoPreferenceRestoreTest {
    private val store = mockk<PreferenceStore>()
    private val preferences = SourcePreferences(store)
    private val restorer = PreferenceRestorer(mockk(), mockk(), mockk(), store, reschedule = false)

    private fun local(key: String, vararg packages: String) {
        every { store.getStringSet(key, any()) } returns InMemoryPreference(key, packages.toSet(), emptySet())
    }

    @Test
    fun `restore combines both lists independently but replaces ordinary source sets`() = runBlocking {
        local("incognito_anime_extensions", "video.local", "both")
        local("incognito_manga_extensions", "book.local")
        local("pinned_catalogues", "old")
        val backup = listOf(
            BackupPreference("incognito_anime_extensions", StringSetPreferenceValue(setOf("video.imported", "both"))),
            BackupPreference("incognito_manga_extensions", StringSetPreferenceValue(setOf("book.imported"))),
            BackupPreference("pinned_catalogues", StringSetPreferenceValue(setOf("new"))),
        )
        repeat(2) { assertTrue(restorer.restoreApp(backup, null, null).isEmpty()) }
        assertEquals(setOf("video.local", "video.imported", "both"), preferences.incognitoAnimeExtensions().get())
        assertEquals(setOf("book.local", "book.imported"), preferences.incognitoMangaExtensions().get())
        assertEquals(setOf("new"), preferences.pinnedMangaSources().get())
    }

    @Test
    fun `empty and mistyped values cannot clear a private extension`() = runBlocking {
        local("incognito_anime_extensions", "video.local")
        local("incognito_manga_extensions", "book.local")
        val backup = listOf(
            BackupPreference("incognito_anime_extensions", StringSetPreferenceValue(emptySet())),
            BackupPreference("incognito_manga_extensions", StringPreferenceValue("")),
        )
        assertEquals(listOf("incognito_manga_extensions"), restorer.restoreApp(backup, null, null))
        assertEquals(setOf("video.local"), preferences.incognitoAnimeExtensions().get())
        assertEquals(setOf("book.local"), preferences.incognitoMangaExtensions().get())
        verify(exactly = 0) { store.getString(any(), any()) }
    }
}
