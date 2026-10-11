package eu.kanade.domain

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ClassKey
import dev.zacsweers.metro.IntoMap
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import kotlinx.serialization.json.Json
import tachiyomi.data.entries.merge.EntryMergeRepositoryImpl
import tachiyomi.domain.entries.merge.interactor.ObserveMergedEntry
import tachiyomi.domain.entries.merge.repository.EntryMergeRepository
import eu.kanade.domain.download.anime.interactor.DeleteEpisodeDownload
import eu.kanade.domain.download.manga.interactor.DeleteChapterDownload
import eu.kanade.domain.entries.anime.interactor.SetAnimeViewerFlags
import eu.kanade.domain.entries.anime.interactor.SyncRelatedAnimeWithSource
import eu.kanade.domain.entries.anime.interactor.SyncSeasonsWithSource
import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.entries.manga.interactor.GetExcludedScanlators
import eu.kanade.domain.entries.manga.interactor.SetExcludedScanlators
import eu.kanade.domain.entries.manga.interactor.SetMangaViewerFlags
import eu.kanade.domain.entries.manga.interactor.UpdateManga
import eu.kanade.domain.extension.anime.interactor.GetAnimeExtensionLanguages
import eu.kanade.domain.extension.anime.interactor.GetAnimeExtensionSources
import eu.kanade.domain.extension.anime.interactor.GetAnimeExtensionsByType
import eu.kanade.domain.extension.anime.interactor.TrustAnimeExtension
import eu.kanade.domain.extension.manga.interactor.GetExtensionSources
import eu.kanade.domain.extension.manga.interactor.GetMangaExtensionLanguages
import eu.kanade.domain.extension.manga.interactor.GetMangaExtensionsByType
import eu.kanade.domain.extension.manga.interactor.TrustMangaExtension
import eu.kanade.domain.items.chapter.interactor.GetAvailableScanlators
import eu.kanade.domain.items.chapter.interactor.SetReadStatus
import eu.kanade.domain.items.chapter.interactor.SyncChaptersWithSource
import eu.kanade.domain.items.episode.interactor.SetSeenStatus
import eu.kanade.domain.items.episode.interactor.SyncEpisodesWithSource
import eu.kanade.domain.source.anime.interactor.GetAnimeIncognitoState
import eu.kanade.domain.source.anime.interactor.GetAnimeSourcesWithFavoriteCount
import eu.kanade.domain.source.anime.interactor.GetEnabledAnimeSources
import eu.kanade.domain.source.anime.interactor.GetLanguagesWithAnimeSources
import eu.kanade.domain.source.anime.interactor.ToggleAnimeIncognito
import eu.kanade.domain.source.anime.interactor.ToggleAnimeSource
import eu.kanade.domain.source.anime.interactor.ToggleAnimeSourcePin
import eu.kanade.domain.source.interactor.SetMigrateSorting
import eu.kanade.domain.source.interactor.ToggleLanguage
import eu.kanade.domain.source.manga.interactor.GetEnabledMangaSources
import eu.kanade.domain.source.manga.interactor.GetLanguagesWithMangaSources
import eu.kanade.domain.source.manga.interactor.GetMangaIncognitoState
import eu.kanade.domain.source.manga.interactor.GetMangaSourcesWithFavoriteCount
import eu.kanade.domain.source.manga.interactor.ToggleExcludeFromMangaDataSaver
import eu.kanade.domain.source.manga.interactor.ToggleMangaIncognito
import eu.kanade.domain.source.manga.interactor.ToggleMangaSource
import eu.kanade.domain.source.manga.interactor.ToggleMangaSourcePin
import eu.kanade.domain.track.anime.interactor.AddAnimeTracks
import eu.kanade.domain.track.anime.interactor.RefreshAnimeTracks
import eu.kanade.domain.track.anime.interactor.SyncEpisodeProgressWithTrack
import eu.kanade.domain.track.anime.interactor.TrackEpisode
import eu.kanade.domain.track.manga.interactor.AddMangaTracks
import eu.kanade.domain.track.manga.interactor.RefreshMangaTracks
import eu.kanade.domain.track.manga.interactor.SyncChapterProgressWithTrack
import eu.kanade.domain.track.manga.interactor.TrackChapter
import eu.kanade.tachiyomi.di.resolve
import eu.kanade.tachiyomi.ui.player.utils.TrackSelect
import mihon.data.extension.anime.repository.AnimeExtensionStoreRepositoryImpl
import mihon.data.extension.anime.service.AnimeExtensionStoreService
import mihon.data.repository.manga.MangaExtensionRepoRepositoryImpl
import mihon.domain.extension.anime.interactor.AddAnimeExtensionStore
import mihon.domain.extension.anime.interactor.GetAnimeExtensionStoreCountAsFlow
import mihon.domain.extension.anime.interactor.GetAnimeExtensionStores
import mihon.domain.extension.anime.interactor.RemoveAnimeExtensionStore
import mihon.domain.extension.anime.interactor.UpdateAnimeExtensionStores
import mihon.domain.extension.anime.repository.AnimeExtensionStoreRepository
import mihon.domain.extensionrepo.manga.interactor.CreateMangaExtensionRepo
import mihon.domain.extensionrepo.manga.interactor.DeleteMangaExtensionRepo
import mihon.domain.extensionrepo.manga.interactor.GetMangaExtensionRepo
import mihon.domain.extensionrepo.manga.interactor.GetMangaExtensionRepoCount
import mihon.domain.extensionrepo.manga.interactor.ReplaceMangaExtensionRepo
import mihon.domain.extensionrepo.manga.interactor.UpdateMangaExtensionRepo
import mihon.domain.extensionrepo.manga.repository.MangaExtensionRepoRepository
import mihon.domain.extensionrepo.service.ExtensionRepoService
import mihon.domain.items.chapter.interactor.FilterChaptersForDownload
import mihon.domain.items.episode.interactor.FilterEpisodesForDownload
import mihon.domain.source.interactor.UpdateAnimeFromRemote
import mihon.domain.upcoming.anime.interactor.GetUpcomingAnime
import mihon.domain.upcoming.manga.interactor.GetUpcomingManga
import tachiyomi.data.category.anime.AnimeCategoryRepositoryImpl
import tachiyomi.data.category.manga.MangaCategoryRepositoryImpl
import tachiyomi.data.custombutton.CustomButtonRepositoryImpl
import tachiyomi.data.entries.anime.AnimeRelationRepositoryImpl
import tachiyomi.data.entries.anime.AnimeRepositoryImpl
import tachiyomi.data.entries.manga.MangaRepositoryImpl
import tachiyomi.data.history.anime.AnimeHistoryRepositoryImpl
import tachiyomi.data.history.manga.MangaHistoryRepositoryImpl
import tachiyomi.data.items.chapter.ChapterRepositoryImpl
import tachiyomi.data.items.episode.EpisodeRepositoryImpl
import tachiyomi.data.release.ReleaseServiceImpl
import tachiyomi.data.source.anime.AnimeSourceRepositoryImpl
import tachiyomi.data.source.anime.AnimeStubSourceRepositoryImpl
import tachiyomi.data.source.manga.MangaSourceRepositoryImpl
import tachiyomi.data.source.manga.MangaStubSourceRepositoryImpl
import tachiyomi.data.track.anime.AnimeTrackRepositoryImpl
import tachiyomi.data.track.manga.MangaTrackRepositoryImpl
import tachiyomi.data.updates.anime.AnimeUpdatesRepositoryImpl
import tachiyomi.data.updates.manga.MangaUpdatesRepositoryImpl
import tachiyomi.domain.category.anime.interactor.CreateAnimeCategoryWithName
import tachiyomi.domain.category.anime.interactor.DeleteAnimeCategory
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.anime.interactor.GetVisibleAnimeCategories
import tachiyomi.domain.category.anime.interactor.HideAnimeCategory
import tachiyomi.domain.category.anime.interactor.RenameAnimeCategory
import tachiyomi.domain.category.anime.interactor.ReorderAnimeCategory
import tachiyomi.domain.category.anime.interactor.ResetAnimeCategoryFlags
import tachiyomi.domain.category.anime.interactor.SetAnimeCategories
import tachiyomi.domain.category.anime.interactor.SetAnimeDisplayMode
import tachiyomi.domain.category.anime.interactor.SetSortModeForAnimeCategory
import tachiyomi.domain.category.anime.interactor.UpdateAnimeCategory
import tachiyomi.domain.category.anime.repository.AnimeCategoryRepository
import tachiyomi.domain.category.manga.interactor.CreateMangaCategoryWithName
import tachiyomi.domain.category.manga.interactor.DeleteMangaCategory
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.category.manga.interactor.GetVisibleMangaCategories
import tachiyomi.domain.category.manga.interactor.HideMangaCategory
import tachiyomi.domain.category.manga.interactor.RenameMangaCategory
import tachiyomi.domain.category.manga.interactor.ReorderMangaCategory
import tachiyomi.domain.category.manga.interactor.ResetMangaCategoryFlags
import tachiyomi.domain.category.manga.interactor.SetMangaCategories
import tachiyomi.domain.category.manga.interactor.SetMangaDisplayMode
import tachiyomi.domain.category.manga.interactor.SetSortModeForMangaCategory
import tachiyomi.domain.category.manga.interactor.UpdateMangaCategory
import tachiyomi.domain.category.manga.repository.MangaCategoryRepository
import tachiyomi.domain.custombuttons.interactor.CreateCustomButton
import tachiyomi.domain.custombuttons.interactor.DeleteCustomButton
import tachiyomi.domain.custombuttons.interactor.GetCustomButtons
import tachiyomi.domain.custombuttons.interactor.ReorderCustomButton
import tachiyomi.domain.custombuttons.interactor.ToggleFavoriteCustomButton
import tachiyomi.domain.custombuttons.interactor.UpdateCustomButton
import tachiyomi.domain.custombuttons.repository.CustomButtonRepository
import tachiyomi.domain.entries.anime.interactor.AnimeFetchInterval
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.interactor.GetAnimeByUrlAndSourceId
import tachiyomi.domain.entries.anime.interactor.GetAnimeFavorites
import tachiyomi.domain.entries.anime.interactor.GetAnimeWithEpisodesAndSeasons
import tachiyomi.domain.entries.anime.interactor.GetDuplicateLibraryAnime
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.interactor.GetRelatedAnime
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.interactor.ResetAnimeViewerFlags
import tachiyomi.domain.entries.anime.interactor.SetAnimeEpisodeFlags
import tachiyomi.domain.entries.anime.interactor.SetAnimeSeasonFlags
import tachiyomi.domain.entries.anime.repository.AnimeRelationRepository
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.entries.manga.interactor.GetDuplicateLibraryManga
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.interactor.GetMangaByUrlAndSourceId
import tachiyomi.domain.entries.manga.interactor.GetMangaFavorites
import tachiyomi.domain.entries.manga.interactor.GetMangaWithChapters
import tachiyomi.domain.entries.manga.interactor.MangaFetchInterval
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.entries.manga.interactor.ResetMangaViewerFlags
import tachiyomi.domain.entries.manga.interactor.SetMangaChapterFlags
import tachiyomi.domain.entries.manga.repository.MangaRepository
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.history.anime.interactor.GetNextEpisodes
import tachiyomi.domain.history.anime.interactor.RemoveAnimeHistory
import tachiyomi.domain.history.anime.interactor.UpsertAnimeHistory
import tachiyomi.domain.history.anime.repository.AnimeHistoryRepository
import tachiyomi.domain.history.manga.interactor.GetMangaHistory
import tachiyomi.domain.history.manga.interactor.GetNextChapters
import tachiyomi.domain.history.manga.interactor.GetTotalReadDuration
import tachiyomi.domain.history.manga.interactor.RemoveMangaHistory
import tachiyomi.domain.history.manga.interactor.UpsertMangaHistory
import tachiyomi.domain.history.manga.repository.MangaHistoryRepository
import tachiyomi.domain.items.chapter.interactor.GetChapter
import tachiyomi.domain.items.chapter.interactor.GetChapterByUrlAndMangaId
import tachiyomi.domain.items.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.items.chapter.interactor.SetMangaDefaultChapterFlags
import tachiyomi.domain.items.chapter.interactor.ShouldUpdateDbChapter
import tachiyomi.domain.items.chapter.interactor.UpdateChapter
import tachiyomi.domain.items.chapter.repository.ChapterRepository
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.items.episode.interactor.GetEpisodeByUrlAndAnimeId
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.interactor.SetAnimeDefaultEpisodeFlags
import tachiyomi.domain.items.episode.interactor.ShouldUpdateDbEpisode
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.items.season.interactor.GetAnimeSeasonsByParentId
import tachiyomi.domain.items.season.interactor.SetAnimeDefaultSeasonFlags
import tachiyomi.domain.items.season.interactor.ShouldUpdateDbSeason
import tachiyomi.domain.release.interactor.GetApplicationRelease
import tachiyomi.domain.release.service.ReleaseService
import tachiyomi.domain.source.anime.interactor.GetAnimeSourcesWithNonLibraryAnime
import tachiyomi.domain.source.anime.interactor.GetRemoteAnime
import tachiyomi.domain.source.anime.repository.AnimeSourceRepository
import tachiyomi.domain.source.anime.repository.AnimeStubSourceRepository
import tachiyomi.domain.source.manga.interactor.GetMangaSourcesWithNonLibraryManga
import tachiyomi.domain.source.manga.interactor.GetRemoteManga
import tachiyomi.domain.source.manga.repository.MangaSourceRepository
import tachiyomi.domain.source.manga.repository.MangaStubSourceRepository
import tachiyomi.domain.track.anime.interactor.DeleteAnimeTrack
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.GetTracksPerAnime
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import tachiyomi.domain.track.anime.repository.AnimeTrackRepository
import tachiyomi.domain.track.manga.interactor.DeleteMangaTrack
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import tachiyomi.domain.track.manga.interactor.GetTracksPerManga
import tachiyomi.domain.track.manga.interactor.InsertMangaTrack
import tachiyomi.domain.track.manga.repository.MangaTrackRepository
import tachiyomi.domain.updates.anime.interactor.GetAnimeUpdates
import tachiyomi.domain.updates.anime.repository.AnimeUpdatesRepository
import tachiyomi.domain.updates.manga.interactor.GetMangaUpdates
import tachiyomi.domain.updates.manga.repository.MangaUpdatesRepository

