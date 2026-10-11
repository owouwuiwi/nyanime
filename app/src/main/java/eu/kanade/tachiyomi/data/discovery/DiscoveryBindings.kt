package eu.kanade.tachiyomi.data.discovery

import android.app.Application
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ClassKey
import dev.zacsweers.metro.IntoMap
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.entries.anime.model.toSAnime
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.data.interests.HomeInterests
import eu.kanade.tachiyomi.data.interests.InterestStore
import eu.kanade.tachiyomi.data.interests.LocalInterestSignals
import eu.kanade.tachiyomi.data.library.anime.AnimeRefreshSchedule
import eu.kanade.tachiyomi.data.track.AnimeMangaContinuity
import eu.kanade.tachiyomi.data.track.ContinuityIdentityCache
import eu.kanade.tachiyomi.data.track.ContinuitySourcePolicy
import eu.kanade.tachiyomi.data.track.MangaAnimeContinuity
import eu.kanade.tachiyomi.di.DatabaseAccess
import eu.kanade.tachiyomi.di.resolve
import eu.kanade.tachiyomi.network.NetworkHelper
import nyanime.extension.internal.layerEpisodeUpdate
import nyanime.extension.internal.layerSeasonUpdate
import tachiyomi.data.discovery.CachedAnimeCatalogRepository
import tachiyomi.data.discovery.DiscoveryDatabase
import tachiyomi.data.discovery.SqlDiscoveryStore
import tachiyomi.domain.discovery.AnimeCatalogCache
import tachiyomi.domain.discovery.AnimeCatalogRemote
import tachiyomi.domain.discovery.AnimeCatalogRepository
import tachiyomi.domain.discovery.AnimeSourceLinkRepository
import tachiyomi.domain.source.anime.service.AnimeSourceManager

internal interface DiscoveryBindings {
    val app: Application

