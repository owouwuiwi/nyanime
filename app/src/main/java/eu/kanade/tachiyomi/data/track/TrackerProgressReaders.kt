package eu.kanade.tachiyomi.data.track

import eu.kanade.tachiyomi.data.database.models.anime.AnimeTrack
import eu.kanade.tachiyomi.data.database.models.manga.MangaTrack

interface AnimeTrackProgressReader : AnimeTracker {
    // Read the existing remote entry. Missing entries must stay missing.
    suspend fun fetchTrackProgress(track: AnimeTrack): AnimeTrack?

    override suspend fun refresh(track: AnimeTrack): AnimeTrack =
        checkNotNull(fetchTrackProgress(track)) { "Could not find anime" }
}

interface MangaTrackProgressReader : MangaTracker {
    suspend fun fetchTrackProgress(track: MangaTrack): MangaTrack?

    override suspend fun refresh(track: MangaTrack): MangaTrack =
        checkNotNull(fetchTrackProgress(track)) { "Could not find manga" }
}
