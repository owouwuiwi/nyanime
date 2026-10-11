package eu.kanade.tachiyomi.data.download.anime

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.items.episode.model.Episode

class EpisodeImportMatchingTest {
    @Test
    fun `explicit labels and exact names match but a resolution does not`() {
        val episodes = listOf(episode(1, "Pilot", 1.0), episode(7, "Episode 7", 7.0))
        val files = listOf("PILOT.MP4", "[Group] Title - 07v2 [1080p].mkv", "Title 1 1080p.mkv", "Pilot.exe")

        assertEquals(listOf(1L, 7L, null, null), matchEpisodeImports(files, episodes).map { it?.id })
    }

    @Test
    fun `ambiguous files and repeated episode numbers are skipped`() {
        val episodes = listOf(episode(1, "Raw", 1.0), episode(11, "Dub", 1.0), episode(2, "Part II", 2.0))
        val files = listOf("Episode 1.mp4", "Episode 2.mkv", "Part II.mp4", "Episode 1 Episode 2 - 02.mkv")

        assertEquals(listOf(null, null, null, null), matchEpisodeImports(files, episodes).map { it?.id })
    }

    @Test
    fun `explicit seasons never fall back to a different season`() {
        val episodes = listOf(episode(1, "S01E01", 1.0), episode(10, "S01E10", 10.0), episode(100, "S02E01", 1.0))
        val files = listOf("Title_S01E01v2.mkv", "S01E10.mp4", "S03E01.mkv", "S02E01.mkv", "S01E01 S01E10.mkv")

        assertEquals(listOf(1L, 10L, null, 100L, null), matchEpisodeImports(files, episodes).map { it?.id })
    }

    private fun episode(id: Long, name: String, number: Double): Episode =
        Episode.create().copy(id = id, name = name, episodeNumber = number)
}
