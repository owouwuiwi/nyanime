package eu.kanade.tachiyomi.ui.entries.anime

import android.content.Context
import android.net.Uri
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Immutable
import androidx.lifecycle.Lifecycle
import aniyomi.core.common.torrent.TorrentPreferences
import aniyomi.core.common.torrent.TorrentServerUtils
import aniyomi.domain.anime.SeasonAnime
import aniyomi.domain.anime.SeasonDisplayMode
import eu.kanade.presentation.navigation.LifecycleScreenModel
import eu.kanade.presentation.navigation.screenModelScope
import eu.kanade.core.util.addOrRemove
import eu.kanade.core.util.insertSeparators
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.entries.anime.interactor.SetAnimeViewerFlags
import eu.kanade.domain.entries.anime.interactor.SyncRelatedAnimeWithSource
import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.entries.anime.model.downloadedFilter
import eu.kanade.domain.entries.anime.model.seasonDownloadedFilter
import eu.kanade.domain.items.episode.interactor.SetSeenStatus
import eu.kanade.domain.items.episode.model.applyFilters
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.track.anime.interactor.AddAnimeTracks
import eu.kanade.domain.track.anime.interactor.RefreshAnimeTracks
import eu.kanade.domain.track.anime.interactor.TrackEpisode
import eu.kanade.domain.track.model.AutoTrackState
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.presentation.entries.DownloadAction
import eu.kanade.presentation.entries.anime.components.EpisodeDownloadAction
import eu.kanade.presentation.util.formattedMessage
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.UnmeteredSource
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.discovery.ResumeEpisodeSelector
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.download.anime.EpisodeImportCandidate
import eu.kanade.tachiyomi.data.download.anime.EpisodeImportStatus
import eu.kanade.tachiyomi.data.download.anime.model.AnimeDownload
import eu.kanade.tachiyomi.data.download.transfer.EntryDownloadCounts
import eu.kanade.tachiyomi.data.episodeguide.EpisodeClassification
import eu.kanade.tachiyomi.data.episodeguide.GuideSnapshot
import eu.kanade.tachiyomi.data.workinfo.SourceWorkIdentity
import eu.kanade.tachiyomi.data.workinfo.WorkKind
import eu.kanade.tachiyomi.data.library.anime.AnimeForegroundRefreshGate
import eu.kanade.tachiyomi.data.releases.ReleaseMedium
import eu.kanade.tachiyomi.data.releases.ReleasePolicy
import eu.kanade.tachiyomi.data.releases.ReleaseStore
import eu.kanade.tachiyomi.data.torrent.service.TorrentServerService
import eu.kanade.tachiyomi.data.track.AnimeMangaContinuity
import eu.kanade.tachiyomi.data.track.EnhancedAnimeTracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.source.anime.isSourceForTorrents
import eu.kanade.tachiyomi.ui.entries.anime.track.AnimeTrackItem
import eu.kanade.tachiyomi.ui.player.settings.GesturePreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.util.AniChartApi
import eu.kanade.tachiyomi.util.removeCovers
import eu.kanade.tachiyomi.util.system.toast
import it.lorelore.nyanime.sources.DetailRefreshes
import it.lorelore.nyanime.sources.EntryContentStatus
import it.lorelore.nyanime.sources.LoadedSourceRevisions
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.JsonObject
import logcat.LogPriority
import mihon.domain.items.episode.interactor.FilterEpisodesForDownload
import mihon.domain.source.interactor.UpdateAnimeFromRemote
import nyanime.extension.internal.layerSupportsRelated
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.preference.CheckboxState
import tachiyomi.core.common.preference.TriState
import tachiyomi.core.common.preference.mapAsCheckboxState
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.launchNonCancellable
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.anime.interactor.SetAnimeCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.entries.anime.interactor.GetAnimeWithEpisodesAndSeasons
import tachiyomi.domain.entries.anime.interactor.GetDuplicateLibraryAnime
import tachiyomi.domain.entries.anime.interactor.GetRelatedAnime
import tachiyomi.domain.entries.anime.interactor.SetAnimeEpisodeFlags
import tachiyomi.domain.entries.anime.interactor.SetAnimeSeasonFlags
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeRelationGroup
import tachiyomi.domain.entries.anime.model.NoSeasonsException
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.entries.applyFilter
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.interactor.SetAnimeDefaultEpisodeFlags
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.items.episode.model.NoEpisodesException
import tachiyomi.domain.items.episode.model.group
import tachiyomi.domain.items.episode.service.calculateEpisodeGap
import tachiyomi.domain.items.episode.service.getEpisodeSort
import tachiyomi.domain.items.season.interactor.SetAnimeDefaultSeasonFlags
import tachiyomi.domain.items.season.service.getSeasonSortComparator
import tachiyomi.domain.items.season.service.seasonSortAlphabetically
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.anime.model.StubAnimeSource
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.source.local.entries.anime.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlin.math.floor

