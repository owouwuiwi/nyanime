// Modified for Nyanime.
package tachiyomi.data.track.anime

import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import kotlinx.coroutines.flow.Flow
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.domain.track.anime.model.AnimeTrack
import tachiyomi.domain.track.anime.repository.AnimeTrackRepository

class AnimeTrackRepositoryImpl(
    private val handler: AnimeDatabaseHandler,
) : AnimeTrackRepository {

    override suspend fun getTrackByAnimeId(id: Long): AnimeTrack? {
        return handler.awaitOneOrNull { anime_syncQueries.getTrackByAnimeId(id, AnimeTrackMapper::mapTrack) }
    }

    override suspend fun getTracksByAnimeId(animeId: Long): List<AnimeTrack> {
        return handler.awaitList {
            anime_syncQueries.getTracksByAnimeId(animeId, AnimeTrackMapper::mapTrack)
        }
    }

    override fun getAnimeTracksAsFlow(): Flow<List<AnimeTrack>> {
        return handler.subscribeToList {
            anime_syncQueries.getAnimeTracks(AnimeTrackMapper::mapTrack)
        }
    }

    override fun getTracksByAnimeIdAsFlow(animeId: Long): Flow<List<AnimeTrack>> {
        return handler.subscribeToList {
            anime_syncQueries.getTracksByAnimeId(animeId, AnimeTrackMapper::mapTrack)
        }
    }

    override suspend fun delete(animeId: Long, trackerId: Long) {
        handler.await {
            anime_syncQueries.delete(
                animeId = animeId,
                syncId = trackerId,
            )
        }
    }

    override suspend fun insertAnime(track: AnimeTrack) {
        insertValues(track)
    }

    override suspend fun updateIfUnchanged(expected: AnimeTrack, updated: AnimeTrack): Boolean = handler.await(
        inTransaction = true,
    ) {
        val current = anime_syncQueries.getTrackByAnimeId(expected.id, AnimeTrackMapper::mapTrack).awaitAsOneOrNull()
        if (current != expected ||
            updated.id != expected.id ||
            updated.remoteId != expected.remoteId ||
            updated.animeId != expected.animeId ||
            updated.trackerId != expected.trackerId
        ) {
            return@await false
        }
        anime_syncQueries.insert(
            animeId = updated.animeId, syncId = updated.trackerId, remoteId = updated.remoteId,
            libraryId = updated.libraryId, title = updated.title, lastEpisodeSeen = updated.lastEpisodeSeen,
            totalEpisodes = updated.totalEpisodes, status = updated.status, score = updated.score,
            remoteUrl = updated.remoteUrl, startDate = updated.startDate, finishDate = updated.finishDate,
            private = updated.private,
        )
        true
    }

    override suspend fun insertAllAnime(tracks: List<AnimeTrack>) {
        insertValues(*tracks.toTypedArray())
    }

    private suspend fun insertValues(vararg tracks: AnimeTrack) {
        handler.await(inTransaction = true) {
            tracks.forEach { animeTrack ->
                anime_syncQueries.insert(
                    animeId = animeTrack.animeId,
                    syncId = animeTrack.trackerId,
                    remoteId = animeTrack.remoteId,
                    libraryId = animeTrack.libraryId,
                    title = animeTrack.title,
                    lastEpisodeSeen = animeTrack.lastEpisodeSeen,
                    totalEpisodes = animeTrack.totalEpisodes,
                    status = animeTrack.status,
                    score = animeTrack.score,
                    remoteUrl = animeTrack.remoteUrl,
                    startDate = animeTrack.startDate,
                    finishDate = animeTrack.finishDate,
                    private = animeTrack.private,
                )
            }
        }
    }
}