internal interface DomainBindings {
    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeCategoryRepository::class)
    fun provideAnimeCategoryRepository(): Any = AnimeCategoryRepositoryImpl(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnimeCategories::class)
    fun provideGetAnimeCategories(): Any = GetAnimeCategories(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetVisibleAnimeCategories::class)
    fun provideGetVisibleAnimeCategories(): Any = GetVisibleAnimeCategories(resolve())

    @Provides
    @IntoMap
    @ClassKey(ResetAnimeCategoryFlags::class)
    fun provideResetAnimeCategoryFlags(): Any = ResetAnimeCategoryFlags(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(SetAnimeDisplayMode::class)
    fun provideSetAnimeDisplayMode(): Any = SetAnimeDisplayMode(resolve())

    @Provides
    @IntoMap
    @ClassKey(SetSortModeForAnimeCategory::class)
    fun provideSetSortModeForAnimeCategory(): Any = SetSortModeForAnimeCategory(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(CreateAnimeCategoryWithName::class)
    fun provideCreateAnimeCategoryWithName(): Any = CreateAnimeCategoryWithName(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(RenameAnimeCategory::class)
    fun provideRenameAnimeCategory(): Any = RenameAnimeCategory(resolve())

    @Provides
    @IntoMap
    @ClassKey(ReorderAnimeCategory::class)
    fun provideReorderAnimeCategory(): Any = ReorderAnimeCategory(resolve())

    @Provides
    @IntoMap
    @ClassKey(UpdateAnimeCategory::class)
    fun provideUpdateAnimeCategory(): Any = UpdateAnimeCategory(resolve())

    @Provides
    @IntoMap
    @ClassKey(HideAnimeCategory::class)
    fun provideHideAnimeCategory(): Any = HideAnimeCategory(resolve())

    @Provides
    @IntoMap
    @ClassKey(DeleteAnimeCategory::class)
    fun provideDeleteAnimeCategory(): Any = DeleteAnimeCategory(resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaCategoryRepository::class)
    fun provideMangaCategoryRepository(): Any = MangaCategoryRepositoryImpl(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetMangaCategories::class)
    fun provideGetMangaCategories(): Any = GetMangaCategories(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetVisibleMangaCategories::class)
    fun provideGetVisibleMangaCategories(): Any = GetVisibleMangaCategories(resolve())

    @Provides
    @IntoMap
    @ClassKey(ResetMangaCategoryFlags::class)
    fun provideResetMangaCategoryFlags(): Any = ResetMangaCategoryFlags(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(SetMangaDisplayMode::class)
    fun provideSetMangaDisplayMode(): Any = SetMangaDisplayMode(resolve())

    @Provides
    @IntoMap
    @ClassKey(SetSortModeForMangaCategory::class)
    fun provideSetSortModeForMangaCategory(): Any = SetSortModeForMangaCategory(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(CreateMangaCategoryWithName::class)
    fun provideCreateMangaCategoryWithName(): Any = CreateMangaCategoryWithName(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(RenameMangaCategory::class)
    fun provideRenameMangaCategory(): Any = RenameMangaCategory(resolve())

    @Provides
    @IntoMap
    @ClassKey(ReorderMangaCategory::class)
    fun provideReorderMangaCategory(): Any = ReorderMangaCategory(resolve())

    @Provides
    @IntoMap
    @ClassKey(UpdateMangaCategory::class)
    fun provideUpdateMangaCategory(): Any = UpdateMangaCategory(resolve())

    @Provides
    @IntoMap
    @ClassKey(HideMangaCategory::class)
    fun provideHideMangaCategory(): Any = HideMangaCategory(resolve())

    @Provides
    @IntoMap
    @ClassKey(DeleteMangaCategory::class)
    fun provideDeleteMangaCategory(): Any = DeleteMangaCategory(resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeRepository::class)
    fun provideAnimeRepository(): Any = AnimeRepositoryImpl(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(EntryMergeRepository::class)
    fun provideEntryMergeRepository(): Any = EntryMergeRepositoryImpl(resolve(), Json { ignoreUnknownKeys = true })

    @Provides
    @IntoMap
    @ClassKey(ObserveMergedEntry::class)
    fun provideObserveMergedEntry(): Any = ObserveMergedEntry(resolve(), resolve(), resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetDuplicateLibraryAnime::class)
    fun provideGetDuplicateLibraryAnime(): Any = GetDuplicateLibraryAnime(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnimeFavorites::class)
    fun provideGetAnimeFavorites(): Any = GetAnimeFavorites(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetLibraryAnime::class)
    fun provideGetLibraryAnime(): Any = GetLibraryAnime(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnimeWithEpisodesAndSeasons::class)
    fun provideGetAnimeWithEpisodesAndSeasons(): Any = GetAnimeWithEpisodesAndSeasons(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnimeByUrlAndSourceId::class)
    fun provideGetAnimeByUrlAndSourceId(): Any = GetAnimeByUrlAndSourceId(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnime::class)
    fun provideGetAnime(): Any = GetAnime(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnimeSeasonsByParentId::class)
    fun provideGetAnimeSeasonsByParentId(): Any = GetAnimeSeasonsByParentId(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetNextEpisodes::class)
    fun provideGetNextEpisodes(): Any = GetNextEpisodes(resolve(), resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetUpcomingAnime::class)
    fun provideGetUpcomingAnime(): Any = GetUpcomingAnime(resolve())

    @Provides
    @IntoMap
    @ClassKey(ResetAnimeViewerFlags::class)
    fun provideResetAnimeViewerFlags(): Any = ResetAnimeViewerFlags(resolve())

    @Provides
    @IntoMap
    @ClassKey(SetAnimeEpisodeFlags::class)
    fun provideSetAnimeEpisodeFlags(): Any = SetAnimeEpisodeFlags(resolve())

    @Provides
    @IntoMap
    @ClassKey(SetAnimeSeasonFlags::class)
    fun provideSetAnimeSeasonFlags(): Any = SetAnimeSeasonFlags(resolve())

    @Provides
    @IntoMap
    @ClassKey(AnimeFetchInterval::class)
    fun provideAnimeFetchInterval(): Any = AnimeFetchInterval(resolve())

    @Provides
    @IntoMap
    @ClassKey(SetAnimeDefaultEpisodeFlags::class)
    fun provideSetAnimeDefaultEpisodeFlags(): Any = SetAnimeDefaultEpisodeFlags(resolve(), resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(SetAnimeDefaultSeasonFlags::class)
    fun provideSetAnimeDefaultSeasonFlags(): Any = SetAnimeDefaultSeasonFlags(resolve(), resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(SetAnimeViewerFlags::class)
    fun provideSetAnimeViewerFlags(): Any = SetAnimeViewerFlags(resolve())

    @Provides
    @IntoMap
    @ClassKey(NetworkToLocalAnime::class)
    fun provideNetworkToLocalAnime(): Any = NetworkToLocalAnime(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(UpdateAnime::class)
    fun provideUpdateAnime(): Any = UpdateAnime(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(SetAnimeCategories::class)
    fun provideSetAnimeCategories(): Any = SetAnimeCategories(resolve())

    @Provides
    @IntoMap
    @ClassKey(ShouldUpdateDbSeason::class)
    fun provideShouldUpdateDbSeason(): Any = ShouldUpdateDbSeason()

    @Provides
    @IntoMap
    @ClassKey(SyncSeasonsWithSource::class)
    fun provideSyncSeasonsWithSource(): Any =
        SyncSeasonsWithSource(resolve(), resolve(), resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeRelationRepository::class)
    fun provideAnimeRelationRepository(): Any = AnimeRelationRepositoryImpl(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetRelatedAnime::class)
    fun provideGetRelatedAnime(): Any = GetRelatedAnime(resolve())

    @Provides
    @IntoMap
    @ClassKey(SyncRelatedAnimeWithSource::class)
    fun provideSyncRelatedAnimeWithSource(): Any = SyncRelatedAnimeWithSource(resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaRepository::class)
    fun provideMangaRepository(): Any = MangaRepositoryImpl(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetDuplicateLibraryManga::class)
    fun provideGetDuplicateLibraryManga(): Any = GetDuplicateLibraryManga(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetMangaFavorites::class)
    fun provideGetMangaFavorites(): Any = GetMangaFavorites(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetLibraryManga::class)
    fun provideGetLibraryManga(): Any = GetLibraryManga(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetMangaWithChapters::class)
    fun provideGetMangaWithChapters(): Any = GetMangaWithChapters(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetMangaByUrlAndSourceId::class)
    fun provideGetMangaByUrlAndSourceId(): Any = GetMangaByUrlAndSourceId(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetManga::class)
    fun provideGetManga(): Any = GetManga(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetNextChapters::class)
    fun provideGetNextChapters(): Any = GetNextChapters(resolve(), resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetUpcomingManga::class)
    fun provideGetUpcomingManga(): Any = GetUpcomingManga(resolve())

    @Provides
    @IntoMap
    @ClassKey(ResetMangaViewerFlags::class)
    fun provideResetMangaViewerFlags(): Any = ResetMangaViewerFlags(resolve())

    @Provides
    @IntoMap
    @ClassKey(SetMangaChapterFlags::class)
    fun provideSetMangaChapterFlags(): Any = SetMangaChapterFlags(resolve())

    @Provides
    @IntoMap
    @ClassKey(MangaFetchInterval::class)
    fun provideMangaFetchInterval(): Any = MangaFetchInterval(resolve())

    @Provides
    @IntoMap
    @ClassKey(SetMangaDefaultChapterFlags::class)
    fun provideSetMangaDefaultChapterFlags(): Any {
        return SetMangaDefaultChapterFlags(
            resolve(),
            resolve(),
            resolve(),
        )
    }

    @Provides
    @IntoMap
    @ClassKey(SetMangaViewerFlags::class)
    fun provideSetMangaViewerFlags(): Any = SetMangaViewerFlags(resolve())

    @Provides
    @IntoMap
    @ClassKey(NetworkToLocalManga::class)
    fun provideNetworkToLocalManga(): Any = NetworkToLocalManga(resolve())

    @Provides
    @IntoMap
    @ClassKey(UpdateManga::class)
    fun provideUpdateManga(): Any = UpdateManga(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(SetMangaCategories::class)
    fun provideSetMangaCategories(): Any = SetMangaCategories(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetExcludedScanlators::class)
    fun provideGetExcludedScanlators(): Any = GetExcludedScanlators(resolve())

    @Provides
    @IntoMap
    @ClassKey(SetExcludedScanlators::class)
    fun provideSetExcludedScanlators(): Any = SetExcludedScanlators(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ReleaseService::class)
    fun provideReleaseService(): Any = ReleaseServiceImpl(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetApplicationRelease::class)
    fun provideGetApplicationRelease(): Any = GetApplicationRelease(resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeTrackRepository::class)
    fun provideAnimeTrackRepository(): Any = AnimeTrackRepositoryImpl(resolve())

    @Provides
    @IntoMap
    @ClassKey(TrackEpisode::class)
    fun provideTrackEpisode(): Any = TrackEpisode()

    @Provides
    @IntoMap
    @ClassKey(AddAnimeTracks::class)
    fun provideAddAnimeTracks(): Any = AddAnimeTracks(resolve(), resolve(), resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(RefreshAnimeTracks::class)
    fun provideRefreshAnimeTracks(): Any = RefreshAnimeTracks(resolve(), resolve(), resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(DeleteAnimeTrack::class)
    fun provideDeleteAnimeTrack(): Any = DeleteAnimeTrack(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetTracksPerAnime::class)
    fun provideGetTracksPerAnime(): Any = GetTracksPerAnime(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnimeTracks::class)
    fun provideGetAnimeTracks(): Any = GetAnimeTracks(resolve())

    @Provides
    @IntoMap
    @ClassKey(InsertAnimeTrack::class)
    fun provideInsertAnimeTrack(): Any = InsertAnimeTrack(resolve())

    @Provides
    @IntoMap
    @ClassKey(SyncEpisodeProgressWithTrack::class)
    fun provideSyncEpisodeProgressWithTrack(): Any = SyncEpisodeProgressWithTrack(resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaTrackRepository::class)
    fun provideMangaTrackRepository(): Any = MangaTrackRepositoryImpl(resolve())

    @Provides
    @IntoMap
    @ClassKey(TrackChapter::class)
    fun provideTrackChapter(): Any = TrackChapter()

    @Provides
    @IntoMap
    @ClassKey(AddMangaTracks::class)
    fun provideAddMangaTracks(): Any = AddMangaTracks(resolve(), resolve(), resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(RefreshMangaTracks::class)
    fun provideRefreshMangaTracks(): Any = RefreshMangaTracks(resolve(), resolve(), resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(DeleteMangaTrack::class)
    fun provideDeleteMangaTrack(): Any = DeleteMangaTrack(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetTracksPerManga::class)
    fun provideGetTracksPerManga(): Any = GetTracksPerManga(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetMangaTracks::class)
    fun provideGetMangaTracks(): Any = GetMangaTracks(resolve())

    @Provides
    @IntoMap
    @ClassKey(InsertMangaTrack::class)
    fun provideInsertMangaTrack(): Any = InsertMangaTrack(resolve())

    @Provides
    @IntoMap
    @ClassKey(SyncChapterProgressWithTrack::class)
    fun provideSyncChapterProgressWithTrack(): Any = SyncChapterProgressWithTrack(resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(EpisodeRepository::class)
    fun provideEpisodeRepository(): Any = EpisodeRepositoryImpl(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetEpisode::class)
    fun provideGetEpisode(): Any = GetEpisode(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetEpisodesByAnimeId::class)
    fun provideGetEpisodesByAnimeId(): Any = GetEpisodesByAnimeId(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetEpisodeByUrlAndAnimeId::class)
    fun provideGetEpisodeByUrlAndAnimeId(): Any = GetEpisodeByUrlAndAnimeId(resolve())

    @Provides
    @IntoMap
    @ClassKey(UpdateEpisode::class)
    fun provideUpdateEpisode(): Any = UpdateEpisode(resolve())

    @Provides
    @IntoMap
    @ClassKey(SetSeenStatus::class)
    fun provideSetSeenStatus(): Any = SetSeenStatus(resolve(), resolve(), resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(ShouldUpdateDbEpisode::class)
    fun provideShouldUpdateDbEpisode(): Any = ShouldUpdateDbEpisode()

    @Provides
    @IntoMap
    @ClassKey(SyncEpisodesWithSource::class)
    fun provideSyncEpisodesWithSource(): Any =
        SyncEpisodesWithSource(resolve(), resolve(), resolve(), resolve(), resolve(), resolve(), resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(FilterEpisodesForDownload::class)
    fun provideFilterEpisodesForDownload(): Any = FilterEpisodesForDownload(resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(ChapterRepository::class)
    fun provideChapterRepository(): Any = ChapterRepositoryImpl(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetChapter::class)
    fun provideGetChapter(): Any = GetChapter(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetChaptersByMangaId::class)
    fun provideGetChaptersByMangaId(): Any = GetChaptersByMangaId(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetChapterByUrlAndMangaId::class)
    fun provideGetChapterByUrlAndMangaId(): Any = GetChapterByUrlAndMangaId(resolve())

    @Provides
    @IntoMap
    @ClassKey(UpdateChapter::class)
    fun provideUpdateChapter(): Any = UpdateChapter(resolve())

    @Provides
    @IntoMap
    @ClassKey(SetReadStatus::class)
    fun provideSetReadStatus(): Any = SetReadStatus(resolve(), resolve(), resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(ShouldUpdateDbChapter::class)
    fun provideShouldUpdateDbChapter(): Any = ShouldUpdateDbChapter()

    @Provides
    @IntoMap
    @ClassKey(SyncChaptersWithSource::class)
    fun provideSyncChaptersWithSource(): Any =
        SyncChaptersWithSource(resolve(), resolve(), resolve(), resolve(), resolve(), resolve(), resolve(), resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAvailableScanlators::class)
    fun provideGetAvailableScanlators(): Any = GetAvailableScanlators(resolve())

    @Provides
    @IntoMap
    @ClassKey(FilterChaptersForDownload::class)
    fun provideFilterChaptersForDownload(): Any = FilterChaptersForDownload(resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeHistoryRepository::class)
    fun provideAnimeHistoryRepository(): Any = AnimeHistoryRepositoryImpl(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnimeHistory::class)
    fun provideGetAnimeHistory(): Any = GetAnimeHistory(resolve())

    @Provides
    @IntoMap
    @ClassKey(UpsertAnimeHistory::class)
    fun provideUpsertAnimeHistory(): Any = UpsertAnimeHistory(resolve())

    @Provides
    @IntoMap
    @ClassKey(RemoveAnimeHistory::class)
    fun provideRemoveAnimeHistory(): Any = RemoveAnimeHistory(resolve())

    @Provides
    @IntoMap
    @ClassKey(DeleteEpisodeDownload::class)
    fun provideDeleteEpisodeDownload(): Any = DeleteEpisodeDownload(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnimeExtensionsByType::class)
    fun provideGetAnimeExtensionsByType(): Any = GetAnimeExtensionsByType(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnimeExtensionSources::class)
    fun provideGetAnimeExtensionSources(): Any = GetAnimeExtensionSources(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnimeExtensionLanguages::class)
    fun provideGetAnimeExtensionLanguages(): Any = GetAnimeExtensionLanguages(resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaHistoryRepository::class)
    fun provideMangaHistoryRepository(): Any = MangaHistoryRepositoryImpl(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetMangaHistory::class)
    fun provideGetMangaHistory(): Any = GetMangaHistory(resolve())

    @Provides
    @IntoMap
    @ClassKey(UpsertMangaHistory::class)
    fun provideUpsertMangaHistory(): Any = UpsertMangaHistory(resolve())

    @Provides
    @IntoMap
    @ClassKey(RemoveMangaHistory::class)
    fun provideRemoveMangaHistory(): Any = RemoveMangaHistory(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetTotalReadDuration::class)
    fun provideGetTotalReadDuration(): Any = GetTotalReadDuration(resolve())

    @Provides
    @IntoMap
    @ClassKey(DeleteChapterDownload::class)
    fun provideDeleteChapterDownload(): Any = DeleteChapterDownload(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetMangaExtensionsByType::class)
    fun provideGetMangaExtensionsByType(): Any = GetMangaExtensionsByType(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetExtensionSources::class)
    fun provideGetExtensionSources(): Any = GetExtensionSources(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetMangaExtensionLanguages::class)
    fun provideGetMangaExtensionLanguages(): Any = GetMangaExtensionLanguages(resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeUpdatesRepository::class)
    fun provideAnimeUpdatesRepository(): Any = AnimeUpdatesRepositoryImpl(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnimeUpdates::class)
    fun provideGetAnimeUpdates(): Any = GetAnimeUpdates(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaUpdatesRepository::class)
    fun provideMangaUpdatesRepository(): Any = MangaUpdatesRepositoryImpl(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetMangaUpdates::class)
    fun provideGetMangaUpdates(): Any = GetMangaUpdates(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeSourceRepository::class)
    fun provideAnimeSourceRepository(): Any = AnimeSourceRepositoryImpl(resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeStubSourceRepository::class)
    fun provideAnimeStubSourceRepository(): Any = AnimeStubSourceRepositoryImpl(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetEnabledAnimeSources::class)
    fun provideGetEnabledAnimeSources(): Any = GetEnabledAnimeSources(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetLanguagesWithAnimeSources::class)
    fun provideGetLanguagesWithAnimeSources(): Any = GetLanguagesWithAnimeSources(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetRemoteAnime::class)
    fun provideGetRemoteAnime(): Any = GetRemoteAnime(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnimeSourcesWithFavoriteCount::class)
    fun provideGetAnimeSourcesWithFavoriteCount(): Any = GetAnimeSourcesWithFavoriteCount(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnimeSourcesWithNonLibraryAnime::class)
    fun provideGetAnimeSourcesWithNonLibraryAnime(): Any = GetAnimeSourcesWithNonLibraryAnime(resolve())

    @Provides
    @IntoMap
    @ClassKey(ToggleAnimeSource::class)
    fun provideToggleAnimeSource(): Any = ToggleAnimeSource(resolve())

    @Provides
    @IntoMap
    @ClassKey(ToggleAnimeSourcePin::class)
    fun provideToggleAnimeSourcePin(): Any = ToggleAnimeSourcePin(resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaSourceRepository::class)
    fun provideMangaSourceRepository(): Any = MangaSourceRepositoryImpl(resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaStubSourceRepository::class)
    fun provideMangaStubSourceRepository(): Any = MangaStubSourceRepositoryImpl(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetEnabledMangaSources::class)
    fun provideGetEnabledMangaSources(): Any = GetEnabledMangaSources(resolve(), resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetLanguagesWithMangaSources::class)
    fun provideGetLanguagesWithMangaSources(): Any = GetLanguagesWithMangaSources(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetRemoteManga::class)
    fun provideGetRemoteManga(): Any = GetRemoteManga(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetMangaSourcesWithFavoriteCount::class)
    fun provideGetMangaSourcesWithFavoriteCount(): Any = GetMangaSourcesWithFavoriteCount(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(GetMangaSourcesWithNonLibraryManga::class)
    fun provideGetMangaSourcesWithNonLibraryManga(): Any = GetMangaSourcesWithNonLibraryManga(resolve())

    @Provides
    @IntoMap
    @ClassKey(SetMigrateSorting::class)
    fun provideSetMigrateSorting(): Any = SetMigrateSorting(resolve())

    @Provides
    @IntoMap
    @ClassKey(ToggleLanguage::class)
    fun provideToggleLanguage(): Any = ToggleLanguage(resolve())

    @Provides
    @IntoMap
    @ClassKey(ToggleMangaSource::class)
    fun provideToggleMangaSource(): Any = ToggleMangaSource(resolve())

    @Provides
    @IntoMap
    @ClassKey(ToggleMangaSourcePin::class)
    fun provideToggleMangaSourcePin(): Any = ToggleMangaSourcePin(resolve())

    @Provides
    @IntoMap
    @ClassKey(TrustAnimeExtension::class)
    fun provideTrustAnimeExtension(): Any = TrustAnimeExtension(resolve())

    @Provides
    @IntoMap
    @ClassKey(TrustMangaExtension::class)
    fun provideTrustMangaExtension(): Any = TrustMangaExtension(resolve())

    @Provides
    @IntoMap
    @ClassKey(ExtensionRepoService::class)
    fun provideExtensionRepoService(): Any = ExtensionRepoService(resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeExtensionStoreService::class)
    fun provideAnimeExtensionStoreService(): Any = AnimeExtensionStoreService(resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(AnimeExtensionStoreRepository::class)
    fun provideAnimeExtensionStoreRepository(): Any = AnimeExtensionStoreRepositoryImpl(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(AddAnimeExtensionStore::class)
    fun provideAddAnimeExtensionStore(): Any = AddAnimeExtensionStore(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnimeExtensionStoreCountAsFlow::class)
    fun provideGetAnimeExtensionStoreCountAsFlow(): Any = GetAnimeExtensionStoreCountAsFlow(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnimeExtensionStores::class)
    fun provideGetAnimeExtensionStores(): Any = GetAnimeExtensionStores(resolve())

    @Provides
    @IntoMap
    @ClassKey(RemoveAnimeExtensionStore::class)
    fun provideRemoveAnimeExtensionStore(): Any = RemoveAnimeExtensionStore(resolve())

    @Provides
    @IntoMap
    @ClassKey(UpdateAnimeExtensionStores::class)
    fun provideUpdateAnimeExtensionStores(): Any = UpdateAnimeExtensionStores(resolve())

    @Provides
    @IntoMap
    @ClassKey(ToggleAnimeIncognito::class)
    fun provideToggleAnimeIncognito(): Any = ToggleAnimeIncognito(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetAnimeIncognitoState::class)
    fun provideGetAnimeIncognitoState(): Any = GetAnimeIncognitoState(resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(MangaExtensionRepoRepository::class)
    fun provideMangaExtensionRepoRepository(): Any = MangaExtensionRepoRepositoryImpl(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetMangaExtensionRepo::class)
    fun provideGetMangaExtensionRepo(): Any = GetMangaExtensionRepo(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetMangaExtensionRepoCount::class)
    fun provideGetMangaExtensionRepoCount(): Any = GetMangaExtensionRepoCount(resolve())

    @Provides
    @IntoMap
    @ClassKey(CreateMangaExtensionRepo::class)
    fun provideCreateMangaExtensionRepo(): Any = CreateMangaExtensionRepo(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(DeleteMangaExtensionRepo::class)
    fun provideDeleteMangaExtensionRepo(): Any = DeleteMangaExtensionRepo(resolve())

    @Provides
    @IntoMap
    @ClassKey(ReplaceMangaExtensionRepo::class)
    fun provideReplaceMangaExtensionRepo(): Any = ReplaceMangaExtensionRepo(resolve())

    @Provides
    @IntoMap
    @ClassKey(UpdateMangaExtensionRepo::class)
    fun provideUpdateMangaExtensionRepo(): Any = UpdateMangaExtensionRepo(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(ToggleMangaIncognito::class)
    fun provideToggleMangaIncognito(): Any = ToggleMangaIncognito(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetMangaIncognitoState::class)
    fun provideGetMangaIncognitoState(): Any = GetMangaIncognitoState(resolve(), resolve(), resolve())

    @Provides
    @SingleIn(AppScope::class)
    @IntoMap
    @ClassKey(CustomButtonRepository::class)
    fun provideCustomButtonRepository(): Any = CustomButtonRepositoryImpl(resolve())

    @Provides
    @IntoMap
    @ClassKey(CreateCustomButton::class)
    fun provideCreateCustomButton(): Any = CreateCustomButton(resolve())

    @Provides
    @IntoMap
    @ClassKey(DeleteCustomButton::class)
    fun provideDeleteCustomButton(): Any = DeleteCustomButton(resolve())

    @Provides
    @IntoMap
    @ClassKey(GetCustomButtons::class)
    fun provideGetCustomButtons(): Any = GetCustomButtons(resolve())

    @Provides
    @IntoMap
    @ClassKey(UpdateCustomButton::class)
    fun provideUpdateCustomButton(): Any = UpdateCustomButton(resolve())

    @Provides
    @IntoMap
    @ClassKey(ReorderCustomButton::class)
    fun provideReorderCustomButton(): Any = ReorderCustomButton(resolve())

    @Provides
    @IntoMap
    @ClassKey(ToggleFavoriteCustomButton::class)
    fun provideToggleFavoriteCustomButton(): Any = ToggleFavoriteCustomButton(resolve())

    @Provides
    @IntoMap
    @ClassKey(TrackSelect::class)
    fun provideTrackSelect(): Any = TrackSelect(resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(UpdateAnimeFromRemote::class)
    fun provideUpdateAnimeFromRemote(): Any =
        UpdateAnimeFromRemote(resolve(), resolve(), resolve(), resolve(), resolve(), resolve(), resolve())

    @Provides
    @IntoMap
    @ClassKey(ToggleExcludeFromMangaDataSaver::class)
    fun provideToggleExcludeFromMangaDataSaver(): Any = ToggleExcludeFromMangaDataSaver(resolve())
}
