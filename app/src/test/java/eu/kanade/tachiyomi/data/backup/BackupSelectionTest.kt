package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.data.backup.create.BackupLibrarySelection
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.backup.models.BackupHiddenResume
import eu.kanade.tachiyomi.data.backup.models.BackupHiddenResumeState
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.models.BackupReleaseSubscription
import eu.kanade.tachiyomi.data.backup.restore.RestoreOptions
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.interactor.GetAnimeFavorites
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.repository.AnimeRepository

class BackupSelectionTest {
    @Test
    fun settingsOnlySkipLibraryQueriesEvenWhenProgressAndSubscriptionsExist() = runBlocking {
        val library = BackupLibrarySelection(mockk(), mockk(), mockk(), mockk(), mockk(), mockk())
        val options = BackupOptions(libraryEntries = false)
        val subscriptions = listOf(
            BackupReleaseSubscription("ANIME", 7, "/show", "all"),
            BackupReleaseSubscription("MANGA", 8, "/book", "all"),
        )
        val hidden = BackupHiddenResumeState(listOf(BackupHiddenResume(7, "/show")))
        assertTrue(library.anime(options, hidden, subscriptions, emptyList()).isEmpty())
        assertTrue(library.manga(options, subscriptions, emptyList()).isEmpty())
    }

    @Test
    fun aFollowedAndHiddenFavoriteLoadsItsSeasonsOnce() = runBlocking {
        val series = Anime.create().copy(id = 3, source = 7, url = "/show", fetchType = FetchType.Seasons)
        val repository = mockk<AnimeRepository> {
            coEvery { getAnimeByUrlAndSourceId(series.url, series.source) } returns series
            coEvery { getAnimeSeasonsById(series.id) } returns emptyList()
        }
        val favorites = mockk<GetAnimeFavorites> { coEvery { await() } returns listOf(series) }
        val library = BackupLibrarySelection(repository, mockk(), favorites, mockk(), mockk(), mockk())
        val hidden = BackupHiddenResumeState(listOf(BackupHiddenResume(7, "/show")))
        val subscriptions = listOf(BackupReleaseSubscription("ANIME", 7, "/show", "all"))
        val result = library.anime(BackupOptions(readEntries = false), hidden, subscriptions, emptyList())
        assertEquals(listOf(series), result)
        coVerify(exactly = 1) { repository.getAnimeSeasonsById(series.id) }
    }

    @Test
    fun extensionOnlySelectionRoundTripsWithoutEnablingPrivateSettings() {
        val none = BackupOptions.fromBooleanArray(BooleanArray(BackupOptions().asBooleanArray().size))
        assertFalse(none.canCreate())
        val selected = none.copy(extensions = true)
        assertTrue(selected.canCreate())
        assertFalse(selected.privateSettings)
        assertEquals(selected, BackupOptions.fromBooleanArray(selected.asBooleanArray()))
    }

    @Test
    fun progressCountsOneCategoryStepAndOnlyTheRequestedRecords() {
        val backup = Backup(
            isLegacy = false,
            backupAnime = listOf(BackupAnime(source = 7, url = "/show")),
            backupManga = listOf(BackupManga(source = 8, url = "/book")),
        )
        val none = RestoreOptions.fromBooleanArray(BooleanArray(RestoreOptions().asBooleanArray().size))
        assertEquals(0, none.workUnits(backup))
        assertEquals(1, none.copy(categories = true).workUnits(backup))
        assertEquals(3, none.copy(categories = true, libraryEntries = true).workUnits(backup))
        assertEquals(6, RestoreOptions().workUnits(backup))
    }
}
