package eu.kanade.tachiyomi.ui.player.loader

import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SerializableHoster.Companion.serialize
import eu.kanade.tachiyomi.animesource.model.SerializableHoster.Companion.toHosterList
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState
import kotlinx.coroutines.test.runTest
import nyanime.extension.internal.layerCopyWithVideos
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class EpisodeLoaderIsolationTest {
    private val hoster = Hoster(hosterName = "Server")

    @Test
    fun `identical hosters get fresh urls for each episode and source instance`() = runTest {
        val source = TestSource("episode-1")
        assertEquals(url("episode-1"), loadUrl(source, hoster))
        source.result = "episode-2"
        assertEquals(url("episode-2"), loadUrl(source, hoster))

        val replacement = TestSource("new-source")
        assertEquals(source.id, replacement.id)
        assertEquals(url("new-source"), loadUrl(replacement, hoster))
        assertEquals(2, source.extractions)
        assertEquals(1, replacement.extractions)
    }

    @Test
    fun `the player reuses its own prepared links without a second extraction`() = runTest {
        val source = TestSource("episode-1")
        val first = prepare(source)
        source.result = "episode-2"
        val second = prepare(source)

        assertEquals(url("episode-1"), loadUrl(source, first))
        assertEquals(url("episode-2"), loadUrl(source, second))
        assertEquals(2, source.extractions)
    }

    private suspend fun prepare(source: TestSource): Hoster {
        val ready = EpisodeLoader.loadHosterVideos(source, hoster) as HosterState.Ready
        return listOf(hoster.layerCopyWithVideos(ready.videoList)).serialize().toHosterList().single()
    }

    private suspend fun loadUrl(source: TestSource, hoster: Hoster): String {
        val ready = EpisodeLoader.loadHosterVideos(source, hoster) as HosterState.Ready
        return ready.videoList.single().videoUrl
    }

    private class TestSource(var result: String) : AnimeHttpSource() {
        override val id = 7L
        override val name = "Example"
        override val lang = "en"
        override val baseUrl = "https://example.invalid"
        override val supportsLatest = false
        var extractions = 0
            private set

        override suspend fun getVideoList(hoster: Hoster): List<Video> {
            extractions++
            return listOf(Video(videoUrl = url(result), videoTitle = result))
        }
    }

    private companion object {
        fun url(episode: String) = "https://example.invalid/$episode"
    }
}
