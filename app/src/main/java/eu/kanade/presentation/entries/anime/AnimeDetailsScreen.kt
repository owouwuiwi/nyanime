package eu.kanade.presentation.entries.anime

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import aniyomi.domain.anime.SeasonAnime
import eu.kanade.domain.entries.anime.model.episodesFiltered
import eu.kanade.domain.entries.anime.model.seasonsFiltered
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.releases.ReleaseFollowAction
import eu.kanade.presentation.entries.DownloadAction
import eu.kanade.presentation.entries.anime.components.EpisodeDownloadAction
import eu.kanade.presentation.entries.anime.components.EpisodeDownloadIndicator
import eu.kanade.presentation.entries.anime.components.getSwipeAction
import eu.kanade.presentation.entries.components.EntryDownloadsSummary
import eu.kanade.presentation.entries.details.DetailAction
import eu.kanade.presentation.entries.details.DetailDownloadActions
import eu.kanade.presentation.entries.details.DetailEpisodeSection
import eu.kanade.presentation.entries.details.DetailEpisodeSections
import eu.kanade.presentation.entries.details.DetailPart
import eu.kanade.presentation.entries.details.DetailResume
import eu.kanade.presentation.entries.details.TitleDetailsIcons
import eu.kanade.presentation.entries.details.TitleDetailsScreen
import eu.kanade.presentation.entries.details.detailStatus
import eu.kanade.presentation.entries.details.rememberDetailDateFormatter
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.privacy.contentPrivacyRegion
import eu.kanade.presentation.privacy.nsfwPrivacy
import eu.kanade.presentation.share.ContentShareDialog
import eu.kanade.presentation.util.formatEpisodeNumber
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.data.discovery.ResumeEpisodeSelector
import eu.kanade.tachiyomi.data.releases.ReleaseMedium
import eu.kanade.tachiyomi.data.releases.ReleaseStore
import eu.kanade.tachiyomi.data.share.ContentLink
import eu.kanade.tachiyomi.data.share.SharedMedium
import eu.kanade.tachiyomi.source.anime.getNameForAnimeInfo
import eu.kanade.tachiyomi.ui.browse.anime.extension.details.AnimeSourcePreferencesScreen
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreenModel
import eu.kanade.tachiyomi.ui.entries.anime.EpisodeList
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.privacy.PrivacyArea
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import me.saket.swipe.SwipeableActionsBox
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.group
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.anime.model.StubAnimeSource
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import androidx.compose.ui.res.stringResource as androidStringResource
import tachiyomi.core.common.i18n.stringResource as localized

