package eu.kanade.tachiyomi.di

import android.app.ActivityManager
import android.app.Application
import androidx.core.content.getSystemService
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import com.eygraber.sqldelight.androidx.driver.AndroidxSqliteDatabaseType
import com.eygraber.sqldelight.androidx.driver.FileProvider
import data.History
import data.Mangas
import dataanime.Animehistory
import dataanime.Animes
import dataanime.Episodes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.data.AnimeUpdateStrategyColumnAdapter
import tachiyomi.data.Database
import tachiyomi.data.DateColumnAdapter
import tachiyomi.data.FetchTypeColumnAdapter
import tachiyomi.data.MangaUpdateStrategyColumnAdapter
import tachiyomi.data.MemoColumnAdapter
import tachiyomi.data.StringListColumnAdapter
import tachiyomi.data.handlers.anime.AndroidAnimeDatabaseHandler
import tachiyomi.data.handlers.manga.AndroidMangaDatabaseHandler
import tachiyomi.mi.data.AnimeDatabase

internal class NyanimeDatabases(
    val manga: Database,
    val anime: AnimeDatabase,
    val mangaHandler: AndroidMangaDatabaseHandler,
    val animeHandler: AndroidAnimeDatabaseHandler,
    private val mangaDriver: SqlDriver,
    private val animeDriver: SqlDriver,
) {
    suspend fun awaitReady() = withContext(Dispatchers.IO) {
        mangaDriver.executeQuery(null, "SELECT 1", { QueryResult.Value(Unit) }, 0).await()
        animeDriver.executeQuery(null, "SELECT 1", { QueryResult.Value(Unit) }, 0).await()
    }
}

internal fun createNyanimeDatabases(
    app: Application,
    recoveryOnly: Boolean = false,
    recoveryWrites: Boolean = false,
): NyanimeDatabases {
    val readers = if (app.getSystemService<ActivityManager>()?.isLowRamDevice == true) 1 else 2
    val mangaDriver = createLibraryDriver(
        AndroidxSqliteDatabaseType.FileProvider(app, "tachiyomi.db"),
        Database.Schema, "tachiyomi.db", readers, recoveryOnly, recoveryWrites,
    )
    val animeDriver = createLibraryDriver(
        AndroidxSqliteDatabaseType.FileProvider(app, "tachiyomi.animedb"),
        AnimeDatabase.Schema, "tachiyomi.animedb", readers, recoveryOnly, recoveryWrites,
    )
    val manga = Database(
        driver = mangaDriver,
        historyAdapter = History.Adapter(last_readAdapter = DateColumnAdapter),
        mangasAdapter = Mangas.Adapter(
            genreAdapter = StringListColumnAdapter,
            update_strategyAdapter = MangaUpdateStrategyColumnAdapter,
        ),
    )
    val anime = AnimeDatabase(
        driver = animeDriver,
        animehistoryAdapter = Animehistory.Adapter(last_seenAdapter = DateColumnAdapter),
        animesAdapter = Animes.Adapter(
            genreAdapter = StringListColumnAdapter,
            update_strategyAdapter = AnimeUpdateStrategyColumnAdapter,
            fetch_typeAdapter = FetchTypeColumnAdapter,
            memoAdapter = MemoColumnAdapter,
        ),
        episodesAdapter = Episodes.Adapter(memoAdapter = MemoColumnAdapter),
    )
    return NyanimeDatabases(
        manga = manga,
        anime = anime,
        mangaHandler = AndroidMangaDatabaseHandler(manga, mangaDriver, Dispatchers.IO.limitedParallelism(readers)),
        animeHandler = AndroidAnimeDatabaseHandler(anime, animeDriver, Dispatchers.IO.limitedParallelism(readers)),
        mangaDriver = mangaDriver,
        animeDriver = animeDriver,
    )
}
