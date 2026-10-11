package eu.kanade.tachiyomi.di

import android.app.Application
import aniyomi.core.common.torrent.TorrentServerApi
import aniyomi.core.common.torrent.TorrentServerUtils
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ClassKey
import dev.zacsweers.metro.IntoMap
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.data.cache.AnimeBackgroundCache
import eu.kanade.tachiyomi.data.cache.AnimeCoverCache
import eu.kanade.tachiyomi.data.cache.ChapterCache
import eu.kanade.tachiyomi.data.cache.MangaCoverCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadProvider
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadCache
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadProvider
import eu.kanade.tachiyomi.data.saver.ImageSaver
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.repeat.RepeatSessions
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.network.JavaScriptEngine
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.NetworkPreferences
import eu.kanade.tachiyomi.source.anime.AndroidAnimeSourceManager
import eu.kanade.tachiyomi.source.manga.AndroidMangaSourceManager
import eu.kanade.tachiyomi.ui.player.ExternalIntents
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import nl.adaptivity.xmlutil.XmlDeclMode.Charset
import nl.adaptivity.xmlutil.core.XmlVersion
import nl.adaptivity.xmlutil.serialization.XML
import tachiyomi.core.common.storage.AndroidStorageFolderProvider
import tachiyomi.data.Database
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.handlers.manga.MangaDatabaseHandler
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.domain.storage.service.StorageManager
import tachiyomi.mi.data.AnimeDatabase
import tachiyomi.source.local.entries.anime.LocalAnimeFetchTypeManager
import tachiyomi.source.local.image.anime.LocalAnimeBackgroundManager
import tachiyomi.source.local.image.anime.LocalAnimeCoverManager
import tachiyomi.source.local.image.anime.LocalEpisodeThumbnailManager
import tachiyomi.source.local.image.manga.LocalMangaCoverManager
import tachiyomi.source.local.io.anime.LocalAnimeSourceFileSystem
import tachiyomi.source.local.io.manga.LocalMangaSourceFileSystem

internal interface AppBindings {
    val app: Application

    val databaseAccess: DatabaseAccess

