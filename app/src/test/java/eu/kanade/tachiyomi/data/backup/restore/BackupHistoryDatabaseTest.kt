package eu.kanade.tachiyomi.data.backup.restore

import app.cash.sqldelight.Query
import app.cash.sqldelight.SuspendingTransacter
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import data.History
import data.Mangas
import dataanime.Animehistory
import dataanime.Animes
import dataanime.Episodes
import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.entries.manga.interactor.UpdateManga
import eu.kanade.tachiyomi.data.backup.create.BackupLibrarySelection
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.create.creators.AnimeBackupCreator
import eu.kanade.tachiyomi.data.backup.create.creators.MangaBackupCreator
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.backup.models.BackupAnimeHistory
import eu.kanade.tachiyomi.data.backup.models.BackupChapter
import eu.kanade.tachiyomi.data.backup.models.BackupEpisode
import eu.kanade.tachiyomi.data.backup.models.BackupHistory
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.restore.restorers.AnimeRestorer
import eu.kanade.tachiyomi.data.backup.restore.restorers.MangaRestorer
import eu.kanade.tachiyomi.data.discovery.SqlEpisodeEndingCueStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.data.AnimeUpdateStrategyColumnAdapter
import tachiyomi.data.Database
import tachiyomi.data.DateColumnAdapter
import tachiyomi.data.FetchTypeColumnAdapter
import tachiyomi.data.MangaUpdateStrategyColumnAdapter
import tachiyomi.data.MemoColumnAdapter
import tachiyomi.data.StringListColumnAdapter
import tachiyomi.data.category.anime.AnimeCategoryRepositoryImpl
import tachiyomi.data.category.manga.MangaCategoryRepositoryImpl
import tachiyomi.data.entries.anime.AnimeRepositoryImpl
import tachiyomi.data.entries.manga.MangaRepositoryImpl
import tachiyomi.data.handlers.anime.AndroidAnimeDatabaseHandler
import tachiyomi.data.handlers.manga.AndroidMangaDatabaseHandler
import tachiyomi.data.items.chapter.ChapterRepositoryImpl
import tachiyomi.data.items.episode.EpisodeRepositoryImpl
import tachiyomi.data.track.anime.AnimeTrackRepositoryImpl
import tachiyomi.data.track.manga.MangaTrackRepositoryImpl
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.entries.anime.interactor.AnimeFetchInterval
import tachiyomi.domain.entries.anime.interactor.GetAnimeByUrlAndSourceId
import tachiyomi.domain.entries.anime.interactor.GetAnimeFavorites
import tachiyomi.domain.entries.manga.interactor.GetMangaByUrlAndSourceId
import tachiyomi.domain.entries.manga.interactor.GetMangaFavorites
import tachiyomi.domain.entries.manga.interactor.MangaFetchInterval
import tachiyomi.domain.items.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import tachiyomi.domain.track.manga.interactor.InsertMangaTrack
import tachiyomi.mi.data.AnimeDatabase
import java.util.concurrent.Executors
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext

class BackupHistoryDatabaseTest {
    @Test
    fun `reading history notifies an active subscriber only after the driver commits the restore`() = runBlocking {
        verifyRestoreNotification(video = false)
    }

    @Test
    fun `viewing history notifies an active subscriber only after the driver commits the restore`() = runBlocking {
        verifyRestoreNotification(video = true)
    }

    private suspend fun verifyRestoreNotification(video: Boolean) = withTimeout(15_000) {
        Executors.newSingleThreadExecutor().asCoroutineDispatcher().use { writer ->
            JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { videoDriver ->
                JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { bookDriver ->
                    AnimeDatabase.Schema.create(videoDriver).await()
                    Database.Schema.create(bookDriver).await()
                    val driver = DispatchingDriver(if (video) videoDriver else bookDriver, writer)
                    val fixture = if (video) Fixture(driver, bookDriver) else Fixture(videoDriver, driver)
                    val events = mutableListOf<Boolean>()
                    val listener = Query.Listener { events.add(driver.currentTransaction() == null) }
                    val table = if (video) "animehistory" else "history"
                    driver.addListener(table, listener = listener)
                    try {
                        val backup = sample()
                        val selection = if (video) {
                            backup.copy(backupManga = emptyList())
                        } else {
                            backup.copy(backupAnime = emptyList())
                        }
                        fixture.restore(selection)
                        assertEquals(listOf(true), events)
                    } finally {
                        driver.removeListener(table, listener = listener)
                    }
                }
            }
        }
    }

    /** Like the Android driver, dispatch the outer transaction and inherit its connection in nested calls. */
    private class DispatchingDriver(
        delegate: SqlDriver,
        private val writer: CoroutineDispatcher,
    ) : SqlDriver by delegate, SuspendingTransacter.TransactionDispatcher {
        private class Owner(val thread: Thread) : AbstractCoroutineContextElement(Key) {
            companion object Key : CoroutineContext.Key<Owner>
        }

        override suspend fun <R> dispatch(transaction: suspend () -> R): R {
            val owner = coroutineContext[Owner]
            if (owner == null) {
                return withContext(writer) { withContext(Owner(Thread.currentThread())) { transaction() } }
            }
            check(owner.thread === Thread.currentThread()) { "Nested write left the driver's transaction thread" }
            return transaction()
        }
    }

