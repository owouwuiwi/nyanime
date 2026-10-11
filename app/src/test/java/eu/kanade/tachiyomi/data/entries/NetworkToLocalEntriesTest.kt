package eu.kanade.tachiyomi.data.entries

import app.cash.sqldelight.Query
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import data.History
import data.Mangas
import dataanime.Animehistory
import dataanime.Animes
import dataanime.Episodes
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.data.AnimeUpdateStrategyColumnAdapter
import tachiyomi.data.Database
import tachiyomi.data.DateColumnAdapter
import tachiyomi.data.FetchTypeColumnAdapter
import tachiyomi.data.MangaUpdateStrategyColumnAdapter
import tachiyomi.data.MemoColumnAdapter
import tachiyomi.data.StringListColumnAdapter
import tachiyomi.data.entries.anime.AnimeRepositoryImpl
import tachiyomi.data.entries.manga.MangaRepositoryImpl
import tachiyomi.data.handlers.anime.AndroidAnimeDatabaseHandler
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.handlers.manga.AndroidMangaDatabaseHandler
import tachiyomi.data.handlers.manga.MangaDatabaseHandler
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.mi.data.AnimeDatabase
import java.util.concurrent.atomic.AtomicInteger

class NetworkToLocalEntriesTest {
    private val video = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    private val book = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    private val videos = AndroidAnimeDatabaseHandler(
        AnimeDatabase(
            video,
            Animehistory.Adapter(DateColumnAdapter),
            Animes.Adapter(
                StringListColumnAdapter,
                AnimeUpdateStrategyColumnAdapter,
                FetchTypeColumnAdapter,
                MemoColumnAdapter,
            ),
            Episodes.Adapter(MemoColumnAdapter),
        ),
        video,
        queryDispatcher = Dispatchers.IO.limitedParallelism(1),
    )
    private val books = AndroidMangaDatabaseHandler(
        Database(
            book,
            History.Adapter(DateColumnAdapter),
            Mangas.Adapter(StringListColumnAdapter, MangaUpdateStrategyColumnAdapter),
        ),
        book,
        queryDispatcher = Dispatchers.IO.limitedParallelism(1),
    )
    private val manager = mockk<AnimeSourceManager>()
    private val anime = Anime.create().copy(source = 42, url = "/a", title = "A")
    private val manga = Manga.create().copy(source = 42, url = "/a", title = "A")

    @BeforeEach
    fun create() = runBlocking {
        AnimeDatabase.Schema.create(video).await()
        Database.Schema.create(book).await()
    }

    @AfterEach
    fun close() {
        video.close()
        book.close()
    }

    @Test
    fun concurrentFeedsResolveOneRowEvenWhenEveryInitialLookupMisses() = runBlocking {
        val count = 12
        val videoGate = MissGate(count)
        val bookGate = MissGate(count)
        val videoLookup = object : AnimeDatabaseHandler by videos {
            override suspend fun <T : Any> awaitOneOrNull(
                inTransaction: Boolean,
                block: suspend AnimeDatabase.() -> Query<T>,
            ) = videoGate.afterRead(videos.awaitOneOrNull(inTransaction, block))
        }
        val bookLookup = object : MangaDatabaseHandler by books {
            override suspend fun <T : Any> awaitOneOrNull(
                inTransaction: Boolean,
                block: suspend Database.() -> Query<T>,
            ) = bookGate.afterRead(books.awaitOneOrNull(inTransaction, block))
        }

        val ids = withTimeout(15_000) {
            List(count) { index ->
                async(Dispatchers.Default) {
                    val title = "Title $index"
                    val a = NetworkToLocalAnime(AnimeRepositoryImpl(videoLookup), manager)
                        .await(anime.copy(title = title))
                    val m = NetworkToLocalManga(MangaRepositoryImpl(bookLookup)).await(manga.copy(title = title))
                    assertEquals(title, a.title)
                    assertEquals(title, m.title)
                    a.id to m.id
                }
            }.awaitAll()
        }
        val oneVideo = videos.awaitList { animesQueries.getAllAnime() }.single()
        val oneBook = books.awaitList { mangasQueries.getAllManga() }.single()
        assertEquals(setOf(oneVideo._id to oneBook._id), ids.toSet())
        assertNotEquals(oneVideo._id, AnimeRepositoryImpl(videos).getOrInsertAnime(anime.copy(source = 88)).id)
        assertNotEquals(oneBook._id, MangaRepositoryImpl(books).getOrInsertManga(manga.copy(source = 88)).id)
    }

