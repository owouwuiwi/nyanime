package eu.kanade.tachiyomi.data.interests

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import data.History
import data.Mangas
import dataanime.Animehistory
import dataanime.Animes
import dataanime.Episodes
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.source.CatalogueSource
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import tachiyomi.data.AnimeUpdateStrategyColumnAdapter
import tachiyomi.data.Database
import tachiyomi.data.DateColumnAdapter
import tachiyomi.data.FetchTypeColumnAdapter
import tachiyomi.data.MangaUpdateStrategyColumnAdapter
import tachiyomi.data.MemoColumnAdapter
import tachiyomi.data.StringListColumnAdapter
import tachiyomi.data.handlers.anime.AndroidAnimeDatabaseHandler
import tachiyomi.data.handlers.manga.AndroidMangaDatabaseHandler
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.mi.data.AnimeDatabase
import java.time.Clock

class LocalInterestSignalsTest {
    private val video = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    private val manga = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    private val incognito = MutableStateFlow(false)
    private val disabled = MutableStateFlow(emptySet<String>())
    private val privateSources = MutableStateFlow(emptySet<String>())
    private val otherMangaLanguages = MutableStateFlow(false)
    private val languages = MutableStateFlow(setOf("it"))
    private var explicitLanguages = false
    private val engine = mockk<AnimeSource> {
        every { id } returns 7L
        every { lang } returns "it"
    }
    private val reader = mockk<CatalogueSource> {
        every { id } returns 8L
        every { lang } returns "it"
    }
    private val registered = MutableStateFlow(listOf(engine))
    private val extensions = MutableStateFlow(listOf(videoExtension(adult = false)))

    @Volatile private var now = 500L
    private lateinit var signals: LocalInterestSignals

    @BeforeEach
    fun prepare() = runBlocking {
        AnimeDatabase.Schema.create(video).await()
        Database.Schema.create(manga).await()
        val anime = AnimeDatabase(
            video,
            Animehistory.Adapter(DateColumnAdapter),
            Animes.Adapter(
                StringListColumnAdapter,
                AnimeUpdateStrategyColumnAdapter,
                FetchTypeColumnAdapter,
                MemoColumnAdapter,
            ),
            Episodes.Adapter(MemoColumnAdapter),
        )
        val books = Database(
            manga,
            History.Adapter(DateColumnAdapter),
            Mangas.Adapter(StringListColumnAdapter, MangaUpdateStrategyColumnAdapter),
        )
        val mangaExtension = mockk<MangaExtension.Installed> {
            every { sources } returns listOf(reader)
            every { pkgName } returns "test.reader"
            every { isNsfw } returns false
        }
        val sourceLanguages = preference(languages)
        every { sourceLanguages.isSet() } answers { explicitLanguages }
        signals = LocalInterestSignals(
            AndroidAnimeDatabaseHandler(anime, video),
            AndroidMangaDatabaseHandler(books, manga),
            mockk<AnimeSourceManager> {
                every { isInitialized } returns MutableStateFlow(true)
                every { sources } returns registered
                every { get(sourceKey = any()) } answers {
                    registered.value.firstOrNull { it.id == firstArg<Long>() }
                }
            },
            // The property and getCatalogueSources() share a JVM name but return different types.
            object : MangaSourceManager by mockk<MangaSourceManager>() {
                override val isInitialized = MutableStateFlow(true)
                override val catalogueSources = MutableStateFlow(listOf(reader))
                override fun get(sourceKey: Long) = reader.takeIf { it.id == sourceKey }
            },
            mockk<AnimeExtensionManager> { every { installedExtensionsFlow } returns extensions },
            mockk<MangaExtensionManager> {
                every { installedExtensionsFlow } returns MutableStateFlow(listOf(mangaExtension))
            },
            mockk<SourcePreferences> {
                every { enabledLanguages() } returns sourceLanguages
                every { disabledAnimeSources() } returns preference(disabled)
                every { disabledMangaSources() } returns preference(MutableStateFlow(emptySet()))
                every { incognitoAnimeExtensions() } returns preference(privateSources)
                every { incognitoMangaExtensions() } returns preference(MutableStateFlow(emptySet()))
            },
            mockk<BasePreferences> { every { incognitoMode() } returns preference(incognito) },
            mockk<Clock> { every { millis() } answers { now } },
            mockk<UiPreferences> { every { showMangaInOtherLanguages() } returns preference(otherMangaLanguages) },
        )
    }