@Composable
internal fun AnimeDetailsScreen(
    state: AnimeScreenModel.State.Success,
    information: @Composable () -> Unit,
    snackbarHostState: SnackbarHostState,
    nextUpdate: Instant?,
    episodeSwipeStartAction: LibraryPreferences.EpisodeSwipeAction,
    episodeSwipeEndAction: LibraryPreferences.EpisodeSwipeAction,
    alwaysUseExternalPlayer: Boolean,
    navigateUp: () -> Unit,
    onEpisodeClicked: (episode: Episode, alt: Boolean) -> Unit,
    onDownloadEpisode: ((List<EpisodeList.Item>, EpisodeDownloadAction) -> Unit)?,
    onAddToLibraryClicked: () -> Unit,
    onWebViewClicked: (() -> Unit)?,
    onWebViewLongClicked: (() -> Unit)?,
    onTrackingClicked: (() -> Unit)?,

    onFilterButtonClicked: () -> Unit,
    onRefresh: () -> Unit,
    onSearch: (query: String, global: Boolean) -> Unit,

    // For cover dialog
    onCoverClicked: () -> Unit,

    // For top action menu
    onShareClicked: (() -> Unit)?,
    onDownloadActionClicked: ((DownloadAction) -> Unit)?,
    onImportEpisodes: (() -> Unit)?,
    onChangeAudioLanguage: (() -> Unit)?,
    onEditEpisodeTitle: (Episode) -> Unit,
    repeatAction: AppBar.OverflowAction?,
    onEntryMerge: (() -> Unit)? = null,
    onEditCategoryClicked: (() -> Unit)?,
    onEditFetchIntervalClicked: (() -> Unit)?,
    onMigrateClicked: (() -> Unit)?,
    changeAnimeSkipIntro: (() -> Unit)?,

    // For bottom action menu
    onMultiBookmarkClicked: (List<Episode>, bookmarked: Boolean) -> Unit,
    onMultiFillermarkClicked: (List<Episode>, fillermarked: Boolean) -> Unit,
    onMultiMarkAsSeenClicked: (List<Episode>, markAsSeen: Boolean) -> Unit,
    onMarkPreviousAsSeenClicked: (Episode) -> Unit,
    onMultiDeleteClicked: (List<Episode>) -> Unit,

    // For episode swipe
    onEpisodeSwipe: (EpisodeList.Item, LibraryPreferences.EpisodeSwipeAction) -> Unit,

    // Episode selection

    // Season clicked
    onSeasonClicked: (SeasonAnime) -> Unit,

    onExpandEpisodeSeason: (Long, Boolean) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val anime = state.anime
    val isSeasons = anime.fetchType == FetchType.Seasons
    val episodes = state.displayEpisodes
    val episodeById = remember(episodes) { episodes.associateBy { it.id } }
    val seasons = state.processedSeasons
    val resumeSeason = remember(seasons, anime.seasonSortDescending()) {
        DetailResume.season(seasons.map { it.seasonAnime }, anime.seasonSortDescending())
    }.takeIf { isSeasons }
    val owner = resumeSeason?.anime ?: anime
    val candidates = remember(episodes, owner.id) {
        episodes.mapNotNull { item -> item.episode.takeIf { it.animeId == owner.id } }
    }
    val needsSelector = remember(candidates) {
        candidates.any { !it.seen && (it.lastSecondSeen > 0 || candidates.size > 1) }
    }
    var selectedId by remember(owner.id, candidates) { mutableStateOf<Long?>(null) }
    var resolving by remember(owner.id, candidates) { mutableStateOf(needsSelector) }
    LaunchedEffect(owner.id, candidates) {
        if (!needsSelector) return@LaunchedEffect
        selectedId = try {
            Injekt.get<ResumeEpisodeSelector>().selectForAnime(owner.id) { it.id in episodeById }?.episode?.id
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        resolving = false
    }
    val current = remember(candidates, owner.sortDescending(), selectedId) {
        DetailResume.episode(candidates, owner.sortDescending(), selectedId)
    }
    var noticesReady by remember(anime.id) { mutableStateOf(false) }
    val store = remember { ReleaseStore() }
    val noticeEntries =
        remember(anime.id, state.seasons) { state.seasons.mapTo(mutableSetOf(anime.id)) { it.seasonAnime.id } }
    val newIds by remember(noticeEntries) {
        store.noticeFlow(ReleaseMedium.ANIME).map { notices ->
            notices.filter { it.entryId in noticeEntries }.mapTo(mutableSetOf()) { it.itemId }
        }
            .onEach { noticesReady = true }
            .catch {
                noticesReady = true
                emit(mutableSetOf())
            }
    }.collectAsState(initial = emptySet())
    val watchedLabel = androidStringResource(R.string.detail_watched)
    val offlineLabel = androidStringResource(R.string.detail_offline)
    val bookmarkLabel = androidStringResource(R.string.detail_bookmark)
    val fillerLabel = androidStringResource(R.string.detail_filler)
    val dateText = rememberDetailDateFormatter()
    val parts =
        remember(
            episodes.map {
                it.episode to it.isDownloaded
            },
            state.classifications,
            newIds,
            anime.displayMode,
            state.showPreviews,
            state.showSummaries,
            dateText,
        ) {
            episodes.map { item ->
                val episode = item.episode
                val number = formatEpisodeNumber(episode.episodeNumber).takeIf { episode.episodeNumber >= 0 } ?: "—"
                DetailPart(
                    id = item.id, number = number,
                    title =
                    if (anime.displayMode == Anime.EPISODE_DISPLAY_NUMBER) {
                        context.localized(
                            AYMR.strings.display_mode_episode,
                            number,
                        )
                    } else {
                        episode.displayName
                    },

                    information = listOfNotNull(
                        if (episode.seen) {
                            watchedLabel
                        } else if (episode.lastSecondSeen > 0) {
                            detailTime(episode.lastSecondSeen)
                        } else {
                            dateText(episode.dateUpload)
                        },
                        episode.scanlator?.takeIf { it.isNotBlank() && it != episode.group?.title },
                        offlineLabel.takeIf { item.isDownloaded },
                        bookmarkLabel.takeIf { episode.bookmark },

                    ).joinToString(" · "),
                    badge = state.classifications[episode.id]?.takeIf {
                        it in
                            listOf(
                                eu.kanade.tachiyomi.data.episodeguide.EpisodeClassification.FILLER,
                                eu.kanade.tachiyomi.data.episodeguide.EpisodeClassification.MIXED,
                            )
                    }?.let { type ->
                        {
                            eu.kanade.presentation.episodeguide.EpisodeGuideBadge(
                                state.owner(episode.animeId) ?: anime,
                                episode,
                                type,
                            )
                        }
                    },
                    completed = episode.seen, bookmarked = episode.bookmark, offline = item.isDownloaded,
                    fresh = item.id in newIds && !episode.seen,
                    progress =
                    if (episode.totalSeconds > 0 && !episode.seen) {
                        episode.lastSecondSeen.toFloat() / episode.totalSeconds
                    } else {
                        0f
                    },

                    preview = episode.previewUrl.takeIf { state.showPreviews },
                    summary = episode.summary.takeIf { state.showSummaries },
                    group = episode.group,
                    sequence = episode.episodeNumber.takeIf { it.isFinite() && it >= 0 },
                    started = episode.lastSecondSeen > 0 && !episode.seen,

                )
            }
        }
    val partById = remember(parts) { parts.associateBy { it.id } }
    val episodeSections = if (isSeasons) {
        val partsByOwner = parts.groupBy { episodeById[it.id]?.episode?.animeId }
        seasons.map { item ->
            val season = item.seasonAnime
            val loaded = state.seasonEpisodes[season.id]
            val ownedParts = partsByOwner[season.id].orEmpty()
            DetailEpisodeSection(
                key = "native:${season.id}",
                title = season.anime.title,
                parts = ownedParts,
                total = if (loaded?.loaded == true &&
                    (!loaded.loading && !loaded.failed || loaded.episodes.isNotEmpty())
                ) {
                    loaded.episodes.size
                } else {
                    season.totalCount.takeIf { it > 0 }?.toInt()
                },
                completed =
                loaded?.episodes?.takeIf { it.isNotEmpty() }?.count { it.episode.seen } ?: season.seenCount.toInt(),
                loaded = loaded?.loaded == true,
                loading = loaded?.loading == true,
                failed = loaded?.failed == true,
                canOpen = true,
                directOpen = season.anime.fetchType != FetchType.Episodes,
            )
        }
    } else {
        // Totals include episodes hidden by native filters; only rows follow those filters.
        val all = state.episodes.map { item ->
            partById[item.id] ?: DetailPart(
                item.id, "", item.episode.displayName, "", item.episode.seen,
                item.episode.bookmark, item.isDownloaded, false, group = item.episode.group,
            )
        }
        DetailEpisodeSections.fromParts(all, androidStringResource(R.string.episode_section_other), parts)
    }
    val rewatch = current?.seen == true
    val keepPosition = !rewatch || remember { Injekt.get<PlayerPreferences>().preserveWatchingPosition().get() }
    val watchStarted = episodes.any { it.episode.seen || it.episode.lastSecondSeen > 0 } ||
        state.episodes.any { it.episode.seen || it.episode.lastSecondSeen > 0 } ||
        state.seasons.any { it.seasonAnime.hasStarted }
    val automaticFollowed = anime.favorite || state.trackingCount > 0 || watchStarted
    val currentNumber = current?.episodeNumber
        ?.takeIf { it >= 0 && it.isFinite() && !(state.isFilm && state.episodes.size == 1) }
        ?.let(::formatEpisodeNumber)
    val primary = when {
        current == null && resumeSeason != null -> androidStringResource(R.string.detail_open_season)
        current == null -> androidStringResource(R.string.detail_empty_parts)
        currentNumber != null -> androidStringResource(
            when {
                rewatch -> R.string.detail_rewatch
                watchStarted -> R.string.detail_resume_watch
                else -> R.string.detail_start_watch
            },
            currentNumber,
        )
        rewatch -> androidStringResource(R.string.detail_watch_again)
        watchStarted -> stringResource(MR.strings.action_resume)
        else -> androidStringResource(R.string.detail_play)
    }
    val resumeInfo = listOfNotNull(
        current?.takeIf { keepPosition && it.lastSecondSeen > 0 }?.let {
            detailTime(it.lastSecondSeen) + if (it.totalSeconds > 0) " / " + detailTime(it.totalSeconds) else ""
        } ?: current?.totalSeconds?.takeIf { it > 0 }?.let(::detailTime),
        resumeSeason?.anime?.title ?: current?.group?.title,
        current?.displayName?.takeIf { currentNumber == null && !state.isFilm && it.isNotBlank() },
    ).joinToString(" · ")
    val navigator = LocalNavigator.currentOrThrow
    val sourceSettings: (() -> Unit)? = {
        navigator.push(AnimeSourcePreferencesScreen(state.source.id))
    }.takeIf { state.source is ConfigurableAnimeSource }
    val menu = buildList {
        onTrackingClicked?.let {
            add(
                DetailAction(
                    androidStringResource(R.string.detail_tracking) +
                        if (state.trackingCount > 0) " · ${state.trackingCount}" else "",
                    TitleDetailsIcons.Checks,
                    it,
                ),
            )
        }
        onWebViewClicked?.let {
            add(
                DetailAction(
                    androidStringResource(R.string.detail_web),
                    TitleDetailsIcons.Globe,
                    it,
                ),
            )
        }
        onWebViewLongClicked?.let {
            add(
                DetailAction(
                    stringResource(MR.strings.action_copy_to_clipboard),
                    TitleDetailsIcons.Share,
                    it,
                ),
            )
        }
        add(DetailAction(androidStringResource(R.string.detail_cover), TitleDetailsIcons.Info, onCoverClicked))
        onChangeAudioLanguage?.let {
            add(DetailAction(androidStringResource(R.string.player_show_audio_language), TitleDetailsIcons.Globe, it))
        }
        onImportEpisodes?.let {
            add(DetailAction(androidStringResource(R.string.episode_import_action), TitleDetailsIcons.Download, it))
        }
        repeatAction?.let { add(DetailAction(it.title, TitleDetailsIcons.Refresh, it.onClick)) }
        add(DetailAction(androidStringResource(R.string.detail_refresh), TitleDetailsIcons.Refresh, onRefresh))
        onEntryMerge?.let {
            add(DetailAction(androidStringResource(R.string.entry_merge_title), TitleDetailsIcons.Share, it))
        }
        onEditCategoryClicked?.let {
            add(
                DetailAction(
                    stringResource(MR.strings.action_edit_categories),
                    TitleDetailsIcons.Bookmark,
                    it,
                ),
            )
        }
        onEditFetchIntervalClicked?.let {
            add(
                DetailAction(
                    androidStringResource(R.string.detail_update_interval),
                    TitleDetailsIcons.Clock,
                    it,
                ),
            )
        }
        onMigrateClicked?.let {
            add(
                DetailAction(
                    stringResource(MR.strings.action_migrate),
                    TitleDetailsIcons.Globe,
                    it,
                ),
            )
        }
        sourceSettings?.let { add(DetailAction(stringResource(AYMR.strings.settings), TitleDetailsIcons.Filter, it)) }
        changeAnimeSkipIntro?.let {
            add(
                DetailAction(
                    stringResource(AYMR.strings.action_change_intro_length),
                    TitleDetailsIcons.Clock,
                    it,
                ),
            )
        }
        add(
            DetailAction(
                androidStringResource(R.string.detail_search_title),
                TitleDetailsIcons.Search,
            ) {
                onSearch(
                    anime.title,
                    true,
                )
            },
        )
        add(
            DetailAction(androidStringResource(R.string.detail_search_source), TitleDetailsIcons.Search) {
                onSearch(anime.title, false)
            },
        )
        addAll(DetailDownloadActions(false, onDownloadActionClicked))
    }
    TitleDetailsScreen(
        entryId = anime.id, manga = false, title = anime.title,
        kicker = androidStringResource(R.string.detail_anime) + " · " + detailStatus(anime.status),
        subtitle = state.source.getNameForAnimeInfo(),

        artwork = anime, backgroundArtwork = !anime.backgroundUrl.isNullOrBlank(),
        parts = parts,
        currentId = current?.id,
        episodeSections = episodeSections,
        countEpisodeSections = isSeasons,
        initialEpisodeSection = resumeSeason?.let { "native:${it.id}" },
        onExpandEpisodeSection = { key, retry ->
            if (isSeasons) {
                val owner = seasons.firstOrNull { "native:${it.seasonAnime.id}" == key }?.seasonAnime
                if (owner?.anime?.fetchType == FetchType.Episodes) onExpandEpisodeSeason(owner.id, retry)
            }
        },
        onOpenEpisodeSection = { key ->
            seasons.firstOrNull { "native:${it.seasonAnime.id}" == key }?.let { onSeasonClicked(it.seasonAnime) }
        },

        primaryText = primary,
        primaryInformation = resumeInfo,
        primaryEnabled = current != null || resumeSeason != null,
        primaryLoading = resolving ||
            (state.isRefreshingData && current == null && resumeSeason == null) ||
            (
                resumeSeason != null &&
                    owner.fetchType == FetchType.Episodes &&
                    current == null &&
                    state.seasonEpisodes[owner.id]?.loading != false
                ),

        totalCount = if (isSeasons) state.seasons.size else state.episodes.size,
        completedCount =
        if (isSeasons) {
            state.seasons.count { it.seasonAnime.totalCount > 0 && it.seasonAnime.seen }
        } else {
            state.episodes.count { it.episode.seen }
        },

        noticeLoading = !noticesReady,
        favorite = anime.favorite, refreshing = state.isRefreshingData,
        sourceAvailable = state.source !is StubAnimeSource,
        hasFilters = if (isSeasons) state.anime.seasonsFiltered() else state.anime.episodesFiltered(),

        filterKey = if (isSeasons) anime.seasonFlags else anime.episodeFlags,
        modifier = Modifier.contentPrivacyRegion(PrivacyArea.DETAILS, anime).nsfwPrivacy(anime),
        snackbar = snackbarHostState,
        onBack = navigateUp,
        onContinue = {
            if (current != null) {
                onEpisodeClicked(current, false)
            } else if (resumeSeason != null) {
                onSeasonClicked(resumeSeason)
            }
        },
        onLibrary = onAddToLibraryClicked,
        onCover = onCoverClicked, onFilter = onFilterButtonClicked, onRefresh = onRefresh,
        onShare = onShareClicked, onEditCategories = onEditCategoryClicked,
        onTracking = onTrackingClicked,
        showInformationAction = true,
        trackingSubject = it.lorelore.nyanime.tracking.TrackingSubject(
            it.lorelore.nyanime.tracking.TrackingMedium.ANIME,
            anime.source,
            anime.url,
        ),
        onSource = onWebViewClicked,
        onOpenPart = { id ->
            episodeById[id]?.let { onEpisodeClicked(it.episode, false) }
        },
        follow = {
            ReleaseFollowAction(
                ReleaseMedium.ANIME,
                anime.id,
                automaticFollowed,

                detailsStyle = true,
            )
        },
        details = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                information()
            }
        },
        partLabel = androidStringResource(if (isSeasons) R.string.detail_seasons else R.string.detail_episodes),
        partControls = if (onDownloadEpisode !=
            null
        ) {
            ({ EntryDownloadsSummary(state.downloadCounts, manga = false) })
        } else {
            null
        },
        actions = menu,
        partActions = { ids, clear ->
            val selected = episodes.filter { it.id in ids }
            val selectedEpisodes = selected.map { it.episode }
            buildList {
                selectedEpisodes.singleOrNull()?.let { episode ->
                    add(
                        DetailAction(androidStringResource(R.string.entry_episode_edit_title), TitleDetailsIcons.Edit) {
                            clear()
                            onEditEpisodeTitle(episode)
                        },
                    )
                }
                if (selected.isNotEmpty()) {
                    if (onDownloadEpisode != null) {
                        add(
                            DetailAction(androidStringResource(R.string.detail_download), TitleDetailsIcons.Download) {
                                clear()
                                onDownloadEpisode(selected, EpisodeDownloadAction.START)
                            },
                        )
                    }
                    add(
                        DetailAction(androidStringResource(R.string.detail_mark_watched), TitleDetailsIcons.Checks) {
                            clear()
                            onMultiMarkAsSeenClicked(selectedEpisodes, true)
                        },
                    )
                    add(
                        DetailAction(androidStringResource(R.string.detail_bookmark), TitleDetailsIcons.Bookmark) {
                            clear()
                            onMultiBookmarkClicked(selectedEpisodes, true)
                        },
                    )
                    add(
                        DetailAction(stringResource(AYMR.strings.action_mark_as_unseen), TitleDetailsIcons.Refresh) {
                            clear()
                            onMultiMarkAsSeenClicked(selectedEpisodes, false)
                        },
                    )
                    add(
                        DetailAction(
                            stringResource(AYMR.strings.action_remove_bookmark_episode),
                            TitleDetailsIcons.Bookmark,
                        ) {
                            clear()
                            onMultiBookmarkClicked(selectedEpisodes, false)
                        },
                    )
                    add(
                        DetailAction(fillerLabel, TitleDetailsIcons.Info) {
                            clear()
                            onMultiFillermarkClicked(selectedEpisodes, true)
                        },
                    )
                    add(
                        DetailAction(androidStringResource(R.string.detail_remove_filler), TitleDetailsIcons.Info) {
                            clear()
                            onMultiFillermarkClicked(selectedEpisodes, false)
                        },
                    )
                    if (selected.any { it.isDownloaded }) {
                        add(
                            DetailAction(stringResource(MR.strings.action_delete), TitleDetailsIcons.Trash) {
                                clear()
                                onMultiDeleteClicked(selectedEpisodes)
                            },
                        )
                    }
                    if (selected.size == 1) {
                        val episode = selected.single().episode
                        add(
                            DetailAction(
                                androidStringResource(R.string.detail_previous_watched),
                                TitleDetailsIcons.Checks,
                            ) {
                                clear()
                                onMarkPreviousAsSeenClicked(episode)
                            },
                        )
                        add(
                            DetailAction(
                                androidStringResource(
                                    if (alwaysUseExternalPlayer) {
                                        R.string.detail_internal_player
                                    } else {
                                        R.string.detail_external_player
                                    },
                                ),
                                TitleDetailsIcons.Play,
                            ) {
                                clear()
                                onEpisodeClicked(episode, true)
                            },
                        )
                        if (onShareClicked != null) {
                            add(
                                DetailAction(stringResource(MR.strings.action_share), TitleDetailsIcons.Share) {
                                    ContentShareDialog.show(
                                        context,
                                        ContentLink(
                                            medium = SharedMedium.ANIME,
                                            sourceId = anime.source,
                                            sourceName = state.source.name,
                                            entryUrl = state.owner(episode.animeId)?.url ?: anime.url,
                                            title = state.owner(episode.animeId)?.title ?: anime.title,
                                            itemUrl = episode.url,
                                            itemTitle = episode.displayName,
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        },
        download = { id ->
            episodeById[id]?.let { item ->
                onDownloadEpisode?.let { onDownload ->
                    EpisodeDownloadIndicator(
                        detailsStyle = true,
                        enabled = true,
                        downloadStateProvider = { item.downloadState },
                        downloadProgressProvider = { item.downloadProgress },
                        download = item.download,
                        onClick = { onDownload(listOf(item), it) },
                    )
                }
            }
        },
        swipe = { part, content ->
            val item = episodeById[part.id]
            if (item == null) {
                content()
            } else {
                SwipeableActionsBox(
                    startActions = listOfNotNull(
                        getSwipeAction(
                            episodeSwipeStartAction,
                            item.episode.seen,
                            item.episode.bookmark,
                            item.episode.fillermark,
                            item.downloadState,
                            MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            onEpisodeSwipe(
                                item,
                                episodeSwipeStartAction,
                            )
                        },
                    ),

                    endActions = listOfNotNull(
                        getSwipeAction(
                            episodeSwipeEndAction,
                            item.episode.seen,
                            item.episode.bookmark,
                            item.episode.fillermark,
                            item.downloadState,
                            MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            onEpisodeSwipe(
                                item,
                                episodeSwipeEndAction,
                            )
                        },
                    ),

                    swipeThreshold = 56.dp,
                    backgroundUntilSwipeThreshold = MaterialTheme.colorScheme.background,
                ) { content() }
            }
        },
    )
}

private fun detailTime(value: Long): String {
    val seconds = value.coerceAtLeast(0) / 1000
    return if (seconds >= 3600) {
        "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    } else {
        "%d:%02d".format(seconds / 60, seconds % 60)
    }
}