    @Test
    fun `manual history-only export keeps just the referenced parts and never replaces local state`() = runBlocking {
        val historyOnly = BackupOptions.fromBooleanArray(BackupOptions(chapters = false).asBooleanArray())
        val partial = withDatabase {
            restore(sample())
            val before = export(BackupOptions.complete())
            val metadata = export(historyOnly.copy(history = false))
            assertTrue(metadata.backupAnime.single().history.isEmpty())
            assertTrue(metadata.backupAnime.single().episodes.isEmpty())
            assertTrue(metadata.backupManga.single().history.isEmpty())
            assertTrue(metadata.backupManga.single().chapters.isEmpty())
            val partial = export(historyOnly)
            val video = partial.backupAnime.single()
            val book = partial.backupManga.single()
            assertEquals(listOf(BackupAnimeHistory("/1", SEEN)), video.history)
            assertEquals(listOf(BackupHistory("/1", SEEN, 25_000)), book.history)
            assertEquals(
                BackupEpisode("/1", "First", episodeNumber = 1F, sourceOrder = 2).toEpisodeImpl(),
                video.episodes.single().toEpisodeImpl(),
            )
            assertEquals(0L, video.episodes.single().endingDurationMs)
            assertEquals(listOf(BackupChapter("/1", "First", chapterNumber = 1F, sourceOrder = 2)), book.chapters)
            restore(partial)
            val after = export(BackupOptions())
            val oldEpisode = before.backupAnime.single().episodes.first { it.url == "/1" }
            val newEpisode = after.backupAnime.single().episodes.first { it.url == "/1" }
            assertEquals(oldEpisode.toEpisodeImpl(), newEpisode.toEpisodeImpl())
            assertEquals(300_000L, newEpisode.endingDurationMs)
            assertEquals(before.backupManga.single().chapters, after.backupManga.single().chapters)
            assertEquals(2, after.backupAnime.single().episodes.size)
            assertEquals(2, after.backupManga.single().chapters.size)
            partial
        }
        withDatabase {
            repeat(2) { restore(partial) }
            val next = export(BackupOptions())
            assertEquals(partial.backupAnime.single().history, next.backupAnime.single().history)
            assertEquals(partial.backupManga.single().history, next.backupManga.single().history)
            assertEquals("First", next.backupAnime.single().episodes.single().name)
            assertEquals("First", next.backupManga.single().chapters.single().name)
            for (disabled in listOf(historyOnly.copy(history = false), historyOnly.copy(readEntries = false))) {
                val filtered = export(disabled)
                assertTrue(filtered.backupAnime.isEmpty())
                assertTrue(filtered.backupManga.isEmpty())
            }
        }
    }

    @Test
    fun `old archives containing only URLs recover active history but never cleared events`() = runBlocking {
        withDatabase {
            val old = sample()
            old.backupAnime.single().episodes = emptyList()
            old.backupManga.single().chapters = emptyList()
            repeat(2) { restore(old) }
            val recovered = export(BackupOptions())
            assertEquals("/1", recovered.backupAnime.single().episodes.single().url)
            assertEquals("/1", recovered.backupManga.single().chapters.single().url)
            assertEquals(SEEN, recovered.backupAnime.single().history.single().lastRead)
            assertEquals(SEEN, recovered.backupManga.single().history.single().lastRead)
            assertEquals(25_000L, recovered.backupManga.single().history.single().readDuration)
        }
    }

    @Test
    fun `favorite date survives merging with either a cached title or a stale backup`() = runBlocking {
        withDatabase {
            fun entry(favorite: Boolean, date: Long, version: Long) = Backup(
                backupAnime = listOf(
                    BackupAnime(4, "/a", "Video", favorite = favorite, dateAdded = date, version = version),
                ),
                backupManga = listOf(
                    BackupManga(8, "/m", "Book", favorite = favorite, dateAdded = date, version = version),
                ),
            )
            suspend fun verify(date: Long) {
                val backup = export(BackupOptions(readEntries = false))
                assertEquals(date, backup.backupAnime.single().dateAdded)
                assertEquals(date, backup.backupManga.single().dateAdded)
            }
            restore(entry(false, 0, 1))
            restore(entry(true, SEEN, 2))
            verify(SEEN)
            restore(entry(false, 0, 1))
            verify(SEEN)
            restore(entry(true, SEEN + 1, 3))
            verify(SEEN + 1)
            restore(entry(true, Long.MAX_VALUE, 4))
            verify(SEEN + 1)
        }
    }