    @AfterEach
    fun close() {
        video.close()
        manga.close()
    }

    @Test
    fun oneSignalPerWorkExcludesBriefVisitsInvalidMetadataAndFutureEvents() = runBlocking {
        insertVideos()
        insertManga()
        val rows = withTimeout(10_000) { signals.observe().first() }
        assertEquals(
            listOf(
                InterestSignal(InterestMedia.VIDEO, 1, 7, listOf("Action", "Mystery"), 300, 400, true),
                InterestSignal(InterestMedia.MANGA, 1, 8, listOf("Adventure"), null, 390, false),
                InterestSignal(InterestMedia.VIDEO, 4, 7, listOf("Drama"), null, 380, false),
            ),
            rows,
        )
    }

    @Test
    fun duplicateEditionsCountOnlyOnceAndDoNotReappearAsSuggestions() = runBlocking {
        insertVideos()
        insertManga()
        video.execute(null, "UPDATE animes SET url = '/c', favorite = 1, date_added = 350 WHERE _id = 3", 0).await()
        video.execute(null, "UPDATE animes SET url = '/c', source = 9 WHERE _id = 5", 0).await()
        manga.execute(null, "UPDATE mangas SET url = '/a' WHERE _id = 2", 0).await()
        val rows = withTimeout(10_000) { signals.observe().first() }
        val merged = rows.single { it.media == InterestMedia.VIDEO && it.entryId == 4L }
        assertEquals(350L, merged.favoriteAt)
        assertEquals(380L, merged.engagedAt)
        assertEquals(listOf("Drama"), merged.genres)
        assertEquals(setOf(3L), merged.otherIds)
        assertEquals(3, rows.size)
        val profile = InterestProfile.build(rows, InterestPreferences(enabled = true), 500)
        val engine = HomeRecommender(profile) { _, _, _ -> true }
        listOf(
            InterestEntry(InterestMedia.VIDEO, 7, 3),
            InterestEntry(InterestMedia.VIDEO, 7, 4),
            InterestEntry(InterestMedia.MANGA, 8, 2),
        ).forEach { assertFalse(engine.allowsCandidate(it, emptyList(), saved = false)) }
        assertTrue(engine.allowsCandidate(InterestEntry(InterestMedia.VIDEO, 9, 5), emptyList(), saved = false))
    }

    @Test
    fun aDuplicateCanVetoSensitiveContentEvenWhenItHasNoActivity() = runBlocking {
        insertVideos()
        insertManga()
        video.execute(null, "UPDATE animes SET url = '/c', genre = '18+' WHERE _id = 3", 0).await()
        manga.execute(null, "UPDATE mangas SET url = '/a', genre = '18+' WHERE _id = 2", 0).await()
        val rows = withTimeout(10_000) { signals.observe().first() }
        assertEquals(InterestMedia.VIDEO, rows.single().media)
        assertEquals(1L, rows.single().entryId)
    }

    @Test
    fun keepsOnlyTheMostRecentEligibleWorksAndRejectsFutureFavorites() = runBlocking {
        video.execute(
            null,
            """WITH RECURSIVE seq(id) AS (SELECT 1 UNION ALL SELECT id+1 FROM seq WHERE id < 600)
                INSERT INTO animes (_id,source,url,title,genre,favorite,date_added,status,initialized,
                viewer,episode_flags,cover_last_modified,season_flags,season_number,season_source_order,
                background_last_modified)
                SELECT id,7,'/'||id,'A','Action',1,id,0,1,0,0,0,0,0,0,0 FROM seq""",
            0,
        ).await()
        val rows = withTimeout(10_000) { signals.observe().first() }
        assertEquals(240, rows.size)
        assertEquals(500L, rows.first().entryId)
        assertEquals(261L, rows.last().entryId)
    }

    @Test
    fun sensitiveSeasonMetadataProtectsTheParentAndUntaggedFavoritesRemainKnown() = runBlocking {
        insertVideos()
        video.execute(null, "UPDATE animes SET genre='Fantasy, 18+' WHERE _id=2", 0).await()
        video.execute(null, "UPDATE animes SET genre=NULL WHERE _id=7", 0).await()
        val rows = withTimeout(10_000) { signals.observe().first() }
        assertEquals(listOf(7L, 4L), rows.map { it.entryId })
        assertTrue(rows.first().genres.isEmpty())
    }

