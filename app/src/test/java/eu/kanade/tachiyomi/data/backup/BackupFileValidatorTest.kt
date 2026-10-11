package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupAnimeSource
import eu.kanade.tachiyomi.data.backup.models.BackupSource
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.source.anime.model.StubAnimeSource
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.model.StubMangaSource
import tachiyomi.domain.source.manga.service.MangaSourceManager

class BackupFileValidatorTest {
    @Test
    fun `restore keeps numeric source names and resolves id placeholders from the same source`() {
        val anime = mockk<AnimeSourceManager> {
            every { get(42) } returns null
            every { get(73) } returns null
            every { getOrStub(73) } returns StubAnimeSource(73, "en", "Anime source 73")
            every { getOrStub(7) } returns StubAnimeSource(7, "en", "Different anime source")
        }
        val manga = mockk<MangaSourceManager> {
            every { get(51) } returns null
            every { get(80) } returns null
            every { getOrStub(80) } returns StubMangaSource(80, "en", "Manga source 80")
            every { getOrStub(9) } returns StubMangaSource(9, "en", "Different manga source")
        }
        val validator = BackupFileValidator(mockk(), anime, manga, mockk())
        val backup = Backup(
            backupSources = listOf(BackupSource("9", 51), BackupSource("", 80)),
            backupAnimeSources = listOf(BackupAnimeSource("7", 42), BackupAnimeSource("73", 73)),
        )

        assertEquals(
            listOf("9", "Manga source 80 (EN)", "7", "Anime source 73 (EN)"),
            validator.validate(backup).missingSources,
        )
        verify(exactly = 0) { manga.getOrStub(9) }
        verify(exactly = 0) { anime.getOrStub(7) }
    }
}