    private fun sample() = Backup(
        backupAnime = listOf(
            BackupAnime(
                4,
                "/a",
                "Video",
                favorite = false,
                episodes = listOf(
                    BackupEpisode(
                        "/1", "First", episodeNumber = 1F, sourceOrder = 2, seen = true, bookmark = true,
                        lastSecondSeen = 280_000, totalSeconds = 300_000, version = 9, fillermark = true,
                        endingStartMs = 290_000, endingEndMs = 299_000, endingDurationMs = 300_000,
                        memo = """{"key":1}""".encodeToByteArray(), customTitle = "Mine", previewUrl = "/preview",
                    ),
                    BackupEpisode("/2", "Second"),
                ),
                history = listOf(BackupAnimeHistory("/1", SEEN), BackupAnimeHistory("/2", 0)),
            ),
        ),
        backupManga = listOf(
            BackupManga(
                8,
                "/m",
                "Book",
                favorite = false,
                chapters = listOf(
                    BackupChapter(
                        "/1",
                        "First",
                        chapterNumber = 1F,
                        sourceOrder = 2,
                        bookmark = true,
                        read = true,
                        lastPageRead = 7,
                        version = 6,
                    ),
                    BackupChapter("/2", "Second"),
                ),
                history = listOf(BackupHistory("/1", SEEN, 25_000), BackupHistory("/2", 0, 13_000)),
            ),
        ),
    )

    private suspend fun <T> withDatabase(block: suspend Fixture.() -> T): T {
        return JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { videoDriver ->
            JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { bookDriver ->
                AnimeDatabase.Schema.create(videoDriver).await()
                Database.Schema.create(bookDriver).await()
                Fixture(videoDriver, bookDriver).block()
            }
        }
    }

    private class Fixture(videoDriver: SqlDriver, bookDriver: SqlDriver) {
        private val videos = AndroidAnimeDatabaseHandler(
            AnimeDatabase(
                videoDriver,
                Animehistory.Adapter(DateColumnAdapter),
                Animes.Adapter(
                    StringListColumnAdapter,
                    AnimeUpdateStrategyColumnAdapter,
                    FetchTypeColumnAdapter,
                    MemoColumnAdapter,
                ),
                Episodes.Adapter(MemoColumnAdapter),
            ),
            videoDriver,
        )
        private val books = AndroidMangaDatabaseHandler(
            Database(
                bookDriver,
                History.Adapter(DateColumnAdapter),
                Mangas.Adapter(StringListColumnAdapter, MangaUpdateStrategyColumnAdapter),
            ),
            bookDriver,
        )
        private val anime = AnimeRepositoryImpl(videos)
        private val manga = MangaRepositoryImpl(books)
        private val library = BackupLibrarySelection(
            anime,
            manga,
            GetAnimeFavorites(anime),
            GetMangaFavorites(manga),
            videos,
            books,
        )
        private val episodes = GetEpisodesByAnimeId(EpisodeRepositoryImpl(videos))
        private val chapters = GetChaptersByMangaId(ChapterRepositoryImpl(books))
        private val videoFetch = AnimeFetchInterval(episodes)
        private val bookFetch = MangaFetchInterval(chapters)
        private val videoTracks = AnimeTrackRepositoryImpl(videos)
        private val bookTracks = MangaTrackRepositoryImpl(books)
        private val videoCategories = GetAnimeCategories(AnimeCategoryRepositoryImpl(videos))
        private val bookCategories = GetMangaCategories(MangaCategoryRepositoryImpl(books))
        private val cues = SqlEpisodeEndingCueStore(videos)
        private val restoreVideo = AnimeRestorer(
            videos, videoCategories, GetAnimeByUrlAndSourceId(anime), episodes, UpdateAnime(anime, videoFetch),
            GetAnimeTracks(videoTracks), InsertAnimeTrack(videoTracks), cues, videoFetch,
        )
        private val restoreBook = MangaRestorer(
            books,
            bookCategories,
            GetMangaByUrlAndSourceId(manga),
            chapters,
            UpdateManga(manga, bookFetch),
            GetMangaTracks(bookTracks),
            InsertMangaTrack(bookTracks),
            bookFetch,
        )

        suspend fun restore(backup: Backup) {
            restoreVideo.restoreBatch(backup.backupAnime, emptyList(), emptyMap())
            restoreBook.restoreBatch(backup.backupManga, emptyList())
        }

        @OptIn(ExperimentalSerializationApi::class)
        suspend fun export(options: BackupOptions): Backup {
            val titles = library.anime(options, null, emptyList(), emptyList())
            val volumes = library.manga(options, emptyList(), emptyList())
            val backup = Backup(
                backupAnime = AnimeBackupCreator(videos, videoCategories, cues)(titles, options),
                backupManga = MangaBackupCreator(books, bookCategories)(volumes, options),
            )
            return ProtoBuf.decodeFromByteArray(
                Backup.serializer(),
                ProtoBuf.encodeToByteArray(Backup.serializer(), backup),
            )
        }
    }

    private companion object {
        const val SEEN = 1_760_000_000_000L
    }
}