    @Test
    fun manualSourceRulesAreInvalidatedEvenWhenTheHistoryIsEmpty() = runBlocking {
        val events = Channel<List<InterestSignal>>(Channel.UNLIMITED)
        val observer = launch { signals.observe().collect { events.send(it) } }
        try {
            withTimeout(10_000) {
                assertTrue(events.receive().isEmpty())
                assertTrue(signals.eligible(InterestMedia.VIDEO, 7, emptyList()))
                disabled.value = setOf("7")
                assertTrue(events.receive().isEmpty())
                assertFalse(signals.eligible(InterestMedia.VIDEO, 7, emptyList()))
            }
        } finally {
            observer.cancelAndJoin()
        }
    }

    @Test
    fun sourceAndPrivacyChangesRevokeExistingRowsAndCandidateEligibility() = runBlocking {
        insertVideos()
        val events = Channel<List<InterestSignal>>(Channel.UNLIMITED)
        val observer = launch { signals.observe().collect { events.send(it) } }
        try {
            withTimeout(10_000) {
                suspend fun expect(visible: Boolean) {
                    assertEquals(visible, events.receive().isNotEmpty())
                    assertEquals(visible, signals.eligible(InterestMedia.VIDEO, 7, listOf("Action")))
                }
                expect(true)
                assertFalse(signals.eligible(InterestMedia.VIDEO, 7, listOf("Action", "18+")))
                assertFalse(signals.eligible(InterestMedia.MANGA, 7, listOf("Action")))
                incognito.value = true
                expect(false)
                incognito.value = false
                expect(true)
                disabled.value = setOf("7")
                expect(false)
                disabled.value = emptySet()
                expect(true)
                privateSources.value = setOf("test.video")
                expect(false)
                privateSources.value = emptySet()
                expect(true)
                registered.value = emptyList()
                expect(false)
                registered.value = listOf(engine)
                expect(true)
                extensions.value = listOf(videoExtension(adult = true))
                expect(false)
            }
        } finally {
            observer.cancelAndJoin()
        }
    }

    @Test
    fun aRunningSubscriptionAcceptsActivityAfterItsInitialClockSnapshot() = runBlocking {
        insertVideos()
        val events = Channel<List<InterestSignal>>(Channel.UNLIMITED)
        val observer = launch { signals.observe().collect { events.send(it) } }
        try {
            withTimeout(10_000) {
                assertEquals(2, events.receive().size)
                now = 1_000L
                video.notifyListeners("animes")
                val latest = events.receive().first()
                assertEquals(5L, latest.entryId)
                assertEquals(990L, latest.favoriteAt)
            }
        } finally {
            observer.cancelAndJoin()
        }
    }

    @Test
    fun aNewSeasonCannotRestoreForgottenGenresOrCompletionFromAnOlderSeason() = runBlocking {
        insertVideos()
        video.execute(null, "UPDATE animes SET genre='Old season' WHERE _id=2", 0).await()
        video.execute(null, "UPDATE animes SET parent_id=1, genre='New season' WHERE _id=4", 0).await()
        video.execute(null, "UPDATE animehistory SET last_seen=470 WHERE episode_id=14", 0).await()
        for (after in listOf(0L, 400L)) {
            val rows = withTimeout(10_000) { signals.observe(after).first() }
            val work = rows.single { it.entryId == 1L }
            assertEquals(listOf("Action", "Mystery", "New season"), work.genres)
            assertFalse(work.completed)
            assertEquals(if (after == 0L) 300L else null, work.favoriteAt)
            assertEquals(470L, work.engagedAt)
        }
    }

    @Test
    fun completionBelongsToTheCurrentChapterAndNotAnOldOne() = runBlocking {
        insertManga()
        manga.execute(null, "UPDATE chapters SET manga_id=1 WHERE _id=12", 0).await()
        manga.execute(null, "UPDATE history SET last_read=350,time_read=30000 WHERE chapter_id=12", 0).await()
        for (after in listOf(0L, 350L)) {
            val work = withTimeout(10_000) { signals.observe(after).first() }.single()
            assertFalse(work.completed)
            assertEquals(390L, work.engagedAt)
        }
    }