    val databaseAccess: DatabaseAccess

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(eu.kanade.tachiyomi.data.search.SmartTitleSearch::class)
    fun provideSmartTitleSearch(): Any = eu.kanade.tachiyomi.data.search.SmartTitleSearch(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(tachiyomi.domain.search.TitleSearch::class)
    fun provideTitleSearch(): Any = resolve<eu.kanade.tachiyomi.data.search.SmartTitleSearch>()

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(HomeInterests::class)
    fun provideHomeInterests(): Any = HomeInterests(InterestStore(app), resolve(), LocalInterestSignals())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(DiscoveryDatabase::class)
    fun provideDiscoveryDatabase(): Any {
        check(!databaseAccess.recoveryOnly) { "Recovery cannot open the discovery database" }
        return DiscoveryDatabase(AndroidSqliteDriver(DiscoveryDatabase.Schema, app, "discovery.db"))
    }

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(SqlDiscoveryStore::class)
    fun provideSqlDiscoveryStore(): Any = SqlDiscoveryStore(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeCatalogCache::class)
    fun provideAnimeCatalogCache(): Any = PrivateDiscoveryCache(resolve<SqlDiscoveryStore>(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeSourceLinkRepository::class)
    fun provideAnimeSourceLinkRepository(): Any = resolve<SqlDiscoveryStore>()

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeCatalogRemote::class)
    fun provideAnimeCatalogRemote(): Any {
        val client = resolve<NetworkHelper>().apiClient
        return tachiyomi.domain.discovery.FailoverAnimeCatalogRemote(
            AnilistCatalogRemote(client, resolve()),
            KitsuCatalogRemote(client, resolve()),
        )
    }

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeCatalogRepository::class)
    fun provideAnimeCatalogRepository(): Any = CachedAnimeCatalogRepository(resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ExtensionHomeManifestReader::class)
    fun provideExtensionHomeManifestReader(): Any = ApkExtensionHomeManifestReader(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaHomeManifestReader::class)
    fun provideMangaHomeManifestReader(): Any = ApkMangaHomeManifestReader(app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaHomeRegistry::class)
    fun provideMangaHomeRegistry(): Any =
        MangaHomeRegistry(resolve(), resolve(), resolve(), resolve(), resolve(), resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaHomeService::class)
    fun provideMangaHomeService(): Any = MangaHomeService(resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ContinuityIdentityCache::class)
    fun provideContinuityIdentityCache(): Any = ContinuityIdentityCache(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ContinuitySourcePolicy::class)
    fun provideContinuitySourcePolicy(): Any = ContinuitySourcePolicy(resolve(), resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeMangaContinuity::class)
    fun provideAnimeMangaContinuity(): Any =
        AnimeMangaContinuity(resolve(), resolve(), resolve(), resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaAnimeContinuity::class)
    fun provideMangaAnimeContinuity(): Any =
        MangaAnimeContinuity(resolve(), resolve(), resolve(), resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ExtensionHomeRegistry::class)
    fun provideExtensionHomeRegistry(): Any =
        ExtensionHomeRegistry(resolve(), resolve(), resolve(), resolve(), resolve(), resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(tachiyomi.domain.discovery.SourceHomeCache::class)
    fun provideSourceHomeCache(): Any = tachiyomi.data.discovery.SqlSourceHomeCache(resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ExtensionHomeServices::class)
    fun provideExtensionHomeServices(): Any = ExtensionHomeServices(resolve(), resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(SourceHomeArtworkResolver::class)
    fun provideSourceHomeArtworkResolver(): Any {
        val manager = resolve<AnimeSourceManager>()
        return SourceHomeArtworkResolver(fetch = { anime ->
            val source = requireNotNull(manager.get(anime.source))
            val requested = anime.toSAnime()
            val details = if (anime.fetchType == FetchType.Seasons) {
                source.layerSeasonUpdate(requested, emptyList(), fetchDetails = true, fetchSeasons = false).anime
            } else {
                source.layerEpisodeUpdate(
                    requested,
                    emptyList(),
                    fetchDetails = true,
                    fetchEpisodes = false,
                ).anime
            }
            SourceHomeArtworkResolver.Artwork(details.thumbnail_url, details.background_url)
        })
    }

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(DiscoverySourceService::class)
    fun provideDiscoverySourceService(): Any =
        DiscoverySourceService(
            resolve(),
            resolve(),
            resolve(),
            resolve(),
            resolve(),
            resolve(),
            resolve(),
            resolve(),
            resolve(),
            resolve(),
        )

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(EpisodeEndingCueStore::class)
    fun provideEpisodeEndingCueStore(): Any = SqlEpisodeEndingCueStore(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(NearEndingCompletion::class)
    fun provideNearEndingCompletion(): Any =
        NearEndingCompletion(resolve(), resolve(), resolve(), resolve(), resolve(), resolve(), resolve(), app)

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ResumeEpisodeSelector::class)
    fun provideResumeEpisodeSelector(): Any = ResumeEpisodeSelector(resolve(), resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(DiscoveryPlaybackService::class)
    fun provideDiscoveryPlaybackService(): Any = DiscoveryPlaybackService(resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(tachiyomi.domain.discovery.CatalogSeriesEvidence::class)
    fun provideCatalogSeriesEvidence(): Any = tachiyomi.domain.discovery.CatalogSeriesEvidence(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(SmartSourceResolver::class)
    fun provideSmartSourceResolver(): Any =
        SmartSourceResolver(resolve(), resolve(), resolve(), resolve(), resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ResumeVisibility::class)
    fun provideResumeVisibility(): Any = ResumeVisibility(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeRefreshSchedule::class)
    fun provideAnimeRefreshSchedule(): Any = AnimeRefreshSchedule(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ContinueWatchingRefresher::class)
    fun provideContinueWatchingRefresher(): Any =
        ContinueWatchingRefresher(
            resolve(),
            resolve(),
            resolve(),
            resolve(),
            resolve(),
            resolve(),
            resolve(),
            resolve(),
            resolve(),
        )

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(LocalHomeSections::class)
    fun provideLocalHomeSections(): Any {
        return LocalHomeSections { resume, sourceId ->
            LocalHomeSectionProvider(
                resolve(),
                resolve(),
                resolve(),
                resolve(),
                resolve(),
                resolve(),
                resolve(),
                resolve(),
                resolve(),
                resolve(),
                resolve(),
                resolve(),
                resolve(),
                resume,
                sourceId,
                resolve(),
            )
        }
    }
}
