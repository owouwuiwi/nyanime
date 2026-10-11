// Modified for Nyanime.
package eu.kanade.tachiyomi.data.backup.create.creators

import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.backup.models.BackupAnimeHistory
import eu.kanade.tachiyomi.data.backup.models.BackupEpisode
import eu.kanade.tachiyomi.data.backup.models.backupAnimeTrackMapper
import eu.kanade.tachiyomi.data.backup.models.backupEpisodeMapper
import eu.kanade.tachiyomi.data.backup.models.toBackupAnimeViewerFlags
import eu.kanade.tachiyomi.data.discovery.EpisodeEndingCueStore
import tachiyomi.data.MemoColumnAdapter
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.entries.anime.model.Anime
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class AnimeBackupCreator(
    private val handler: AnimeDatabaseHandler = Injekt.get(),
    private val getCategories: GetAnimeCategories = Injekt.get(),
    private val endingCues: EpisodeEndingCueStore = Injekt.get(),
) {

    suspend operator fun invoke(animes: List<Anime>, options: BackupOptions): List<BackupAnime> {
        return animes.map {
            backupAnime(it, options)
        }
    }

    private suspend fun backupAnime(anime: Anime, options: BackupOptions): BackupAnime {
        // Entry for this anime
        val animeObject = anime.toBackupAnime()

        if (options.chapters) {
            // Backup all the episodes
            val cues = endingCues.forAnime(anime.id)
            handler.awaitList {
                episodesQueries.getEpisodesByAnimeId(
                    animeId = anime.id,
                    mapper = backupEpisodeMapper,
                )
            }
                .onEach { episode ->
                    cues[episode.url]?.let { cue ->
                        episode.endingStartMs = cue.startMs
                        episode.endingEndMs = cue.endMs
                        episode.endingDurationMs = cue.durationMs
                    }
                }
                .takeUnless(List<BackupEpisode>::isEmpty)
                ?.let { animeObject.episodes = it }
        }

        if (options.categories) {
            // Backup categories for this anime
            val categoriesForAnime = getCategories.await(anime.id)
            if (categoriesForAnime.isNotEmpty()) {
                animeObject.categories = categoriesForAnime.map { it.order }
            }
        }

        if (options.tracking) {
            val tracks = handler.awaitList { anime_syncQueries.getTracksByAnimeId(anime.id, backupAnimeTrackMapper) }
            if (tracks.isNotEmpty()) {
                animeObject.tracking = tracks
            }
        }

        if (options.history) {
            val rows = handler.awaitList { animehistoryQueries.getHistoryForBackup(anime.id) }
            val events = if (options.chapters) rows else rows.filter { (it.last_seen?.time ?: 0L) > 0L }
            animeObject.history = events.map {
                BackupAnimeHistory(it.url, it.last_seen?.time ?: 0L)
            }
            if (!options.chapters) {
                // The history format links by URL. Include only enough metadata to recreate that link.
                animeObject.episodes = events.distinctBy { it.url }.map {
                    BackupEpisode(
                        url = it.url,
                        name = it.name,
                        episodeNumber = it.episode_number.toFloat(),
                        sourceOrder = it.source_order,
                    )
                }
            }
        }

        return animeObject
    }
}

private fun Anime.toBackupAnime() =
    BackupAnime(
        url = this.url,
        title = this.title,
        artist = this.artist,
        author = this.author,
        description = this.description,
        genre = this.genre.orEmpty(),
        status = this.status.toInt(),
        thumbnailUrl = this.thumbnailUrl,
        backgroundUrl = this.backgroundUrl,
        favorite = this.favorite,
        source = this.source,
        dateAdded = this.dateAdded,
        viewer_flags = this.viewerFlags.toBackupAnimeViewerFlags(),
        episodeFlags = this.episodeFlags.toInt(),
        updateStrategy = this.updateStrategy,
        lastModifiedAt = this.lastModifiedAt,
        favoriteModifiedAt = this.favoriteModifiedAt,
        version = this.version,
        fetchType = this.fetchType,
        parentId = this.parentId,
        id = this.id,
        seasonFlags = this.seasonFlags,
        seasonNumber = this.seasonNumber,
        seasonSourceOrder = this.seasonSourceOrder,
        memo = MemoColumnAdapter.encode(this.memo),
    )
