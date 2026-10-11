package eu.kanade.tachiyomi.data.backup.create

import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.data.backup.includeLinkedBackupEntries
import eu.kanade.tachiyomi.data.backup.models.BackupHiddenResumeState
import eu.kanade.tachiyomi.data.backup.models.BackupReleaseSubscription
import tachiyomi.data.entries.anime.AnimeMapper
import tachiyomi.data.entries.manga.MangaMapper
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.data.handlers.manga.MangaDatabaseHandler
import tachiyomi.domain.entries.anime.interactor.GetAnimeFavorites
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.entries.manga.interactor.GetMangaFavorites
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.repository.MangaRepository
import tachiyomi.domain.entries.merge.model.EntryMerge
import tachiyomi.domain.entries.merge.model.MergeEntryRef
import tachiyomi.domain.entries.merge.model.MergeMedia
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Resolve only the requested library records, before encoding any backup data. */
internal class BackupLibrarySelection(
    private val animeRepository: AnimeRepository,
    private val mangaRepository: MangaRepository,
    private val getAnimeFavorites: GetAnimeFavorites,
    private val getMangaFavorites: GetMangaFavorites,
    private val animeHandler: AnimeDatabaseHandler = Injekt.get(),
    private val mangaHandler: MangaDatabaseHandler = Injekt.get(),
) {
    suspend fun anime(
        options: BackupOptions,
        hidden: BackupHiddenResumeState?,
        subscriptions: List<BackupReleaseSubscription>,
        groups: List<EntryMerge>,
    ): List<Anime> {
        if (!options.libraryEntries) return emptyList()
        val watched = when {
            !options.readEntries -> emptyList()
            options.history -> animeHandler.awaitList {
                animehistoryQueries.getNonLibraryAnimeForBackup(AnimeMapper::mapAnime)
            }
            else -> animeRepository.getWatchedAnimeNotInLibrary()
        }
        val hiddenAnime = hidden?.entries.orEmpty().mapNotNull { entry ->
            animeRepository.getAnimeByUrlAndSourceId(entry.url, entry.source)
        }
        val followed = subscriptions.filter { it.medium == "ANIME" }.mapNotNull {
            animeRepository.getAnimeByUrlAndSourceId(it.url, it.source)
        }
        val entries = includeLinkedBackupEntries(
            getAnimeFavorites.await() + watched + hiddenAnime + followed,
            groups.filter { it.media == MergeMedia.Anime },
            { anime -> anime.url.takeIf(String::isNotBlank)?.let { MergeEntryRef(anime.source, it) } },
        ) { member -> animeRepository.getAnimeByUrlAndSourceId(member.url, member.sourceId) }
            .distinctBy { it.id }
        val seasons = entries.filter { it.fetchType == FetchType.Seasons }.flatMap {
            animeRepository.getAnimeSeasonsById(it.id).map { season -> season.anime }
        }
        return (entries + seasons).distinctBy { it.id }
    }

    suspend fun manga(
        options: BackupOptions,
        subscriptions: List<BackupReleaseSubscription>,
        groups: List<EntryMerge>,
    ): List<Manga> {
        if (!options.libraryEntries) return emptyList()
        val read = when {
            !options.readEntries -> emptyList()
            options.history -> mangaHandler.awaitList {
                historyQueries.getNonLibraryMangaForBackup(MangaMapper::mapManga)
            }
            else -> mangaRepository.getReadMangaNotInLibrary()
        }
        val followed = subscriptions.filter { it.medium == "MANGA" }.mapNotNull {
            mangaRepository.getMangaByUrlAndSourceId(it.url, it.source)
        }
        return includeLinkedBackupEntries(
            getMangaFavorites.await() + read + followed,
            groups.filter { it.media == MergeMedia.Manga },
            { manga -> manga.url.takeIf(String::isNotBlank)?.let { MergeEntryRef(manga.source, it) } },
        ) { member -> mangaRepository.getMangaByUrlAndSourceId(member.url, member.sourceId) }
            .distinctBy { it.id }
    }
}
