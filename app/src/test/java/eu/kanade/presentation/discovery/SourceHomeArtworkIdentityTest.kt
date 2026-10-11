package eu.kanade.presentation.discovery

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.discovery.SourceHomePresentation
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeCover
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.MangaCover

class SourceHomeArtworkIdentityTest {
    @Test
    fun `metadata changes preserve the image revision but new artwork invalidates it`() {
        val anime = Anime.create().copy(source = 42, url = "/series/one", thumbnailUrl = "old.jpg")
        assertEquals(
            sourceHomeArtworkRevision(anime, false),
            sourceHomeArtworkRevision(anime.copy(title = "Updated title", viewerFlags = 7, lastUpdate = 100), false),
        )
        assertNotEquals(
            sourceHomeArtworkRevision(anime, false),
            sourceHomeArtworkRevision(anime.copy(thumbnailUrl = "new.jpg"), false),
        )
        assertNotEquals(
            sourceHomeArtworkRevision(anime, false),
            sourceHomeArtworkRevision(anime.copy(coverLastModified = 1), false),
        )
    }

    @Test
    fun `background changes invalidate only background requests and library promotion is retained`() {
        val anime = Anime.create().copy(source = 42, url = "/series/one", backgroundUrl = "old.jpg")
        assertEquals(
            sourceHomeArtworkRevision(anime, false),
            sourceHomeArtworkRevision(anime.copy(backgroundUrl = "new.jpg"), false),
        )
        assertNotEquals(
            sourceHomeArtworkRevision(anime, true),
            sourceHomeArtworkRevision(anime.copy(backgroundLastModified = 1), true),
        )
        assertNotEquals(
            sourceHomeArtworkRevision(anime, false),
            sourceHomeArtworkRevision(anime.copy(favorite = true), false),
        )
    }

    @Test
    fun `cover refresh preserves artwork identity while source and entry changes reset it`() {
        val anime = Anime.create().copy(source = 42, url = "/series/one", thumbnailUrl = "old.jpg")
        val refreshed = anime.copy(thumbnailUrl = "new.jpg", coverLastModified = 100, title = "New title")
        assertEquals(sourceHomeArtworkIdentity(anime), sourceHomeArtworkIdentity(refreshed))
        assertNotEquals(sourceHomeArtworkIdentity(anime), sourceHomeArtworkIdentity(anime.copy(source = 43)))
        assertNotEquals(sourceHomeArtworkIdentity(anime), sourceHomeArtworkIdentity(anime.copy(url = "/series/two")))
    }

    @Test
    fun `library artwork persists across cover revision but never crosses entries`() {
        val cover = AnimeCover(7, 42, true, "old.jpg", 0)
        assertEquals(
            sourceHomeArtworkIdentity(cover),
            sourceHomeArtworkIdentity(cover.copy(url = "new.jpg", lastModified = 1)),
        )
        assertNotEquals(sourceHomeArtworkIdentity(cover), sourceHomeArtworkIdentity(cover.copy(animeId = 8)))
        assertNotEquals(sourceHomeArtworkIdentity(cover), sourceHomeArtworkIdentity(cover.copy(sourceId = 43)))
    }

    @Test
    fun `anonymous covers cannot reuse an unrelated previous image`() {
        val cover = AnimeCover(-1, 42, false, "one.jpg", 0)
        assertNotEquals(sourceHomeArtworkIdentity(cover), sourceHomeArtworkIdentity(cover.copy(url = "two.jpg")))
    }

    @Test
    fun `anime work artwork survives a change in home or episode identity`() {
        val anime = Anime.create().copy(source = 42, url = "/series/one", thumbnailUrl = "cover.jpg")
        val memo = SourceHomePresentation(id = "episode-2", episodeTarget = "/episode/2").attachTo(anime.memo)
        val withEpisode = anime.copy(memo = memo)
        assertEquals(sourceHomeArtworkIdentity(anime), sourceHomeArtworkIdentity(withEpisode))
        assertEquals(sourceHomeArtworkRevision(anime, false), sourceHomeArtworkRevision(withEpisode, false))
    }

    @Test
    fun `manga chapter progress and metadata changes keep the same image request`() {
        val manga = Manga.create().copy(id = 7, source = 42, url = "/manga/one", thumbnailUrl = "cover.jpg")
        val changed = manga.copy(title = "Updated title", chapterFlags = 9, lastUpdate = 100, genre = listOf("Action"))
        assertEquals(sourceHomeArtworkIdentity(manga), sourceHomeArtworkIdentity(changed))
        assertEquals(sourceHomeArtworkRevision(manga, false), sourceHomeArtworkRevision(changed, false))
        assertNotEquals(
            sourceHomeArtworkRevision(manga, false),
            sourceHomeArtworkRevision(manga.copy(coverLastModified = 1), false),
        )
        assertNotEquals(sourceHomeArtworkIdentity(manga), sourceHomeArtworkIdentity(manga.copy(source = 43)))
    }

    @Test
    fun `manga cover revision preserves painter identity until the work changes`() {
        val cover = MangaCover(7, 42, true, "old.jpg", 0)
        val changed = cover.copy(url = "new.jpg", lastModified = 1)
        assertEquals(sourceHomeArtworkIdentity(cover), sourceHomeArtworkIdentity(changed))
        assertNotEquals(sourceHomeArtworkRevision(cover, false), sourceHomeArtworkRevision(changed, false))
        assertNotEquals(sourceHomeArtworkIdentity(cover), sourceHomeArtworkIdentity(cover.copy(mangaId = 8)))
    }

    @Test
    fun `fixed backdrop ignores unrelated cover updates but honors custom backdrop revisions`() {
        val anime = Anime.create().copy(id = 7, source = 42, backgroundUrl = "backdrop.jpg")
        assertEquals(
            anime.backgroundArtworkRevision(),
            anime.copy(thumbnailUrl = "cover.jpg", coverLastModified = 100, lastUpdate = 200).backgroundArtworkRevision(),
        )
        assertNotEquals(
            anime.backgroundArtworkRevision(),
            anime.copy(backgroundLastModified = 1).backgroundArtworkRevision(),
        )
        assertNotEquals(anime.backgroundArtworkRevision(), anime.copy(source = 43).backgroundArtworkRevision())
    }
}
