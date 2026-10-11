package eu.kanade.presentation.entries.manga

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import eu.kanade.presentation.discovery.manga.MangaSourceAction
import eu.kanade.presentation.entries.details.DetailMetadata
import eu.kanade.presentation.entries.manga.components.ExpandableMangaDescription
import eu.kanade.presentation.entries.manga.components.MangaAnimeContinuityCard
import eu.kanade.presentation.workinfo.WorkInformationSection
import eu.kanade.presentation.workinfo.WorkLanguageNote
import eu.kanade.presentation.workinfo.rememberMangaWorkInfo
import eu.kanade.tachiyomi.data.discovery.MangaHomeItem
import eu.kanade.tachiyomi.data.track.MangaAnimeContinuity
import eu.kanade.tachiyomi.data.workinfo.WorkInformationPresentation
import eu.kanade.tachiyomi.source.manga.getNameForMangaInfo
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreenModel
import eu.kanade.tachiyomi.util.system.copyToClipboard
import tachiyomi.domain.entries.anime.model.Anime

@Composable
internal fun MangaEntryInformation(
    state: MangaScreenModel.State.Success,
    relatedManga: @Composable () -> Unit,
    onSearch: (String, Boolean) -> Unit,
    onTagSearch: (String) -> Unit,
    onOpenAnime: (Anime) -> Unit,
    onSearchAnime: (String) -> Unit,
    onRetryAnime: () -> Unit,
) {
    val context = LocalContext.current
    val manga = state.manga
    val workInfo = rememberMangaWorkInfo(state)
    val description = WorkInformationPresentation.description(manga.description, workInfo.information)

    DetailMetadata(manga.title, manga.author, manga.artist, state.source.getNameForMangaInfo(), onSearch)
    MangaSourceAction(MangaHomeItem(manga), discover = true)
    ExpandableMangaDescription(
        defaultExpandState = true,
        description = description.text,
        tagsProvider = { manga.genre },
        onTagSearch = onTagSearch,
        onCopyTagToClipboard = { context.copyToClipboard(it, it) },
    )
    if (description.fromCatalogue) workInfo.information?.let { WorkLanguageNote(it) }
    relatedManga()
    if (state.animeContinuity is MangaAnimeContinuity.Result.Found ||
        state.animeContinuity == MangaAnimeContinuity.Result.Unavailable
    ) {
        MangaAnimeContinuityCard(state.animeContinuity, onOpenAnime, onSearchAnime, onRetryAnime)
    }
    WorkInformationSection(workInfo, hasSourceStatus = manga.status != 0L)
}