    @Test
    fun legacyDuplicatesPreferFavoritesThenRecentActivityWithoutDeletingRows() = runBlocking {
        val videoRepo = AnimeRepositoryImpl(videos)
        val bookRepo = MangaRepositoryImpl(books)
        val resolveVideo = NetworkToLocalAnime(videoRepo, manager)
        val resolveBook = NetworkToLocalManga(bookRepo)
        val firstVideo = videoRepo.insertAnime(anime)
        val firstBook = bookRepo.insertManga(manga)
        val secondVideo = videoRepo.insertAnime(anime)
        val secondBook = bookRepo.insertManga(manga)
        assertEquals(firstVideo, resolveVideo.await(anime).id)
        assertEquals(firstBook, resolveBook.await(manga).id)

        video.execute(
            null,
            """INSERT INTO episodes (_id,anime_id,url,name,seen,bookmark,last_second_seen,total_seconds,
                episode_number,source_order,date_fetch,date_upload,fillermark) VALUES
                (91,$firstVideo,'/1','A',0,0,0,90000,1,1,0,0,0),
                (92,$secondVideo,'/1','A',0,0,45000,90000,1,1,0,0,0)""",
            0,
        ).await()
        book.execute(
            null,
            """INSERT INTO chapters (_id,manga_id,url,name,read,bookmark,last_page_read,
                chapter_number,source_order,date_fetch,date_upload) VALUES
                (81,$firstBook,'/1','A',0,0,0,1,1,0,0),
                (82,$secondBook,'/1','A',1,0,0,1,1,0,0)""",
            0,
        ).await()
        assertEquals(secondVideo, resolveVideo.await(anime).id)
        assertEquals(secondBook, resolveBook.await(manga).id)
        video.execute(null, "INSERT INTO animehistory(episode_id,last_seen) VALUES (91,500),(92,200)", 0).await()
        book.execute(
            null,
            "INSERT INTO history(chapter_id,last_read,time_read) VALUES (81,500,0),(82,200,0)",
            0,
        ).await()
        assertEquals(firstVideo, resolveVideo.await(anime).id)
        assertEquals(firstBook, resolveBook.await(manga).id)

        val favoriteVideo = videoRepo.insertAnime(anime.copy(favorite = true, title = "Favorite"))
        val favoriteBook = bookRepo.insertManga(manga.copy(favorite = true, title = "Favorite"))
        val a = resolveVideo.await(anime)
        val m = resolveBook.await(manga)
        assertEquals(favoriteVideo, a.id)
        assertEquals(favoriteBook, m.id)
        assertEquals("Favorite", a.title)
        assertEquals("Favorite", m.title)
        assertEquals(3, videos.awaitList { animesQueries.getAllAnime() }.size)
        assertEquals(3, books.awaitList { mangasQueries.getAllManga() }.size)
    }

    /** Release the reads together, outside the DB dispatcher, before any writer can start. */
    private class MissGate(count: Int) {
        private val remaining = AtomicInteger(count)
        private val ready = CompletableDeferred<Unit>()

        suspend fun <T> afterRead(value: T?): T? {
            if (value == null) {
                if (remaining.decrementAndGet() == 0) ready.complete(Unit)
                ready.await()
            }
            return value
        }
    }
}
