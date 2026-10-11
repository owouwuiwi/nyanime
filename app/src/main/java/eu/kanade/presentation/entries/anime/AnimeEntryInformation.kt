package eu.kanade.presentation.entries.anime

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import eu.kanade.presentation.components.releases.ScheduleEpisodeCard
import eu.kanade.presentation.entries.anime.components.AnimeMangaContinuityCard
import eu.kanade.presentation.entries.anime.components.ExpandableAnimeDescription
import eu.kanade.presentation.entries.anime.components.NextEpisodeAiringListItem
import eu.kanade.presentation.entries.anime.components.UltraTitleSummary
import eu.kanade.presentation.entries.details.DetailMetadata
import eu.kanade.presentation.episodeguide.EpisodeGuideEntry
import eu.kanade.presentation.util.formatEpisodeNumber
import eu.kanade.presentation.workinfo.WorkInformationSection
import eu.kanade.presentation.workinfo.WorkLanguageNote
import eu.kanade.presentation.workinfo.rememberAnimeWorkInfo
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.track.AnimeMangaContinuity
import eu.kanade.tachiyomi.data.workinfo.WorkInformationPresentation
import eu.kanade.tachiyomi.source.anime.getNameForAnimeInfo
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreenModel
import eu.kanade.tachiyomi.util.system.copyToClipboard
import it.lorelore.nyanime.presentation.themes.AnimeThemeSection
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.source.local.entries.anime.isLocal

@Composable
internal fun AnimeEntryInformation(
    state: AnimeScreenModel.State.Success,
    continuity: AnimeMangaContinuity.Result?,
    onSearch: (String, Boolean) -> Unit,
    onTagSearch: (String) -> Unit,
    onOpenManga: (Manga, Double?) -> Unit,
    onSearchManga: (String) -> Unit,
    onRetryContinuity: () -> Unit,
    onOpenRelated: (Anime) -> Unit,
    onSearchRelated: (Anime) -> Unit,
    relatedDisplayMode: LibraryDisplayMode,
    showNextEpisodeAirTime: Boolean,
) {
    val context = LocalContext.current
    val anime = state.anime
    val workInfo = rememberAnimeWorkInfo(state)
    val description = WorkInformationPresentation.description(anime.description, workInfo.information)
    val isSeasons = anime.fetchType == FetchType.Seasons

    DetailMetadata(anime.title, anime.author, anime.artist, state.source.getNameForAnimeInfo(), onSearch)
    ExpandableAnimeDescription(
        defaultExpandState = true,
        description = description.text,
        tagsProvider = { anime.genre },
        onTagSearch = onTagSearch,
        onCopyTagToClipboard = { context.copyToClipboard(it, it) },
        relations = state.relatedAnime,
        onRelatedClick = onOpenRelated,
        onRelatedLongClick = onSearchRelated,
        relatedDisplayMode = relatedDisplayMode,
    )
    if (description.fromCatalogue) workInfo.information?.let { WorkLanguageNote(it) }
    if (showNextEpisodeAirTime) {
        ScheduleEpisodeCard(anime.id) {
            if (state.airingTime > 0L && anime.status.toInt() != SAnime.COMPLETED) {
                NextEpisodeAiringListItem(
                    title = stringResource(
                        AYMR.strings.display_mode_episode,
                        formatEpisodeNumber(state.airingEpisodeNumber),
                    ),
                    airingAtMillis = state.nextAiringEpisode.second * 1000L,
                )
            }
        }
    }
    if (!isSeasons) EpisodeGuideEntry(anime, state.episodes.map { it.episode }, workInfo.information?.work)
    AnimeThemeSection(workInfo, isSeasons)
    if (continuity is AnimeMangaContinuity.Result.Found || continuity == AnimeMangaContinuity.Result.Unavailable) {
        AnimeMangaContinuityCard(continuity, onOpenManga, onSearchManga, onRetryContinuity)
    }
    if (!anime.isLocal()) {
        UltraTitleSummary(anime, state.episodes.filter { it.isDownloaded }.map { it.episode })
    }
    WorkInformationSection(workInfo, hasSourceStatus = anime.status != 0L)
}