    @Test
    fun otherLanguagesCannotOverrideAnExplicitSourceSelection() = runBlocking {
        every { reader.lang } returns "en"
        explicitLanguages = true
        otherMangaLanguages.value = true
        insertManga()
        withTimeout(10_000) {
            for (selection in listOf(emptySet(), setOf("it"))) {
                languages.value = selection
                assertTrue(signals.observe().first().isEmpty())
            }
            languages.value = setOf("en")
            assertEquals(8L, signals.observe().first().single().sourceId)
        }
    }

    @Test
    fun aMangaSourceUsesTheSameLanguageSwitchAsTheHome() = runBlocking {
        every { reader.lang } returns "en"
        insertManga()
        val events = Channel<List<InterestSignal>>(Channel.UNLIMITED)
        val observer = launch { signals.observe().collect { events.send(it) } }
        try {
            withTimeout(10_000) {
                assertTrue(events.receive().isEmpty())
                otherMangaLanguages.value = true
                assertEquals(8L, events.receive().single().sourceId)
                otherMangaLanguages.value = false
                assertTrue(events.receive().isEmpty())
            }
        } finally {
            observer.cancelAndJoin()
        }
    }

    private suspend fun insertVideos() {
        video.execute(
            null,
            """INSERT INTO animes (_id,source,url,title,genre,parent_id,favorite,date_added,status,initialized,
                viewer,episode_flags,cover_last_modified,season_flags,season_number,season_source_order,
                background_last_modified) VALUES
                (1,7,'/a','A','Action, action, Mystery',NULL,1,300,0,1,0,0,0,0,0,0,0),
                (2,7,'/s','S','Action',1,0,0,0,1,0,0,0,0,0,0,0),
                (3,7,'/b','B','Comedy',NULL,0,0,0,1,0,0,0,0,0,0,0),
                (4,7,'/c','C','Drama',NULL,0,0,0,1,0,0,0,0,0,0,0),
                (5,7,'/d','D','Drama',NULL,1,990,0,1,0,0,0,0,0,0,0),
                (6,7,'/e','E','Drama, 18+',NULL,1,499,0,1,0,0,0,0,0,0,0),
                (7,7,'/f','F',' , 12, https://test.example',NULL,1,498,0,1,0,0,0,0,0,0,0)""",
            0,
        ).await()
        video.execute(
            null,
            """INSERT INTO episodes (_id,anime_id,url,name,seen,bookmark,last_second_seen,total_seconds,
                episode_number,source_order,date_fetch,date_upload,fillermark) VALUES
                (11,2,'/1','A',1,0,110000,120000,1,1,0,0,0),(12,2,'/2','B',0,0,5000,900000,2,2,0,0,0),
                (13,3,'/3','C',0,0,1000,900000,1,1,0,0,0),(14,4,'/4','D',0,0,40000,120000,1,1,0,0,0)""",
            0,
        ).await()
        video.execute(
            null,
            "INSERT INTO animehistory (episode_id,last_seen) VALUES (11,400),(12,490),(13,410),(14,380)",
            0,
        ).await()
    }

    private suspend fun insertManga() {
        manga.execute(
            null,
            """INSERT INTO mangas (_id,source,url,title,genre,favorite,date_added,status,initialized,viewer,
                chapter_flags,cover_last_modified) VALUES
                (1,8,'/a','A','Adventure',0,0,0,1,0,0,0),(2,8,'/b','B','Action',0,0,0,1,0,0,0)""",
            0,
        ).await()
        manga.execute(
            null,
            """INSERT INTO chapters (_id,manga_id,url,name,read,bookmark,last_page_read,chapter_number,
                source_order,date_fetch,date_upload) VALUES
                (11,1,'/a','A',0,0,3,1,1,0,0),(12,2,'/b','B',1,0,7,1,1,0,0)""",
            0,
        ).await()
        manga.execute(
            null,
            "INSERT INTO history (chapter_id,last_read,time_read) VALUES (11,390,30000),(12,450,1000)",
            0,
        ).await()
    }

    private fun videoExtension(adult: Boolean) = mockk<AnimeExtension.Installed> {
        every { sources } returns listOf(engine)
        every { pkgName } returns "test.video"
        every { isNsfw } returns adult
    }

    private fun <T> preference(values: MutableStateFlow<T>): Preference<T> = mockk {
        every { get() } answers { values.value }
        every { changes() } returns values
    }
}