    @Provides
    @SingleIn(AppScope::class)
    fun libraryDatabases(app: Application, databaseAccess: DatabaseAccess): NyanimeDatabases =
        createNyanimeDatabases(app, databaseAccess.recoveryOnly, databaseAccess.recoveryWrites)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(RepeatSessions::class)
    fun provideRepeatSessions(): Any = RepeatSessions(app, resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(it.lorelore.nyanime.novel.NovelLibrary::class)
    fun provideNovelLibrary(): Any {
        return it.lorelore.nyanime.novel.NovelLibrary(
            app,
            onlineOpener = { book ->
                resolve<it.lorelore.nyanime.novel.source.NovelOnlineRepository>().open(book)
            },
        )
    }

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(it.lorelore.nyanime.novel.source.NovelSources::class)
    fun provideNovelSources(): Any {
        return it.lorelore.nyanime.novel.source.NovelSources(
            app,
            resolve(),
        )
    }

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(it.lorelore.nyanime.novel.NovelDownloadStore::class)
    fun provideNovelDownloadStore(): Any = it.lorelore.nyanime.novel.NovelDownloadStore(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(it.lorelore.nyanime.novel.download.NovelDownloads::class)
    fun provideNovelDownloads(): Any {
        return it.lorelore.nyanime.novel.download.NovelDownloads(
            app,
            resolve(),
            it.lorelore.nyanime.novel.NovelStore.shared(app),
        )
    }

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(it.lorelore.nyanime.novel.source.NovelOnlineRepository::class)
    fun provideNovelOnlineRepository(): Any {
        return it.lorelore.nyanime.novel.source.NovelOnlineRepository(
            app,
            resolve(),
            resolve(),
            resolve(),
            offlineOnly = {
                resolve<eu.kanade.domain.base.BasePreferences>().downloadedOnly().get()
            },
        )
    }

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(eu.kanade.tachiyomi.data.news.NewsRepository::class)
    fun provideNewsRepository(): Any = eu.kanade.tachiyomi.data.news.NewsRepository(app, resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(eu.kanade.tachiyomi.data.tv.TvServices::class)
    fun provideTvServices(): Any = eu.kanade.tachiyomi.data.tv.TvServices(app, resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(eu.kanade.tachiyomi.data.workinfo.WorkInfoPreferences::class)
    fun provideWorkInfoPreferences(): Any = eu.kanade.tachiyomi.data.workinfo.WorkInfoPreferences(resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(it.lorelore.nyanime.themes.ThemeChoices::class)
    fun provideThemeChoices(): Any = it.lorelore.nyanime.themes.ThemeChoices(resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(it.lorelore.nyanime.themes.AnimeThemesRepository::class)
    fun provideAnimeThemesRepository(): Any {
        val json = resolve<Json>()
        val preferences = resolve<eu.kanade.tachiyomi.data.workinfo.WorkInfoPreferences>()
        val http =
            eu.kanade.tachiyomi.data.workinfo.WorkInfoHttp(resolve<NetworkHelper>().client, json)
        return it.lorelore.nyanime.themes.AnimeThemesRepository(
            listOf(
                it.lorelore.nyanime.themes.AnimeThemesProvider(http),
                it.lorelore.nyanime.themes.JikanThemesProvider(http),
            ),
            eu.kanade.tachiyomi.data.workinfo.FileWorkInfoCache(
                java.io.File(app.cacheDir, "anime-themes-v1"),
                json,
            ),
            json,
            {
                preferences.consent().get() ==
                    eu.kanade.tachiyomi.data.workinfo.WorkInfoPreferences.ENABLED
            },
        )
    }

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(eu.kanade.tachiyomi.data.workinfo.WorkInfoRepository::class)
    fun provideWorkInfoRepository(): Any {
        val json = resolve<Json>()
        val preferences = resolve<eu.kanade.tachiyomi.data.workinfo.WorkInfoPreferences>()
        val http =
            eu.kanade.tachiyomi.data.workinfo.WorkInfoHttp(resolve<NetworkHelper>().client, json)
        return eu.kanade.tachiyomi.data.workinfo.WorkInfoRepository(
            providers =
            listOf(
                eu.kanade.tachiyomi.data.workinfo.AniListWorkInformation(
                    eu.kanade.tachiyomi.data.discovery.AnilistCatalogTransport(
                        resolve<NetworkHelper>()
                            .client
                            .newBuilder()
                            .cookieJar(okhttp3.CookieJar.NO_COOKIES)
                            .cache(null)
                            .build(),
                        json,
                    ),
                ),
                eu.kanade.tachiyomi.data.workinfo.TvMazeWorkInformation(http),
                eu.kanade.tachiyomi.data.workinfo.WikidataWorkInformation(http),
            ),
            cache =
            eu.kanade.tachiyomi.data.workinfo.FileWorkInfoCache(
                java.io.File(app.cacheDir, "work-info-v1"),
                json,
            ),
            json = json,
            enabled = {
                preferences.consent().get() ==
                    eu.kanade.tachiyomi.data.workinfo.WorkInfoPreferences.ENABLED
            },
        )
    }

    @Provides
    @IntoMap
    @ClassKey(Database::class)
    fun provideDatabase(databases: NyanimeDatabases): Any = databases.manga

    @Provides
    @IntoMap
    @ClassKey(AnimeDatabase::class)
    fun provideAnimeDatabase(databases: NyanimeDatabases): Any = databases.anime

    @Provides
    @IntoMap
    @ClassKey(MangaDatabaseHandler::class)
    fun provideMangaDatabaseHandler(databases: NyanimeDatabases): Any = databases.mangaHandler

    @Provides
    @IntoMap
    @ClassKey(AnimeDatabaseHandler::class)
    fun provideAnimeDatabaseHandler(databases: NyanimeDatabases): Any = databases.animeHandler

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(Json::class)
    fun provideJson(): Any {
        return Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
    }

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(XML::class)
    fun provideXML(): Any {
        return XML {
            defaultPolicy {
                ignoreUnknownChildren()
            }
            autoPolymorphic = true
            xmlDeclMode = Charset
            indent = 2
            xmlVersion = XmlVersion.XML10
        }
    }

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ProtoBuf::class)
    fun provideProtoBuf(): Any = ProtoBuf

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ChapterCache::class)
    fun provideChapterCache(): Any = ChapterCache(app, resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaCoverCache::class)
    fun provideMangaCoverCache(): Any = MangaCoverCache(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeCoverCache::class)
    fun provideAnimeCoverCache(): Any = AnimeCoverCache(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeBackgroundCache::class)
    fun provideAnimeBackgroundCache(): Any = AnimeBackgroundCache(app)

    @Provides
    @SingleIn(AppScope::class)
    fun provideNetworkHelper(preferences: NetworkPreferences): NetworkHelper = NetworkHelper(app, preferences)

    @Provides
    @IntoMap
    @ClassKey(NetworkHelper::class)
    fun exposeNetworkHelper(value: NetworkHelper): Any = value

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(JavaScriptEngine::class)
    fun provideJavaScriptEngine(): Any = JavaScriptEngine(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaSourceManager::class)
    fun provideMangaSourceManager(): Any {
        resolve<eu.kanade.tachiyomi.data.layer.MangaLayerRegistry>()
        return AndroidMangaSourceManager(app, resolve(), resolve())
    }

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeSourceManager::class)
    fun provideAnimeSourceManager(): Any {
        resolve<eu.kanade.tachiyomi.data.layer.MangaLayerRegistry>()
        return AndroidAnimeSourceManager(app, resolve(), resolve())
    }

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaExtensionManager::class)
    fun provideMangaExtensionManager(): Any = MangaExtensionManager(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(eu.kanade.tachiyomi.data.layer.MangaLayerRegistry::class)
    fun provideMangaLayerRegistry(): Any {
        return eu.kanade.tachiyomi.data.layer.MangaLayerRegistry(
            app, resolve(), resolve(), resolve<eu.kanade.tachiyomi.data.news.NewsRepository>().registry, resolve(),
        )
    }

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeExtensionManager::class)
    fun provideAnimeExtensionManager(): Any = AnimeExtensionManager(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaDownloadProvider::class)
    fun provideMangaDownloadProvider(): Any = MangaDownloadProvider(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaDownloadManager::class)
    fun provideMangaDownloadManager(): Any = MangaDownloadManager(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaDownloadCache::class)
    fun provideMangaDownloadCache(): Any = MangaDownloadCache(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeDownloadProvider::class)
    fun provideAnimeDownloadProvider(): Any = AnimeDownloadProvider(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeDownloadManager::class)
    fun provideAnimeDownloadManager(): Any = AnimeDownloadManager(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeDownloadCache::class)
    fun provideAnimeDownloadCache(): Any = AnimeDownloadCache(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(TrackerManager::class)
    fun provideTrackerManager(): Any = TrackerManager(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ImageSaver::class)
    fun provideImageSaver(): Any = ImageSaver(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AndroidStorageFolderProvider::class)
    fun provideAndroidStorageFolderProvider(): Any = AndroidStorageFolderProvider(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(LocalMangaSourceFileSystem::class)
    fun provideLocalMangaSourceFileSystem(): Any = LocalMangaSourceFileSystem(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(LocalMangaCoverManager::class)
    fun provideLocalMangaCoverManager(): Any = LocalMangaCoverManager(app, resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(LocalAnimeSourceFileSystem::class)
    fun provideLocalAnimeSourceFileSystem(): Any = LocalAnimeSourceFileSystem(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(LocalAnimeBackgroundManager::class)
    fun provideLocalAnimeBackgroundManager(): Any = LocalAnimeBackgroundManager(app, resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(LocalAnimeCoverManager::class)
    fun provideLocalAnimeCoverManager(): Any = LocalAnimeCoverManager(app, resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(LocalAnimeFetchTypeManager::class)
    fun provideLocalAnimeFetchTypeManager(): Any = LocalAnimeFetchTypeManager(app, resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(LocalEpisodeThumbnailManager::class)
    fun provideLocalEpisodeThumbnailManager(): Any = LocalEpisodeThumbnailManager(app, resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(StorageManager::class)
    fun provideStorageManager(): Any = StorageManager(app, resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ExternalIntents::class)
    fun provideExternalIntents(): Any = ExternalIntents()

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(TorrentServerApi::class)
    fun provideTorrentServerApi(): Any = TorrentServerApi(resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(TorrentServerUtils::class)
    fun provideTorrentServerUtils(): Any = TorrentServerUtils(resolve(), resolve())
}