@OptIn(ExperimentalCoroutinesApi::class)
class AnimeScreenModel(
    private val context: Context,
    lifecycle: Lifecycle,
    private val animeId: Long,
    private val isFromSource: Boolean,
    private val downloadPreferences: DownloadPreferences = Injekt.get(),
    private val libraryPreferences: LibraryPreferences = Injekt.get(),
    private val trackPreferences: TrackPreferences = Injekt.get(),
    internal val playerPreferences: PlayerPreferences = Injekt.get(),
    internal val gesturePreferences: GesturePreferences = Injekt.get(),
    private val torrentPreferences: TorrentPreferences = Injekt.get(),
    private val sourcePreferences: SourcePreferences = Injekt.get(),
    private val trackerManager: TrackerManager = Injekt.get(),
    private val trackEpisode: TrackEpisode = Injekt.get(),
    private val sourceManager: AnimeSourceManager = Injekt.get(),
    private val downloadManager: AnimeDownloadManager = Injekt.get(),
    private val downloadCache: AnimeDownloadCache = Injekt.get(),
    private val getAnimeAndEpisodesAndSeasons: GetAnimeWithEpisodesAndSeasons = Injekt.get(),
    private val getDuplicateLibraryAnime: GetDuplicateLibraryAnime = Injekt.get(),
    private val setAnimeEpisodeFlags: SetAnimeEpisodeFlags = Injekt.get(),
    private val setAnimeDefaultEpisodeFlags: SetAnimeDefaultEpisodeFlags = Injekt.get(),
    private val setAnimeSeasonFlags: SetAnimeSeasonFlags = Injekt.get(),
    private val setAnimeDefaultSeasonFlags: SetAnimeDefaultSeasonFlags = Injekt.get(),
    private val getRelatedAnime: GetRelatedAnime = Injekt.get(),
    private val syncRelatedAnimeWithSource: SyncRelatedAnimeWithSource = Injekt.get(),
    private val setSeenStatus: SetSeenStatus = Injekt.get(),
    private val updateEpisode: UpdateEpisode = Injekt.get(),
    private val updateAnime: UpdateAnime = Injekt.get(),
    private val getCategories: GetAnimeCategories = Injekt.get(),
    private val getTracks: GetAnimeTracks = Injekt.get(),
    private val addTracks: AddAnimeTracks = Injekt.get(),
    private val setAnimeCategories: SetAnimeCategories = Injekt.get(),
    private val animeRepository: AnimeRepository = Injekt.get(),
    private val getEpisodesByAnimeId: GetEpisodesByAnimeId = Injekt.get(),
    private val resumeSelector: ResumeEpisodeSelector = Injekt.get(),
    private val filterEpisodesForDownload: FilterEpisodesForDownload = Injekt.get(),
    private val updateAnimeFromRemote: UpdateAnimeFromRemote = Injekt.get(),
    private val torrentServerUtils: TorrentServerUtils = Injekt.get(),
    internal val setAnimeViewerFlags: SetAnimeViewerFlags = Injekt.get(),
    private val mangaContinuity: AnimeMangaContinuity = Injekt.get(),
    val snackbarHostState: SnackbarHostState = SnackbarHostState(),
) : LifecycleScreenModel<AnimeScreenModel.State>(State.Loading, lifecycle) {

    private val successState: State.Success?
        get() = state.value as? State.Success

    private data class ContinuityRequest(
        val metadata: JsonObject,
        val title: String,
        val trackedAniListId: Long?,
        val trackedMalId: Long?,
        val watchedEpisode: Double?,
        val seasonNumber: Double,
    )

    private var continuityRequest: ContinuityRequest? = null
    private var continuityJob: Job? = null

    fun updateMangaContinuity(
        trackedAniListId: Long?,
        trackedMalId: Long?,
        watchedEpisode: Double?,
        force: Boolean = false,
    ) {
        val current = successState ?: return
        val request = ContinuityRequest(
            current.anime.memo,
            current.anime.title,
            trackedAniListId,
            trackedMalId,
            watchedEpisode,
            current.anime.seasonNumber,
        )
        if (!force && request == continuityRequest) return
        continuityRequest = request
        continuityJob?.cancel()
        continuityJob = screenModelScope.launch {
            try {
                val result = withIOContext {
                    mangaContinuity.resolve(
                        current.anime,
                        current.source,
                        trackedAniListId,
                        trackedMalId,
                        watchedEpisode,
                    ) { partial ->
                        if (continuityRequest == request) {
                            updateSuccessState { it.copy(mangaContinuity = partial) }
                        }
                    }
                }
                if (continuityRequest == request) {
                    updateSuccessState { it.copy(mangaContinuity = result) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                logcat(LogPriority.WARN, error) { "Manga continuity metadata unavailable" }
                if (continuityRequest == request) {
                    continuityRequest = null
                    updateSuccessState {
                        val previous = it.mangaContinuity as? AnimeMangaContinuity.Result.Found
                        it.copy(
                            mangaContinuity = previous?.copy(resolvingIds = emptySet())
                                ?: AnimeMangaContinuity.Result.Unavailable,
                        )
                    }
                }
            }
        }
    }

    val anime: Anime?
        get() = successState?.anime

    val source: AnimeSource?
        get() = successState?.source

    private val isFavorited: Boolean
        get() = anime?.favorite ?: false

    private val processedEpisodes: List<EpisodeList.Item>?
        get() = successState?.processedEpisodes

    private val seasonObservers = mutableMapOf<Long, Job>()
    private val seasonRequests = mutableMapOf<Long, Job>()

    /** Called by expansion only. Existing season entries and their episode identities stay intact. */
    fun expandEpisodeSeason(id: Long, retry: Boolean = false) {
        val current = successState ?: return
        val season = current.seasons.firstOrNull { it.seasonAnime.id == id }?.seasonAnime?.anime ?: return
        if (season.fetchType != FetchType.Episodes) return
        if (id !in current.seasonEpisodes) {
            updateSuccessState {
                it.copy(
                    seasonEpisodes =
                    it.seasonEpisodes + (id to SeasonEpisodes(season, loading = true)),
                )
            }
        }
        if (seasonObservers[id] == null) {
            seasonObservers[id] = screenModelScope.launchIO {
                combine(
                    getAnimeAndEpisodesAndSeasons.subscribe(id),
                    downloadCache.changes,
                    downloadManager.queueState,
                ) { value, _, _ -> value }.whileStarted().collectLatest { (owner, episodes, _) ->
                    val items = episodes.toEpisodeListItems(owner)
                    updateSuccessState { state ->
                        val previous = state.seasonEpisodes[id]
                        state.copy(
                            seasonEpisodes = state.seasonEpisodes +
                                (
                                    id to SeasonEpisodes(
                                        owner,
                                        items,
                                        loaded = previous?.loaded == true || items.isNotEmpty(),
                                        loading = previous?.loading ?: false,
                                        failed = previous?.failed ?: false,
                                    )
                                    ),
                        )
                    }
                }
            }
        }
        if (seasonRequests[id]?.isActive == true || (!retry && id in current.requestedSeasons)) return
        updateSuccessState { it.copy(requestedSeasons = it.requestedSeasons + id) }
        seasonRequests[id] = screenModelScope.launchIO {
            val cached = try {
                getEpisodesByAnimeId.await(id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                logcat(LogPriority.WARN, error) { "Could not read expanded episode section" }
                updateSuccessState { state ->
                    state.copy(seasonEpisodes = state.seasonEpisodes + (id to SeasonEpisodes(season, failed = true)))
                }
                return@launchIO
            }
            updateSuccessState { state ->
                state.copy(
                    seasonEpisodes =
                    state.seasonEpisodes +
                        (
                            id to
                                SeasonEpisodes(
                                    season,
                                    cached.toEpisodeListItems(season),
                                    loaded = cached.isNotEmpty(),
                                    loading = true,
                                )
                            ),
                )
            }
            val due = retry ||
                cached.isEmpty() ||
                ReleasePolicy.isDue(
                    ReleaseStore().check(ReleaseMedium.ANIME, id),
                    System.currentTimeMillis(),
                    foreground = true,
                )
            if (!due || (source is StubAnimeSource)) {
                updateSuccessState { state ->
                    state.copy(
                        seasonEpisodes = state.seasonEpisodes +
                            (
                                id to state.seasonEpisodes.getValue(id).copy(loading = false, loaded = true)
                                ),
                    )
                }
                return@launchIO
            }
            updateSuccessState { state ->
                state.copy(
                    seasonEpisodes =
                    state.seasonEpisodes +
                        (id to state.seasonEpisodes.getValue(id).copy(loading = true, failed = false)),
                )
            }
            try {
                EpisodeSeasonLoadGate.forSource(season.source).withLock {
                    updateAnimeFromRemote.awaitEpisodesUpdate(
                        anime = season,
                        fetchEpisodes = true,
                        manualFetch = retry,
                    ).getOrThrow()
                }
                val owner = animeRepository.getAnimeById(id)
                val episodes = getEpisodesByAnimeId.await(id).toEpisodeListItems(owner)
                updateSuccessState { state ->
                    state.copy(
                        seasonEpisodes =
                        state.seasonEpisodes + (id to SeasonEpisodes(owner, episodes, loaded = true)),
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                logcat(LogPriority.WARN, error) { "Could not update expanded episode section" }
                updateSuccessState { state ->
                    state.copy(
                        seasonEpisodes =
                        state.seasonEpisodes +
                            (id to state.seasonEpisodes.getValue(id).copy(loading = false, failed = true)),
                    )
                }
            }
        }
    }

    private fun ownerOf(episode: Episode): Anime? = successState?.owner(episode.animeId)

    val episodeSwipeStartAction = libraryPreferences.swipeEpisodeEndAction().get()
    val episodeSwipeEndAction = libraryPreferences.swipeEpisodeStartAction().get()
    var autoTrackState = trackPreferences.autoUpdateTrackOnMarkRead().get()

    val showNextEpisodeAirTime = trackPreferences.showNextEpisodeAiringTime().get()
    val alwaysUseExternalPlayer = playerPreferences.alwaysUseExternalPlayer().get()
    val useExternalDownloader = downloadPreferences.useExternalDownloader().get()

    val relatedAnimeDisplayMode = sourcePreferences.sourceDisplayMode().get()

    val isUpdateIntervalEnabled =
        LibraryPreferences.ENTRY_OUTSIDE_RELEASE_PERIOD in libraryPreferences.autoUpdateItemRestrictions().get()

    private val selectedPositions: Array<Int> = arrayOf(-1, -1) // first and last selected index in list
    private val selectedEpisodeIds: HashSet<Long> = HashSet()

    internal var isFromChangeCategory: Boolean = false

    internal val autoOpenTrack: Boolean
        get() = successState?.hasLoggedInTrackers == true && trackPreferences.trackOnAddingToLibrary().get()

    /**
     * Helper function to update the UI state only if it's currently in success state
     */
    private inline fun updateSuccessState(func: (State.Success) -> State.Success) {
        mutableState.update {
            when (it) {
                State.Loading -> it
                is State.Success -> func(it).withGuide(episodeGuides)
            }
        }
    }

    private val episodeGuides = eu.kanade.tachiyomi.data.episodeguide.EpisodeGuideRepository.get(context)
    private val detailRefreshLock = Mutex()
    private val contentRevision = MutableStateFlow(0)

    init {
        screenModelScope.launchIO {
            combine(episodeGuides.states, episodeGuides.preferences.enabled().changes()) { _, _ -> Unit }.collect {
                updateSuccessState { it }
            }
        }
        screenModelScope.launchIO {
            combine(
                contentRevision.flatMapLatest {
                    getAnimeAndEpisodesAndSeasons.subscribe(animeId).distinctUntilChanged()
                },
                downloadCache.changes,
                downloadManager.queueState,
            ) { animeAndEpisodesAndSeasons, _, _ -> animeAndEpisodesAndSeasons }
                .whileStarted()
                .collectLatest { (anime, episodes, seasons) ->
                    val seasonItems = seasons.toAnimeSeasonItems()
                    updateSuccessState {
                        it.copy(
                            anime = anime,
                            nextAiringEpisode = anime.nextEpisodeToAir to anime.nextEpisodeAiringAt,
                            episodes = episodes.toEpisodeListItems(anime),
                            seasons = seasonItems,
                            downloadCounts = downloadCounts(anime, seasonItems),
                        )
                    }
                }
        }

        observeDownloads()

        screenModelScope.launchIO {
            val anime = getAnimeAndEpisodesAndSeasons.awaitAnime(animeId)
            val source = sourceManager.getOrStub(anime.source)

            val episodes = if (anime.fetchType == FetchType.Seasons) {
                emptyList()
            } else {
                getAnimeAndEpisodesAndSeasons.awaitEpisodes(animeId)
                    .toEpisodeListItems(anime)
            }

            val seasons = if (anime.fetchType == FetchType.Episodes) {
                emptyList()
            } else {
                getAnimeAndEpisodesAndSeasons.awaitSeasons(animeId)
                    .toAnimeSeasonItems()
            }

            if (!anime.favorite) {
                setAnimeDefaultEpisodeFlags.await(anime)
                setAnimeDefaultSeasonFlags.await(anime)
            }

            // Show what we have earlier
            mutableState.update {
                State.Success(
                    anime = anime,
                    source = source,
                    isFromSource = isFromSource,
                    episodes = episodes,
                    seasons = seasons,
                    downloadCounts = downloadCounts(anime, seasons),
                    dialog = null,
                )
            }
            updateSuccessState { it }
            // Start observe tracking since it only needs animeId
            observeTrackers()

            observeRelatedAnime()
            if (screenModelScope.isActive) {
                loadEntryContent()
            }
        }
    }

    fun fetchAllFromSource(manualFetch: Boolean = true) {
        screenModelScope.launch {
            loadEntryContent(force = true, manualFetch = manualFetch)
            if (manualFetch) withIOContext { refreshTrackers(standardProgressOnly = true) }
            successState?.let { updateAiringTime(it.anime, it.trackItems, manualFetch) }
        }
    }

    private suspend fun loadEntryContent(force: Boolean = false, manualFetch: Boolean = false) = detailRefreshLock.withLock {
        // Opening a cached entry leaves it visible. An empty list already has its own loading indicator.
        if (manualFetch) {
            updateSuccessState { it.copy(isRefreshingData = it.hasContent, contentStatus = EntryContentStatus.Loading) }
        }
        try {
            val result = withIOContext { refreshOpenedDetails(force, manualFetch) }
            updateSuccessState { it.copy(contentStatus = result, isRefreshingData = false) }
            if (result == EntryContentStatus.Ready || result == EntryContentStatus.Empty) {
                syncRelatedAnime(forceRefresh = manualFetch)
            }
        } finally {
            if (successState?.isRefreshingData == true) updateSuccessState { it.copy(isRefreshingData = false) }
        }
    }

    private suspend fun refreshOpenedDetails(force: Boolean, manualFetch: Boolean): EntryContentStatus {
        repeat(2) {
            try {
                val state = successState ?: return EntryContentStatus.Failed
                val preferences = Injekt.get<BasePreferences>()
                if (!manualFetch && preferences.downloadedOnly().get() && !state.anime.isLocal()) {
                    return EntryContentStatus.Offline
                }
                val source = sourceManager.get(state.anime.source) ?: kotlinx.coroutines.withTimeoutOrNull(15_000) {
                    sourceManager.isInitialized.first { it }
                    sourceManager.get(state.anime.source)
                } ?: return EntryContentStatus.Failed
                val revision = LoadedSourceRevisions.registry.capture("anime", source.id, source) ?: return EntryContentStatus.Failed
                updateSuccessState { it.copy(source = source) }
                return DetailRefreshes.get(context).refresh(
                    key = DetailRefreshes.key("anime", animeId, source.id, state.anime.url),
                    sourceKey = "anime:${source.id}",
                    revision = revision.revision,
                    force = force,
                    persistent = !preferences.incognitoMode().get(),
                    current = { LoadedSourceRevisions.registry.current("anime", revision) },
                    hasLocalContent = {
                        when (state.anime.fetchType) {
                            FetchType.Episodes -> state.episodes.isNotEmpty() || getAnimeAndEpisodesAndSeasons.awaitEpisodes(animeId).isNotEmpty()
                            FetchType.Seasons -> state.seasons.isNotEmpty() || getAnimeAndEpisodesAndSeasons.awaitSeasons(animeId).isNotEmpty()
                        }
                    },
                ) {
                    fetchAllFromSource(
                        manualFetch = manualFetch,
                        showErrors = manualFetch && state.hasContent,
                    ).also { result ->
                        if (result == EntryContentStatus.Ready || result == EntryContentStatus.Empty) {
                            // Reopen the query only after a source write, never on a freshness-cache hit.
                            contentRevision.update { it + 1 }
                        }
                    }
                }
            } catch (_: it.lorelore.nyanime.sources.SourceReplacedException) {
                kotlinx.coroutines.yield()
            }
        }
        return EntryContentStatus.Failed
    }

    private suspend fun fetchAllFromSource(
        manualFetch: Boolean,
        showErrors: Boolean,
    ): EntryContentStatus {
        val state = successState ?: return EntryContentStatus.Failed

        try {
            startTorrentServer(state.source)
            val contentEmpty = withIOContext {
                when (state.anime.fetchType) {
                    FetchType.Episodes -> {
                        val update = updateAnimeFromRemote.awaitEpisodesUpdate(
                            source = state.source,
                            anime = state.anime,
                            fetchDetails = true,
                            fetchEpisodes = true,
                            manualFetch = manualFetch,
                        )
                            .getOrThrow()

                        if (manualFetch) {
                            downloadNewEpisodes(update.newEpisodes)
                        }
                        update.contentEmpty
                    }
                    FetchType.Seasons -> {
                        val update = updateAnimeFromRemote.awaitSeasonsUpdate(
                            source = state.source,
                            anime = state.anime,
                            fetchDetails = true,
                            fetchSeasons = true,
                            manualFetch = manualFetch,
                        )
                            .getOrThrow()

                        if (libraryPreferences.updateSeasonOnRefresh().get()) {
                            successState?.requestedSeasons.orEmpty().forEach {
                                expandEpisodeSeason(it, retry = manualFetch)
                            }
                        }
                        update.contentEmpty
                    }
                }
            }
            AnimeForegroundRefreshGate.recordSuccess(animeId, detailRefreshClock())
            return if (contentEmpty) EntryContentStatus.Empty else EntryContentStatus.Ready
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            if (e is NoEpisodesException || e is NoSeasonsException) return EntryContentStatus.Empty
            logcat(LogPriority.WARN, e) { "Could not refresh the episode list" }
            if (showErrors) {
                screenModelScope.launch { snackbarHostState.showSnackbar(message = with(context) { e.formattedMessage }) }
            }
            return EntryContentStatus.Failed
        }
    }

    private fun detailRefreshClock() = TimeUnit.NANOSECONDS.toMillis(System.nanoTime())

    // Anime info - start

    fun toggleFavorite() {
        toggleFavorite(
            onRemoved = {
                screenModelScope.launch {
                    if (!hasDownloads()) return@launch
                    val result = snackbarHostState.showSnackbar(
                        message = context.stringResource(AYMR.strings.delete_downloads_for_anime),
                        actionLabel = context.stringResource(MR.strings.action_delete),
                        withDismissAction = true,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        deleteDownloads()
                    }
                }
            },
        )
    }

    /**
     * Update favorite status of anime, (removes / adds) anime (to / from) library.
     */
    fun toggleFavorite(
        onRemoved: () -> Unit,
        checkDuplicate: Boolean = true,
    ) {
        val state = successState ?: return
        screenModelScope.launchIO {
            val anime = state.anime

            if (isFavorited) {
                // Remove from library
                if (updateAnime.awaitUpdateFavorite(anime.id, false)) {
                    // Remove covers and update last modified in db
                    if (anime.removeCovers() != anime) {
                        updateAnime.awaitUpdateCoverLastModified(anime.id)
                    }
                    withUIContext { onRemoved() }
                }
            } else {
                // Add to library
                // First, check if duplicate exists if callback is provided
                if (checkDuplicate) {
                    val duplicate = getDuplicateLibraryAnime.await(anime).getOrNull(0)
                    if (duplicate != null) {
                        updateSuccessState {
                            it.copy(
                                dialog = Dialog.DuplicateAnime(anime, duplicate),
                            )
                        }
                        return@launchIO
                    }
                }

                // Now check if user previously set categories, when available
                val categories = getCategories()
                val defaultCategoryId = libraryPreferences.defaultAnimeCategory().get().toLong()
                val defaultCategory = categories.find { it.id == defaultCategoryId }
                when {
                    // Default category set
                    defaultCategory != null -> {
                        val result = updateAnime.awaitUpdateFavorite(anime.id, true)
                        if (!result) return@launchIO
                        moveAnimeToCategory(defaultCategory)
                    }

                    // Automatic 'Default' or no categories
                    defaultCategoryId == 0L || categories.isEmpty() -> {
                        val result = updateAnime.awaitUpdateFavorite(anime.id, true)
                        if (!result) return@launchIO
                        moveAnimeToCategory(null)
                    }

                    // Choose a category
                    else -> {
                        isFromChangeCategory = true
                        showChangeCategoryDialog()
                    }
                }

                // Finally match with enhanced tracking when available
                addTracks.bindEnhancedTrackers(anime, state.source)
                if (autoOpenTrack) {
                    showTrackDialog()
                }
            }
        }
    }

    fun showChangeCategoryDialog() {
        val anime = successState?.anime ?: return
        screenModelScope.launch {
            val categories = getCategories()
            val selection = getAnimeCategoryIds(anime)
            updateSuccessState { successState ->
                successState.copy(
                    dialog = Dialog.ChangeCategory(
                        anime = anime,
                        initialSelection = categories.mapAsCheckboxState { it.id in selection }.toImmutableList(),
                    ),
                )
            }
        }
    }

    fun showSetAnimeFetchIntervalDialog() {
        val anime = successState?.anime ?: return
        updateSuccessState {
            it.copy(dialog = Dialog.SetAnimeFetchInterval(anime))
        }
    }

    fun setFetchInterval(anime: Anime, interval: Int) {
        screenModelScope.launchIO {
            if (
                updateAnime.awaitUpdateFetchInterval(
                    // Custom intervals are negative
                    anime.copy(fetchInterval = -interval),
                )
            ) {
                val updatedAnime = animeRepository.getAnimeById(anime.id)
                updateSuccessState { it.copy(anime = updatedAnime) }
            }
        }
    }

    /**
     * Returns true if the anime has any downloads.
     */
    private fun hasDownloads(): Boolean {
        val anime = successState?.anime ?: return false
        return downloadManager.getDownloadCount(anime) > 0
    }

    /**
     * Deletes all the downloads for the anime.
     */
    private fun deleteDownloads() {
        val state = successState ?: return
        downloadManager.deleteAnime(state.anime, state.source)
    }

    /**
     * Get user categories.
     *
     * @return List of categories, not including the default category
     */
    suspend fun getCategories(): List<Category> {
        return getCategories.await().filterNot { it.isSystemCategory }
    }

    /**
     * Gets the category id's the anime is in, if the anime is not in a category, returns the default id.
     *
     * @param anime the anime to get categories from.
     * @return Array of category ids the anime is in, if none returns default id
     */
    private suspend fun getAnimeCategoryIds(anime: Anime): List<Long> {
        return getCategories.await(anime.id)
            .map { it.id }
    }

    fun moveAnimeToCategoriesAndAddToLibrary(anime: Anime, categories: List<Long>) {
        moveAnimeToCategory(categories)
        if (anime.favorite) return

        screenModelScope.launchIO {
            updateAnime.awaitUpdateFavorite(anime.id, true)
        }
    }

    /**
     * Move the given anime to categories.
     *
     * @param categories the selected categories.
     */
    private fun moveAnimeToCategories(categories: List<Category>) {
        val categoryIds = categories.map { it.id }
        moveAnimeToCategory(categoryIds)
    }

    private fun moveAnimeToCategory(categoryIds: List<Long>) {
        screenModelScope.launchIO {
            setAnimeCategories.await(animeId, categoryIds)
        }
    }

    /**
     * Move the given anime to the category.
     *
     * @param category the selected category, or null for default category.
     */
    private fun moveAnimeToCategory(category: Category?) {
        moveAnimeToCategories(listOfNotNull(category))
    }

    // Anime info - end

    // Episodes list - start

    private fun observeDownloads() {
        screenModelScope.launchIO {
            downloadManager.statusFlow()
                .filter { transfer ->
                    successState?.let { state ->
                        state.anime.id == transfer.anime.id || state.seasons.any { it.seasonAnime.id == transfer.anime.id }
                    } == true
                }
                .catch { error -> logcat(LogPriority.ERROR, error) }
                .whileStarted()
                .collect {
                    withUIContext {
                        updateDownloadState(it)
                    }
                }
        }
    }

    private fun updateDownloadState(download: AnimeDownload) {
        updateSuccessState { current ->
            val successState = current.copy(downloadCounts = downloadCounts(current.anime, current.seasons))
            if (download.anime.id != successState.anime.id) {
                val child = successState.seasonEpisodes[download.anime.id] ?: return@updateSuccessState successState
                return@updateSuccessState successState.copy(
                    seasonEpisodes = successState.seasonEpisodes +
                        (
                            download.anime.id to child.copy(
                                episodes = child.episodes.map {
                                    if (it.id ==
                                        download.episode.id
                                    ) {
                                        it.copy(downloadState = download.status, downloadProgress = download.progress, download = download)
                                    } else {
                                        it
                                    }
                                },
                            )
                            ),
                )
            }
            val modifiedIndex = successState.episodes.indexOfFirst { it.id == download.episode.id }
            if (modifiedIndex < 0) return@updateSuccessState successState

            val newEpisodes = successState.episodes.toMutableList().apply {
                val item = removeAt(modifiedIndex)
                    .copy(downloadState = download.status, downloadProgress = download.progress, download = download)
                add(modifiedIndex, item)
            }
            successState.copy(episodes = newEpisodes)
        }
    }

    private fun downloadCounts(anime: Anime, seasons: List<AnimeSeasonItem>): EntryDownloadCounts {
        val owners = seasons.mapTo(mutableSetOf(anime.id)) { it.seasonAnime.id }
        val active = downloadManager.queueState.value.filter { it.anime.id in owners }
        return EntryDownloadCounts(
            queued = active.count { it.status == AnimeDownload.State.QUEUE || it.status == AnimeDownload.State.DOWNLOADING },
            failed = active.count { it.status == AnimeDownload.State.ERROR },
            offline = if (anime.fetchType == FetchType.Seasons) {
                seasons.sumOf { it.downloadCount }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            } else {
                downloadManager.getDownloadCount(anime)
            },
        )
    }

    private fun List<Episode>.toEpisodeListItems(anime: Anime): List<EpisodeList.Item> {
        val isLocal = anime.isLocal()
        return map { episode ->
            val activeDownload = if (isLocal) {
                null
            } else {
                downloadManager.getQueuedDownloadOrNull(episode.id)
            }
            val downloaded = if (isLocal) {
                true
            } else {
                downloadManager.isEpisodeDownloaded(
                    episode.name,
                    episode.scanlator,
                    anime.title,
                    anime.source,
                )
            }
            val downloadState = when {
                activeDownload != null -> activeDownload.status
                downloaded -> AnimeDownload.State.DOWNLOADED
                else -> AnimeDownload.State.NOT_DOWNLOADED
            }

            EpisodeList.Item(
                episode = episode,
                downloadState = downloadState,
                downloadProgress = activeDownload?.progress ?: 0,
                download = activeDownload,
                selected = episode.id in selectedEpisodeIds,
            )
        }
    }

    private fun List<SeasonAnime>.toAnimeSeasonItems(): List<AnimeSeasonItem> {
        return map { seasonAnime ->
            AnimeSeasonItem(
                seasonAnime = seasonAnime,
                downloadCount = downloadManager.getDownloadCount(seasonAnime.anime).toLong(),
                unseenCount = seasonAnime.unseenCount,
                isLocal = seasonAnime.anime.isLocal(),
                sourceLanguage = sourceManager.getOrStub(seasonAnime.anime.source).lang,
                showContinueOverlay = false,
            )
        }
    }

    fun isTorrentEnabled(): Boolean {
        return torrentPreferences.torrServerEnable().get()
    }

    private suspend fun startTorrentServer(source: AnimeSource?) {
        if (isTorrentEnabled() && source.isSourceForTorrents() && TorrentServerService.start()) {
            torrentServerUtils.setTrackersList()
        }
    }

    /**
     * Fetch episodes from all seasons of an anime.
     */
    private suspend fun CoroutineScope.fetchEpisodesFromSeasons(seasons: List<Anime>, manualFetch: Boolean) {
        val state = successState ?: return

        val fetch: suspend (Anime) -> Unit = { s ->
            // Only fetch seasons with `Episodes` fetch type and only for non completed, unless they
            // haven't been fetched at all.
            if (s.fetchType === FetchType.Episodes && (s.lastUpdate == 0L || s.status.toInt() != SAnime.COMPLETED)) {
                try {
                    updateAnimeFromRemote.awaitEpisodesUpdate(
                        source = state.source,
                        anime = s,
                        fetchEpisodes = true,
                        manualFetch = manualFetch,
                    )
                } catch (e: Throwable) {
                    logcat(LogPriority.ERROR, e)
                }
            }
        }

        if (state.source is UnmeteredSource) {
            seasons.map { s ->
                async(Dispatchers.IO) {
                    fetch(s)
                }
            }.awaitAll()
        } else {
            seasons.forEach { s ->
                ensureActive()
                fetch(s)
            }
        }
    }

    /**
     * @throws IllegalStateException if the swipe action is [LibraryPreferences.EpisodeSwipeAction.Disabled]
     */
    fun episodeSwipe(episodeItem: EpisodeList.Item, swipeAction: LibraryPreferences.EpisodeSwipeAction) {
        screenModelScope.launch {
            executeEpisodeSwipeAction(episodeItem, swipeAction)
        }
    }

    /**
     * @throws IllegalStateException if the swipe action is [LibraryPreferences.EpisodeSwipeAction.Disabled]
     */
    private fun executeEpisodeSwipeAction(
        episodeItem: EpisodeList.Item,
        swipeAction: LibraryPreferences.EpisodeSwipeAction,
    ) {
        val episode = episodeItem.episode
        when (swipeAction) {
            LibraryPreferences.EpisodeSwipeAction.ToggleSeen -> {
                markEpisodesSeen(listOf(episode), !episode.seen)
            }
            LibraryPreferences.EpisodeSwipeAction.ToggleBookmark -> {
                bookmarkEpisodes(listOf(episode), !episode.bookmark)
            }
            LibraryPreferences.EpisodeSwipeAction.ToggleFillermark -> {
                fillermarkEpisodes(listOf(episode), !episode.fillermark)
            }
            LibraryPreferences.EpisodeSwipeAction.Download -> {
                val downloadAction: EpisodeDownloadAction = when (episodeItem.downloadState) {
                    AnimeDownload.State.ERROR,
                    AnimeDownload.State.NOT_DOWNLOADED,
                    -> EpisodeDownloadAction.START_NOW
                    AnimeDownload.State.QUEUE,
                    AnimeDownload.State.DOWNLOADING,
                    -> EpisodeDownloadAction.CANCEL
                    AnimeDownload.State.DOWNLOADED -> EpisodeDownloadAction.DELETE
                }
                runEpisodeDownloadActions(
                    items = listOf(episodeItem),
                    action = downloadAction,
                )
            }
            LibraryPreferences.EpisodeSwipeAction.Disabled -> throw IllegalStateException()
        }
    }

    suspend fun getNextUnseenEpisode(anime: Anime): Episode? {
        val eligibleIds = getEpisodesByAnimeId.await(anime.id)
            .applyFilters(anime, downloadManager)
            .mapTo(mutableSetOf()) { it.id }
        return resumeSelector.selectForAnime(anime.id) { it.id in eligibleIds }?.episode
    }

    /**
     * Returns the next unseen episode or null if everything is seen.
     */
    suspend fun getNextUnseenEpisode(groupEpisodeIds: Set<Long>? = null): Episode? {
        val successState = successState ?: return null
        val eligibleEpisodes = successState.processedEpisodes.map { it.episode }
            .filter { groupEpisodeIds == null || it.id in groupEpisodeIds }
        val eligibleIds = eligibleEpisodes.mapTo(mutableSetOf()) { it.id }
        val animeId = successState.anime.id
        return if (groupEpisodeIds == null) {
            resumeSelector.selectForAnime(animeId) { it.id in eligibleIds }?.episode
        } else {
            val currentEpisode = eligibleEpisodes.firstOrNull { !it.seen && it.lastSecondSeen > 0 }?.id
            resumeSelector.select(animeId, currentEpisode) { it.id in eligibleIds }?.episode
        }
    }

    private fun getUnseenEpisodes(): List<Episode> {
        return successState?.displayEpisodes
            ?.filter { (episode, dlStatus) -> !episode.seen && dlStatus == AnimeDownload.State.NOT_DOWNLOADED }
            ?.map { it.episode }
            ?.toList()
            ?: emptyList()
    }

    private fun getUnseenEpisodesSorted(): List<Episode> {
        return successState?.nextDownloadEpisodes().orEmpty()
    }

    private fun startDownload(
        episodes: List<Episode>,
        startNow: Boolean,
        video: Video? = null,
    ) {
        val successState = successState ?: return

        screenModelScope.launchNonCancellable {
            if (startNow) {
                val episodeId = episodes.singleOrNull()?.id ?: return@launchNonCancellable
                downloadManager.startDownloadNow(episodeId)
            } else {
                downloadEpisodes(episodes, false, video)
            }
            if (!isFavorited && !successState.hasPromptedToAddBefore) {
                updateSuccessState { state ->
                    state.copy(hasPromptedToAddBefore = true)
                }
                val result = snackbarHostState.showSnackbar(
                    message = context.stringResource(AYMR.strings.snack_add_to_anime_library),
                    actionLabel = context.stringResource(MR.strings.action_add),
                    withDismissAction = true,
                )
                if (result == SnackbarResult.ActionPerformed && !isFavorited) {
                    toggleFavorite()
                }
            }
        }
    }

    fun runEpisodeDownloadActions(
        items: List<EpisodeList.Item>,
        action: EpisodeDownloadAction,
    ) {
        when (action) {
            EpisodeDownloadAction.START -> {
                startDownload(items.map { it.episode }, false)
                if (items.any { it.downloadState == AnimeDownload.State.ERROR }) {
                    downloadManager.startDownloads()
                }
            }
            EpisodeDownloadAction.START_NOW -> {
                val episode = items.singleOrNull()?.episode ?: return
                startDownload(listOf(episode), true)
            }
            EpisodeDownloadAction.RETRY -> {
                val id = items.singleOrNull()?.id ?: return
                downloadManager.retryDownload(id)
            }
            EpisodeDownloadAction.CANCEL -> {
                val episodeId = items.singleOrNull()?.id ?: return
                cancelDownload(episodeId)
            }
            EpisodeDownloadAction.DELETE -> {
                deleteEpisodes(items.map { it.episode })
            }
            EpisodeDownloadAction.SHOW_QUALITIES -> {
                val episode = items.singleOrNull()?.episode ?: return
                showQualitiesDialog(episode)
            }
        }
    }

    fun runDownloadAction(action: DownloadAction) {
        val episodesToDownload = when (action) {
            DownloadAction.NEXT_1_ITEM -> getUnseenEpisodesSorted().take(1)
            DownloadAction.NEXT_5_ITEMS -> getUnseenEpisodesSorted().take(5)
            DownloadAction.NEXT_10_ITEMS -> getUnseenEpisodesSorted().take(10)
            DownloadAction.NEXT_25_ITEMS -> getUnseenEpisodesSorted().take(25)

            DownloadAction.UNVIEWED_ITEMS -> getUnseenEpisodes()
        }
        if (episodesToDownload.isNotEmpty()) {
            startDownload(episodesToDownload, false)
        }
    }

    internal fun previewEpisodeImport(files: List<Uri>) {
        val state = successState ?: return
        if (!state.canImportEpisodes || files.isEmpty()) return
        updateSuccessState { it.copy(isImportingEpisodes = true) }
        screenModelScope.launchIO {
            try {
                val preview = downloadManager.previewEpisodeImports(state.anime, state.episodes.map { it.episode }, files)
                updateSuccessState { it.copy(dialog = Dialog.ImportEpisodes(preview)) }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                logcat(LogPriority.WARN, error) { "Could not read the selected episode files" }
                updateSuccessState { it.copy(isImportingEpisodes = false) }
                snackbarHostState.showSnackbar(context.getString(R.string.episode_import_read_error))
            } finally {
                updateSuccessState { it.copy(isImportingEpisodes = false) }
            }
        }
    }

    internal fun confirmEpisodeImport() {
        val state = successState ?: return
        val candidates = (state.dialog as? Dialog.ImportEpisodes)?.files
            ?.filter { it.status == EpisodeImportStatus.Ready }.orEmpty()
        if (state.isImportingEpisodes || candidates.isEmpty()) return
        updateSuccessState { it.copy(dialog = null, isImportingEpisodes = true) }
        screenModelScope.launchIO {
            var imported = 0
            try {
                candidates.forEach { candidate ->
                    if (downloadManager.importEpisode(state.anime, candidate)) {
                        imported++
                        updateSuccessState { current ->
                            current.copy(episodes = current.episodes.map { item ->
                                if (item.id == candidate.episode?.id) {
                                    item.copy(downloadState = AnimeDownload.State.DOWNLOADED, downloadProgress = 100)
                                } else {
                                    item
                                }
                            })
                        }
                    }
                }
            } finally {
                updateSuccessState { it.copy(isImportingEpisodes = false) }
            }
            snackbarHostState.showSnackbar(
                context.getString(R.string.episode_import_result, imported, candidates.size - imported),
            )
        }
    }

    private fun cancelDownload(episodeId: Long) {
        val activeDownload = downloadManager.getQueuedDownloadOrNull(episodeId) ?: return
        downloadManager.cancelQueuedDownloads(listOf(activeDownload))
        updateDownloadState(activeDownload.apply { status = AnimeDownload.State.NOT_DOWNLOADED })
    }

    fun markPreviousEpisodeSeen(pointer: Episode) {
        val anime = ownerOf(pointer) ?: return
        val episodes = successState?.displayEpisodes.orEmpty().map { it.episode }
            .filter { it.animeId == pointer.animeId && it.group?.id == pointer.group?.id }
        val prevEpisodes = if (anime.sortDescending()) episodes.asReversed() else episodes
        val pointerPos = prevEpisodes.indexOf(pointer)
        if (pointerPos != -1) markEpisodesSeen(prevEpisodes.take(pointerPos), true)
    }

    /**
     * Mark the selected episode list as seen/unseen.
     * @param episodes the list of selected episodes.
     * @param seen whether to mark episodes as seen or unseen.
     */
    fun markEpisodesSeen(episodes: List<Episode>, seen: Boolean) {
        toggleAllSelection(false)
        if (episodes.isEmpty()) return
        screenModelScope.launchIO {
            setSeenStatus.await(
                seen = seen,
                episodes = episodes.toTypedArray(),
            )

            if (!seen || autoTrackState == AutoTrackState.NEVER) {
                return@launchIO
            }
            for ((ownerId, owned) in episodes.groupBy { it.animeId }) {
                if (getTracks.await(ownerId).none { trackerManager.get(it.trackerId)?.isLoggedIn == true }) continue
                refreshTrackers(targetAnimeId = ownerId)
                val tracks = getTracks.await(ownerId)
                val maxEpisodeNumber = owned.maxOf { it.episodeNumber }
                val shouldPromptTrackingUpdate = tracks.any { track -> maxEpisodeNumber > track.lastEpisodeSeen }

                if (!shouldPromptTrackingUpdate) continue

                if (autoTrackState == AutoTrackState.ALWAYS) {
                    trackEpisode.await(context, ownerId, maxEpisodeNumber)
                    withUIContext {
                        context.toast(
                            context.stringResource(
                                AYMR.strings.trackers_updated_summary_anime,
                                maxEpisodeNumber.toInt(),
                            ),
                        )
                    }
                    continue
                }

                val result = snackbarHostState.showSnackbar(
                    message = context.stringResource(
                        AYMR.strings.confirm_tracker_update_anime,
                        maxEpisodeNumber.toInt(),
                    ),
                    actionLabel = context.stringResource(MR.strings.action_ok),
                    duration = SnackbarDuration.Short,
                    withDismissAction = true,
                )

                if (result == SnackbarResult.ActionPerformed) {
                    trackEpisode.await(context, ownerId, maxEpisodeNumber)
                }
            }
        }
    }

    private suspend fun refreshTrackers(
        refreshTracks: RefreshAnimeTracks = Injekt.get(),
        targetAnimeId: Long = animeId,
        standardProgressOnly: Boolean = false,
    ) {
        refreshTracks.await(targetAnimeId, standardProgressOnly)
            .filter { it.first != null }
            .forEach { (track, e) ->
                logcat(LogPriority.ERROR, e) {
                    "Failed to refresh track data animeId=$animeId for service ${track!!.id}"
                }
                withUIContext {
                    context.toast(
                        context.stringResource(
                            MR.strings.track_error,
                            track!!.name,
                            e.message ?: "",
                        ),
                    )
                }
            }
    }

    /**
     * Downloads the given list of episodes with the manager.
     * @param episodes the list of episodes to download.
     */
    private fun downloadEpisodes(
        episodes: List<Episode>,
        alt: Boolean = false,
        video: Video? = null,
    ) {
        episodes.groupBy { it.animeId }.values.forEach { owned ->
            ownerOf(owned.first())?.let { owner -> downloadManager.downloadEpisodes(owner, owned, true, alt, video) }
        }
        toggleAllSelection(false)
    }

    /**
     * Bookmarks the given list of episodes.
     * @param episodes the list of episodes to bookmark.
     */
    fun bookmarkEpisodes(episodes: List<Episode>, bookmarked: Boolean) {
        screenModelScope.launchIO {
            episodes
                .filterNot { it.bookmark == bookmarked }
                .map { EpisodeUpdate(id = it.id, bookmark = bookmarked) }
                .let { updateEpisode.awaitAll(it) }
        }
        toggleAllSelection(false)
    }

    /**
     * Fillermarks the given list of episodes.
     * @param episodes the list of episodes to fillermark.
     */
    fun fillermarkEpisodes(episodes: List<Episode>, fillermarked: Boolean) {
        episodes.forEach { episode ->
            ownerOf(episode)?.let { episodeGuides.setOverride(it, episode.url, fillermarked) }
        }
        screenModelScope.launchIO {
            episodes
                .filterNot { it.fillermark == fillermarked }
                .map { EpisodeUpdate(id = it.id, fillermark = fillermarked) }
                .let { updateEpisode.awaitAll(it) }
        }
        toggleAllSelection(false)
    }

    /**
     * Deletes the given list of episode.
     *
     * @param episodes the list of episodes to delete.
     */
    fun deleteEpisodes(episodes: List<Episode>) {
        screenModelScope.launchNonCancellable {
            try {
                episodes.groupBy { it.animeId }.values.forEach { owned ->
                    val owner = ownerOf(owned.first()) ?: return@forEach
                    downloadManager.deleteEpisodes(
                        owned,
                        owner,
                        sourceManager.getOrStub(owner.source),
                    )
                }
            } catch (e: Throwable) {
                logcat(LogPriority.ERROR, e)
            }
        }
    }

    private fun downloadNewEpisodes(episodes: List<Episode>) {
        screenModelScope.launchNonCancellable {
            val anime = successState?.anime ?: return@launchNonCancellable
            val episodesToDownload = filterEpisodesForDownload.await(anime, episodes)

            if (episodesToDownload.isNotEmpty()) {
                downloadEpisodes(episodesToDownload)
            }
        }
    }

    /**
     * Sets the seen filter and requests an UI update.
     * @param state whether to display only unseen episodes or all episodes.
     */
    fun setUnseenFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.EPISODE_SHOW_UNSEEN
            TriState.ENABLED_NOT -> Anime.EPISODE_SHOW_SEEN
        }
        screenModelScope.launchNonCancellable {
            setAnimeEpisodeFlags.awaitSetUnseenFilter(anime, flag)
        }
    }

    /**
     * Sets the download filter and requests an UI update.
     * @param state whether to display only downloaded episodes or all episodes.
     */
    fun setDownloadedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.EPISODE_SHOW_DOWNLOADED
            TriState.ENABLED_NOT -> Anime.EPISODE_SHOW_NOT_DOWNLOADED
        }

        screenModelScope.launchNonCancellable {
            setAnimeEpisodeFlags.awaitSetDownloadedFilter(anime, flag)
        }
    }

    /**
     * Sets the bookmark filter and requests an UI update.
     * @param state whether to display only bookmarked episodes or all episodes.
     */
    fun setBookmarkedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.EPISODE_SHOW_BOOKMARKED
            TriState.ENABLED_NOT -> Anime.EPISODE_SHOW_NOT_BOOKMARKED
        }

        screenModelScope.launchNonCancellable {
            setAnimeEpisodeFlags.awaitSetBookmarkFilter(anime, flag)
        }
    }

    /**
     * Sets the fillermark filter and requests an UI update.
     * @param state whether to display only fillermarked episodes or all episodes.
     */
    fun setFillermarkedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.EPISODE_SHOW_FILLERMARKED
            TriState.ENABLED_NOT -> Anime.EPISODE_SHOW_NOT_FILLERMARKED
        }

        screenModelScope.launchNonCancellable {
            setAnimeEpisodeFlags.awaitSetFillermarkFilter(anime, flag)
        }
    }

    /**
     * Sets the active display mode.
     * @param mode the mode to set.
     */
    fun setDisplayMode(mode: Long) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeEpisodeFlags.awaitSetDisplayMode(anime, mode)
        }
    }

    /**
     * Sets the sorting method and requests an UI update.
     * @param sort the sorting mode.
     */
    fun setSorting(sort: Long) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeEpisodeFlags.awaitSetSortingModeOrFlipOrder(anime, sort)
        }
    }

    /**
     * Sets whether previews are to be shown or not.
     * @param flag to show previews.
     */
    fun showEpisodePreviews(flag: Long) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeEpisodeFlags.awaitShowEpisodePreviews(anime, flag)
        }
    }

    /**
     * Sets whether summaries are to be shown or not.
     * @param flag to show summaries.
     */
    fun showEpisodeSummaries(flag: Long) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeEpisodeFlags.awaitShowEpisodeSummaries(anime, flag)
        }
    }

    fun setCurrentSettingsAsDefault(applyToExisting: Boolean) {
        val anime = successState?.anime ?: return
        screenModelScope.launchNonCancellable {
            libraryPreferences.setEpisodeSettingsDefault(anime)
            if (applyToExisting) {
                setAnimeDefaultEpisodeFlags.awaitAll()
            }
            snackbarHostState.showSnackbar(
                message = context.stringResource(AYMR.strings.episode_settings_updated),
            )
        }
    }

    /**
     * Sets the season download filter and requests an UI update.
     * @param state whether to display only downloaded seasons or all seasons.
     */
    fun setSeasonDownloadedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_DOWNLOADED
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_NOT_DOWNLOADED
        }

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetDownloadedFilter(anime, flag)
        }
    }

    /**
     * Sets the season seen filter and requests an UI update.
     * @param state whether to display only unseen seasons or all seasons.
     */
    fun setSeasonUnseenFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_UNSEEN
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_SEEN
        }

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetUnseenFilter(anime, flag)
        }
    }

    /**
     * Sets the season started filter and requests an UI update.
     * @param state whether to display only started seasons or all seasons.
     */
    fun setSeasonStartedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_STARTED
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_NOT_STARTED
        }

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetStartedFilter(anime, flag)
        }
    }

    /**
     * Sets the season bookmarked filter and requests an UI update.
     * @param state whether to display only bookmarked seasons or all seasons.
     */
    fun setSeasonBookmarkedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_BOOKMARKED
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_NOT_BOOKMARKED
        }

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetBookmarkedFilter(anime, flag)
        }
    }

    /**
     * Sets the season fillermarked filter and requests an UI update.
     * @param state whether to display only fillermarked seasons or all seasons.
     */
    fun setSeasonFillermarkedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_FILLERMARKED
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_NOT_FILLERMARKED
        }

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetFillermarkedFilter(anime, flag)
        }
    }

    /**
     * Sets the season completed filter and requests an UI update.
     * @param state whether to display only completed seasons or all seasons.
     */
    fun setSeasonCompletedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_COMPLETED
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_NOT_COMPLETED
        }

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetCompletedFilter(anime, flag)
        }
    }

    /**
     * Sets the season sorting method and requests an UI update.
     * @param sort the sorting mode.
     */
    fun setSeasonSorting(sort: Long) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetSortingModeOrFlipOrder(anime, sort)
        }
    }

    /**
     * Sets the season grid display method and requests an UI update.
     * @param mode the display mode.
     */
    fun setSeasonDisplayGridMode(mode: SeasonDisplayMode) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetGridMode(anime, mode)
        }
    }

    /**
     * Sets the season grid size and requests an UI update.
     * @param size the size.
     */
    fun setSeasonDisplayGridSize(size: Int) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetGridSize(anime, size)
        }
    }

    /**
     * Sets the season download overlay and requests an UI update.
     * @param visible the visibility.
     */
    fun setSeasonDownloadOverlay(visible: Boolean) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetDownloadedOverlay(anime, visible)
        }
    }

    /**
     * Sets the season unseen overlay and requests an UI update.
     * @param visible the visibility.
     */
    fun setSeasonUnseenOverlay(visible: Boolean) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetUnseenOverlay(anime, visible)
        }
    }

    /**
     * Sets the season local overlay and requests an UI update.
     * @param visible the visibility.
     */
    fun setSeasonLocalOverlay(visible: Boolean) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetLocalOverlay(anime, visible)
        }
    }

    /**
     * Sets the season lang overlay and requests an UI update.
     * @param visible the visibility.
     */
    fun setSeasonLangOverlay(visible: Boolean) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetLangOverlay(anime, visible)
        }
    }

    /**
     * Sets the season continue overlay and requests an UI update.
     * @param visible the visibility.
     */
    fun setSeasonContinueOverlay(visible: Boolean) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetContinueOverlay(anime, visible)
        }
    }

    /**
     * Sets the active season display mode.
     * @param mode the mode to set.
     */
    fun setSeasonDisplayMode(mode: Long) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetDisplayMode(anime, mode)
        }
    }

    fun setSeasonCurrentSettingsAsDefault(applyToExisting: Boolean) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            libraryPreferences.setSeasonSettingsDefault(anime)
            if (applyToExisting) {
                setAnimeDefaultSeasonFlags.awaitAll()
            }
            snackbarHostState.showSnackbar(
                message = context.stringResource(AYMR.strings.season_settings_updated),
            )
        }
    }

    fun toggleSelection(
        item: EpisodeList.Item,
        selected: Boolean,
        userSelected: Boolean = false,
        fromLongPress: Boolean = false,
        groupEpisodeIds: Set<Long>? = null,
    ) {
        updateSuccessState { successState ->
            val scopedEpisodes = successState.processedEpisodes
                .filter { groupEpisodeIds == null || it.id in groupEpisodeIds }
            val newEpisodes = scopedEpisodes.toMutableList().apply {
                val selectedIndex = indexOfFirst { it.id == item.id }
                if (selectedIndex < 0) return@apply

                val selectedItem = get(selectedIndex)
                if ((selectedItem.selected && selected) || (!selectedItem.selected && !selected)) return@apply

                val firstSelection = none { it.selected }
                set(selectedIndex, selectedItem.copy(selected = selected))
                selectedEpisodeIds.addOrRemove(item.id, selected)

                if (selected && userSelected && fromLongPress) {
                    if (firstSelection) {
                        selectedPositions[0] = selectedIndex
                        selectedPositions[1] = selectedIndex
                    } else {
                        // Try to select the items in-between when possible
                        val range: IntRange
                        if (selectedIndex < selectedPositions[0]) {
                            range = selectedIndex + 1..<selectedPositions[0]
                            selectedPositions[0] = selectedIndex
                        } else if (selectedIndex > selectedPositions[1]) {
                            range = (selectedPositions[1] + 1)..<selectedIndex
                            selectedPositions[1] = selectedIndex
                        } else {
                            // Just select itself
                            range = IntRange.EMPTY
                        }

                        range.forEach {
                            val inbetweenItem = get(it)
                            if (!inbetweenItem.selected) {
                                selectedEpisodeIds.add(inbetweenItem.id)
                                set(it, inbetweenItem.copy(selected = true))
                            }
                        }
                    }
                } else if (userSelected && !fromLongPress) {
                    if (!selected) {
                        if (selectedIndex == selectedPositions[0]) {
                            selectedPositions[0] = indexOfFirst { it.selected }
                        } else if (selectedIndex == selectedPositions[1]) {
                            selectedPositions[1] = indexOfLast { it.selected }
                        }
                    } else {
                        if (selectedIndex < selectedPositions[0]) {
                            selectedPositions[0] = selectedIndex
                        } else if (selectedIndex > selectedPositions[1]) {
                            selectedPositions[1] = selectedIndex
                        }
                    }
                }
            }
            val updatedRows = newEpisodes.associateBy { it.id }
            successState.copy(episodes = successState.episodes.map { updatedRows[it.id] ?: it })
        }
    }

    fun toggleAllSelection(selected: Boolean, groupEpisodeIds: Set<Long>? = null) {
        updateSuccessState { successState ->
            val newEpisodes = successState.episodes.map {
                if (selected && groupEpisodeIds != null && it.id !in groupEpisodeIds) return@map it
                selectedEpisodeIds.addOrRemove(it.id, selected)
                it.copy(selected = selected)
            }
            selectedPositions[0] = -1
            selectedPositions[1] = -1
            successState.copy(episodes = newEpisodes)
        }
    }

    fun invertSelection(groupEpisodeIds: Set<Long>? = null) {
        updateSuccessState { successState ->
            val newEpisodes = successState.episodes.map {
                if (groupEpisodeIds != null && it.id !in groupEpisodeIds) return@map it
                selectedEpisodeIds.addOrRemove(it.id, !it.selected)
                it.copy(selected = !it.selected)
            }
            selectedPositions[0] = -1
            selectedPositions[1] = -1
            successState.copy(episodes = newEpisodes)
        }
    }

    // Episodes list - end

    // Related anime - start

    private fun observeRelatedAnime() {
        screenModelScope.launchIO {
            getRelatedAnime.subscribe(animeId)
                .whileStarted()
                .distinctUntilChanged()
                .collectLatest { relations ->
                    updateSuccessState { it.copy(relatedAnime = relations) }
                }
        }
    }

    fun syncRelatedAnime(forceRefresh: Boolean = false) {
        val state = successState ?: return
        if (!state.source.layerSupportsRelated()) return

        screenModelScope.launchIO {
            updateSuccessState { it.copy(isLoadingRelatedAnime = true) }
            try {
                syncRelatedAnimeWithSource.await(state.anime, forceRefresh)
            } catch (e: Throwable) {
                logcat(LogPriority.ERROR, e) { "Failed to fetch related anime" }
            } finally {
                updateSuccessState { it.copy(isLoadingRelatedAnime = false) }
            }
        }
    }

    // Related anime - end

    // Track sheet - start

    private fun observeTrackers() {
        val anime = successState?.anime ?: return

        screenModelScope.launchIO {
            combine(
                getTracks.subscribe(anime.id).catch { logcat(LogPriority.ERROR, it) },
                trackerManager.loggedInTrackersFlow(),
            ) { animeTracks, loggedInTrackers ->
                // Show only if the service supports this manga's source
                val supportedTrackers = loggedInTrackers.filter {
                    (it as? EnhancedAnimeTracker)?.accept(source!!) ?: true
                }
                val supportedTrackerIds = supportedTrackers.map { it.id }.toHashSet()
                val supportedTrackerTracks = animeTracks.filter { it.trackerId in supportedTrackerIds }
                supportedTrackerTracks.size to supportedTrackers.isNotEmpty()
            }
                .whileStarted()
                .distinctUntilChanged()
                .collectLatest { (trackingCount, hasLoggedInTrackers) ->
                    updateSuccessState {
                        it.copy(
                            trackingCount = trackingCount,
                            hasLoggedInTrackers = hasLoggedInTrackers,
                        )
                    }
                }
        }

        screenModelScope.launchIO {
            combine(
                getTracks.subscribe(anime.id).catch { logcat(LogPriority.ERROR, it) },
                trackerManager.loggedInTrackersFlow(),
            ) { animeTracks, loggedInTrackers ->
                loggedInTrackers
                    .map { service -> AnimeTrackItem(animeTracks.find { it.trackerId == service.id }, service) }
            }
                .distinctUntilChanged()
                .collectLatest { trackItems ->
                    updateSuccessState { it.copy(trackItems = trackItems) }
                    updateAiringTime(successState?.anime ?: anime, trackItems, manualFetch = false)
                }
        }
    }

    private suspend fun updateAiringTime(
        anime: Anime,
        trackItems: List<AnimeTrackItem>,
        manualFetch: Boolean,
    ) {
        val repository = eu.kanade.tachiyomi.data.releases.AiringRepository()
        val result = repository.refresh(anime, force = manualFetch)
        if (result.status == "UNAVAILABLE" || result.status == "UNRESOLVED") return
        val next = repository.entryEvents(anime.id).firstOrNull { it.airingAt > System.currentTimeMillis() }
        val airingEpisodeData = (next?.episode ?: 0) to (next?.airingAt?.div(1000) ?: 0)
        updateSuccessState { it.copy(nextAiringEpisode = airingEpisodeData) }
        eu.kanade.tachiyomi.data.releases.ReleaseReminders.schedule(Injekt.get<android.app.Application>())
    }

    // Track sheet - end

    sealed interface Dialog {
        data class ChangeCategory(
            val anime: Anime,
            val initialSelection: ImmutableList<CheckboxState<Category>>,
        ) : Dialog
        data class DeleteEpisodes(val episodes: List<Episode>) : Dialog
        data class DuplicateAnime(val anime: Anime, val duplicate: Anime) : Dialog
        data class Migrate(val newAnime: Anime, val oldAnime: Anime) : Dialog
        data class SetAnimeFetchInterval(val anime: Anime) : Dialog
        data class ShowQualities(val episode: Episode, val anime: Anime, val source: AnimeSource) : Dialog
        data class ImportEpisodes(val files: List<EpisodeImportCandidate>) : Dialog
        data object ChangeAnimeSkipIntro : Dialog
        data object EpisodeSettingsSheet : Dialog
        data object SeasonSettingsSheet : Dialog
        data object TrackSheet : Dialog
        data object FullImages : Dialog
    }

    fun dismissDialog() {
        updateSuccessState { it.copy(dialog = null) }
    }

    fun showDeleteEpisodeDialog(episodes: List<Episode>) {
        updateSuccessState { it.copy(dialog = Dialog.DeleteEpisodes(episodes)) }
    }

    fun showSettingsDialog() {
        updateSuccessState {
            when (it.anime.fetchType) {
                FetchType.Seasons -> it.copy(dialog = Dialog.SeasonSettingsSheet)
                FetchType.Episodes -> it.copy(dialog = Dialog.EpisodeSettingsSheet)
            }
        }
    }

    fun showTrackDialog() {
        updateSuccessState { it.copy(dialog = Dialog.TrackSheet) }
    }

    fun showImagesDialog() {
        updateSuccessState { it.copy(dialog = Dialog.FullImages) }
    }

    fun showMigrateDialog(duplicate: Anime) {
        val anime = successState?.anime ?: return
        updateSuccessState { it.copy(dialog = Dialog.Migrate(newAnime = anime, oldAnime = duplicate)) }
    }

    fun showAnimeSkipIntroDialog() {
        updateSuccessState { it.copy(dialog = Dialog.ChangeAnimeSkipIntro) }
    }

    private fun showQualitiesDialog(episode: Episode) {
        val owner = ownerOf(episode) ?: return
        updateSuccessState {
            it.copy(dialog = Dialog.ShowQualities(episode, owner, sourceManager.getOrStub(owner.source)))
        }
    }

    data class SeasonEpisodes(
        val anime: Anime,
        val episodes: List<EpisodeList.Item> = emptyList(),
        val loaded: Boolean = false,
        val loading: Boolean = false,
        val failed: Boolean = false,
    )

    sealed interface State {
        @Immutable
        data object Loading : State

        @Immutable
        data class Success(
            val anime: Anime,
            val source: AnimeSource,
            val isFromSource: Boolean,
            val episodes: List<EpisodeList.Item>,
            val seasons: List<AnimeSeasonItem>,
            val seasonEpisodes: Map<Long, SeasonEpisodes> = emptyMap(),
            val requestedSeasons: Set<Long> = emptySet(),
            val guide: GuideSnapshot = GuideSnapshot(),
            val classifications: Map<Long, EpisodeClassification> = emptyMap(),
            val hideGuideFillers: Boolean = false,
            val trackingCount: Int = 0,
            val hasLoggedInTrackers: Boolean = false,
            val relatedAnime: List<AnimeRelationGroup> = emptyList(),
            val isLoadingRelatedAnime: Boolean = false,
            val mangaContinuity: AnimeMangaContinuity.Result? = null,
            val isRefreshingData: Boolean = false,
            val contentStatus: EntryContentStatus = EntryContentStatus.Loading,
            val downloadCounts: EntryDownloadCounts = EntryDownloadCounts(),
            val isImportingEpisodes: Boolean = false,
            val dialog: Dialog? = null,
            val hasPromptedToAddBefore: Boolean = false,
            val trackItems: List<AnimeTrackItem> = emptyList(),
            val nextAiringEpisode: Pair<Int, Long> = Pair(
                anime.nextEpisodeToAir,
                anime.nextEpisodeAiringAt,
            ),
        ) : State {

            val hasContent: Boolean
                get() = when (anime.fetchType) {
                    FetchType.Episodes -> episodes.isNotEmpty()
                    FetchType.Seasons -> seasons.isNotEmpty()
                }

            val isFilm: Boolean by lazy {
                anime.fetchType == FetchType.Episodes &&
                    SourceWorkIdentity.declaredKind(anime.memo["nyanime.work.v1"] as? JsonObject) == WorkKind.FILM
            }

            internal val canImportEpisodes: Boolean
                get() = !isImportingEpisodes && source is AnimeHttpSource && episodes.isNotEmpty()

            fun withGuide(repository: eu.kanade.tachiyomi.data.episodeguide.EpisodeGuideRepository) = copy(
                guide = repository.snapshot(anime),
                hideGuideFillers = repository.hidden(anime),
                classifications = (episodes + seasonEpisodes.values.flatMap { it.episodes }).associate {
                    val episode = it.episode
                    it.id to
                        repository.classification(
                            owner(episode.animeId) ?: anime,
                            episode.url,
                            episode.episodeNumber,
                            episode.fillermark,
                        )
                },
            )

            val processedSeasons by lazy {
                seasons.applySeasonFilters(anime).toList()
            }

            val processedEpisodes by lazy {
                episodes.applyFilters(anime).toList()
            }

            val displayEpisodes: List<EpisodeList.Item> by lazy {
                if (anime.fetchType != FetchType.Seasons) {
                    processedEpisodes
                } else {
                    processedSeasons.flatMap { section ->
                        val child = seasonEpisodes[section.seasonAnime.id]
                        child?.episodes?.applyFilters(child.anime)?.toList().orEmpty()
                    }
                }
            }

            /** Download-next follows season order, then each actual owner's episode ordering. */
            fun nextDownloadEpisodes(): List<Episode> {
                val available = displayEpisodes.filter {
                    !it.episode.seen && it.downloadState == AnimeDownload.State.NOT_DOWNLOADED
                }.map { it.episode }
                if (anime.fetchType != FetchType.Seasons) {
                    val sorted = available.sortedWith(getEpisodeSort(anime))
                    return if (anime.sortDescending()) sorted.reversed() else sorted
                }
                val byOwner = available.groupBy { it.animeId }
                val ordered = if (anime.seasonSortDescending()) processedSeasons.asReversed() else processedSeasons
                return ordered.flatMap { section ->
                    val owner = section.seasonAnime.anime
                    byOwner[owner.id].orEmpty().sortedWith(getEpisodeSort(owner, sortDescending = false))
                }
            }

            fun owner(id: Long): Anime? = if (anime.id == id) {
                anime
            } else {
                seasonEpisodes[id]?.anime ?: seasons.firstOrNull { it.seasonAnime.id == id }?.seasonAnime?.anime
            }

            val episodeListItems by lazy {
                processedEpisodes.insertSeparators { before, after ->
                    val (lowerEpisode, higherEpisode) = if (anime.sortDescending()) {
                        after to before
                    } else {
                        before to after
                    }
                    if (higherEpisode == null) return@insertSeparators null

                    if (lowerEpisode == null) {
                        floor(higherEpisode.episode.episodeNumber)
                            .toInt()
                            .minus(1)
                            .coerceAtLeast(0)
                    } else {
                        calculateEpisodeGap(higherEpisode.episode, lowerEpisode.episode)
                    }
                        .takeIf { it > 0 }
                        ?.let { missingCount ->
                            EpisodeList.MissingCount(
                                id = "${lowerEpisode?.id}-${higherEpisode.id}",
                                count = missingCount,
                            )
                        }
                }
            }

            val trackingAvailable: Boolean
                get() = trackItems.isNotEmpty()

            val airingEpisodeNumber: Double
                get() = nextAiringEpisode.first.toDouble()

            val airingTime: Long
                get() = nextAiringEpisode.second.times(1000L).minus(
                    Calendar.getInstance().timeInMillis,
                )
            val showPreviews: Boolean
                get() = anime.showPreviews()

            val showSummaries: Boolean
                get() = anime.showSummaries()

            /**
             * Applies the view filters to the list of episodes obtained from the database.
             * @return an observable of the list of episodes filtered and sorted.
             */
            private fun List<EpisodeList.Item>.applyFilters(anime: Anime): Sequence<EpisodeList.Item> {
                val isLocalAnime = anime.isLocal()
                val unseenFilter = anime.unseenFilter
                val downloadedFilter = anime.downloadedFilter
                val bookmarkedFilter = anime.bookmarkedFilter
                val fillermarkedFilter = anime.fillermarkedFilter
                val comparator = getEpisodeSort(anime)
                return asSequence()
                    .filter { (episode) -> applyFilter(unseenFilter) { !episode.seen } }
                    .filter { (episode) -> applyFilter(bookmarkedFilter) { episode.bookmark } }
                    .filter { (episode) ->
                        val filler = classifications[episode.id] == EpisodeClassification.FILLER
                        (!hideGuideFillers || !filler) && applyFilter(fillermarkedFilter) { filler }
                    }
                    .filter { applyFilter(downloadedFilter) { it.isDownloaded || isLocalAnime } }
                    .sortedWith { (episode1), (episode2) ->
                        comparator(episode1, episode2)
                    }
            }

            private fun List<AnimeSeasonItem>.applySeasonFilters(anime: Anime): Sequence<AnimeSeasonItem> {
                val unseenFilter = anime.seasonUnseenFilter
                val downloadedFilter = anime.seasonDownloadedFilter
                val startedFilter = anime.seasonStartedFilter
                val completedFilter = anime.seasonCompletedFilter
                val bookmarkedFilter = anime.seasonBookmarkedFilter
                val fillermarkedFilter = anime.seasonFillermarkedFilter

                val comparator = getSeasonSortComparator(anime)
                    .let { if (anime.seasonSortDescending()) it.reversed() else it }
                    .thenComparator(seasonSortAlphabetically)

                return asSequence()
                    .filter { (season) -> applyFilter(unseenFilter) { !season.seen } }
                    .filter { (season) -> applyFilter(startedFilter) { season.hasStarted } }
                    .filter { (season) ->
                        applyFilter(completedFilter) { season.anime.status.toInt() == SAnime.COMPLETED }
                    }
                    .filter { (season) -> applyFilter(bookmarkedFilter) { season.hasBookmarks } }
                    .filter { (season) -> applyFilter(fillermarkedFilter) { season.hasFillermarks } }
                    .filter { applyFilter(downloadedFilter) { it.downloadCount > 0 || it.seasonAnime.anime.isLocal() } }
                    .sortedWith(compareBy(comparator) { it.seasonAnime })
                    .map {
                        val itemAnime = it.seasonAnime.anime
                        AnimeSeasonItem(
                            seasonAnime = it.seasonAnime,
                            downloadCount = if (anime.seasonDownloadedOverlay) it.downloadCount else -1L,
                            unseenCount = if (anime.seasonUnseenOverlay) it.unseenCount else -1L,
                            isLocal = anime.seasonLocalOverlay && it.isLocal,
                            sourceLanguage = if (anime.seasonLangOverlay) it.sourceLanguage else "",
                            showContinueOverlay =
                            anime.seasonContinueOverlay &&
                                it.unseenCount > 0 &&
                                itemAnime.fetchType == FetchType.Episodes,
                        )
                    }
            }
        }
    }
}

@Immutable
sealed class EpisodeList {
    @Immutable
    data class MissingCount(
        val id: String,
        val count: Int,
    ) : EpisodeList()

    @Immutable
    data class Item(
        val episode: Episode,
        val downloadState: AnimeDownload.State,
        val downloadProgress: Int,
        val download: AnimeDownload? = null,
        val selected: Boolean = false,
    ) : EpisodeList() {
        val id = episode.id
        val isDownloaded = downloadState == AnimeDownload.State.DOWNLOADED
    }
}
