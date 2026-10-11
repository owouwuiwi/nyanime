package eu.kanade.tachiyomi.data.track.kitsu

import eu.kanade.tachiyomi.data.track.kitsu.dto.KitsuListSearchResult
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class KitsuLibraryEntryTest {
    @Test
    fun `the linked title opens by media ID while tracking writes retain the library ID`() {
        val result = Json.decodeFromString<KitsuListSearchResult>(
            """
            {
              "data": [{
                "id": "789",
                "attributes": {
                  "status": "current", "startedAt": null, "finishedAt": null, "ratingTwenty": null,
                  "progress": 1, "private": false
                }
              }],
              "included": [{
                "id": "123",
                "attributes": {
                  "canonicalTitle": "Example", "chapterCount": 6, "episodeCount": 12, "mangaType": null,
                  "showType": null, "posterImage": null, "synopsis": null, "startDate": null, "status": "finished"
                }
              }]
            }
            """.trimIndent(),
        )

        val anime = result.firstToAnimeTrack()
        val manga = result.firstToMangaTrack()

        assertEquals(789L, anime.remote_id)
        assertEquals(789L, manga.remote_id)
        assertEquals(KitsuApi.animeUrl(123), anime.tracking_url)
        assertEquals(KitsuApi.mangaUrl(123), manga.tracking_url)
    }
}
