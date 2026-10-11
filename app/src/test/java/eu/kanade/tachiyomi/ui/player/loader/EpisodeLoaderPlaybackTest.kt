@file:Suppress("OVERRIDE_DEPRECATION", "OverridingDeprecatedMember")

package eu.kanade.tachiyomi.ui.player.loader

import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.source.anime.isTorrentSource
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import nyanime.extension.api.layer.AnimeLayerV1
import nyanime.extension.internal.AnimeLayerDispatch
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import rx.Observable
import java.io.IOException

class EpisodeLoaderPlaybackTest {
    private val episode = SEpisode.create().apply { url = "opaque-episode-reference" }
    private val valid = Video(videoUrl = "https://example.invalid/video", videoTitle = "Original")
    private val server = Hoster(hosterName = "Server", lazy = true)

    @Test
    fun removingTheSourceFromTheExtensionSnapshotDoesNotEnableTorrents() {
        val source = DirectSource()
        val installed = AnimeExtension.Installed(
            name = "Test",
            pkgName = "example.invalid",
            versionName = "1",
            versionCode = 1L,
            libVersion = 1.7,
            lang = "it",
            isNsfw = false,
            isTorrent = true,
            pkgFactory = null,
            sources = listOf(source),
            icon = null,
            isShared = false,
        )
        val snapshot = listOf(installed)
        assertTrue(snapshot.isTorrentSource(source.id))
        assertEquals(false, snapshot.isTorrentSource(source.id + 1))
        assertEquals(false, listOf(installed.copy(sources = emptyList())).isTorrentSource(source.id))
    }

    @Test
    fun directContractDoesNotRequireHttpOrFetchInlineVideosAgain() = runTest {
        val calls = mutableListOf<String>()
        val source = object : DirectSource() {
            override suspend fun getHosterList(episode: SEpisode): List<Hoster> {
                calls += episode.url
                return listOf(Hoster(hosterName = "Inline", videoList = listOf(valid)))
            }

            override suspend fun getVideoList(hoster: Hoster): List<Video> = error("Unexpected second request")
            override suspend fun getVideoList(episode: SEpisode): List<Video> = error("Legacy fallback")
        }

        val choice = requireNotNull(HosterLoader.prepare(source, source.playbackHosters(episode)))
        assertEquals(valid.videoUrl, choice.video.videoUrl)
        assertTrue(choice.video.initialized)
        assertEquals(0 to 0, choice.selected)
        assertEquals(listOf(episode.url), calls)
    }

    @Test
    fun lazyHostsUseTheHosterOverloadOnceAndStopAtTheFirstWorkingServer() = runTest {
        val calls = mutableListOf<String>()
        val source = object : DirectSource() {
            override suspend fun getHosterList(episode: SEpisode) =
                listOf(server, server.copy(hosterName = "Second"), server.copy(hosterName = "Third"))

            override suspend fun getVideoList(hoster: Hoster): List<Video> {
                calls += hoster.hosterName
                if (hoster.hosterName == server.hosterName) throw IOException("Temporarily unavailable")
                return listOf(valid)
            }

            override suspend fun getVideoList(episode: SEpisode): List<Video> = error("Wrong overload")
        }

        val hosters = source.playbackHosters(episode)
        assertTrue(EpisodeLoader.loadHosterVideos(source, hosters[0]) is HosterState.Idle)
        assertTrue(calls.isEmpty())
        val result = requireNotNull(HosterLoader.prepare(source, hosters))
        assertEquals(1 to 0, result.selected)
        assertEquals(listOf("Server", "Second"), calls)
        assertTrue(result.states[0] is HosterState.Error)
        assertTrue(result.states[2] is HosterState.Idle)
    }

    @Test
    fun externalPlaybackAlsoHandlesALazyOnlySource() = runTest {
        val source = object : DirectSource() {
            override suspend fun getVideoList(hoster: Hoster) = listOf(valid)
        }
        assertEquals(valid.videoUrl, HosterLoader.getBestVideo(source, listOf(server))?.videoUrl)
    }

    @Test
    fun aSelectedLazyQualityHasPriorityOverTheDefault() = runTest {
        val selected = valid.copy(videoUrl = "https://example.invalid/selected")
        val source = object : DirectSource() {
            override suspend fun getVideoList(hoster: Hoster) = listOf(valid, selected)
        }
        val hosters = listOf(Hoster(videoList = listOf(valid.copy(preferred = true))), server)
        val choice = requireNotNull(HosterLoader.prepare(source, hosters, 1, 1))
        assertEquals(1 to 1, choice.selected)
        assertEquals(selected.videoUrl, choice.video.videoUrl)
    }

    @Test
    fun preparedSelectionDoesNotStartUnrelatedRequests() = runTest {
        var calls = 0
        val source = object : DirectSource() {
            override suspend fun getVideoList(hoster: Hoster): List<Video> {
                calls++
                return listOf(valid)
            }
        }
        val ready = Hoster(videoList = listOf(valid.copy(initialized = true)))
        val result = requireNotNull(HosterLoader.prepare(source, listOf(server.copy(lazy = false), ready), 1, 0))
        assertEquals(1 to 0, result.selected)
        assertEquals(0, calls)
    }

    @Test
    fun noSecondApiIsCalledAfterAnEmptyResponseOrRealSourceFailure() = runTest {
        var legacyCalls = 0
        val error = IOException("No connection")
        val source = object : DirectSource() {
            var fails = false
            override suspend fun getHosterList(episode: SEpisode): List<Hoster> {
                if (fails) throw error
                return emptyList()
            }

            override suspend fun getVideoList(episode: SEpisode): List<Video> {
                legacyCalls++
                return listOf(valid)
            }
        }
        assertTrue(source.playbackHosters(episode).isEmpty())
        source.fails = true
        assertSame(error, runCatching { source.playbackHosters(episode) }.exceptionOrNull())
        assertEquals(0, legacyCalls)
    }

    @Test
    fun inheritedCatalogueDefaultsCannotRecurseAndLegacyCallsAreSelectedBySignature() = runTest {
        val source = object : Catalogue() {
            @Suppress("unused", "UNUSED_PARAMETER")
            fun getHosterList(wrongSignature: String): Nothing = error("Wrong signature")

            override suspend fun getVideoList(episode: SEpisode) = listOf(valid)
            override fun fetchVideoList(episode: SEpisode): Nothing = error("Unexpected Rx fallback")
        }
        val hosters = source.playbackHosters(episode)
        assertSame(valid, hosters.single().videoList?.single())
        assertTrue(EpisodeLoader.loadHosterVideos(source, server, force = true) is HosterState.Error)
        assertTrue(Catalogue().playbackHosters(episode).isEmpty())
    }

    @Test
    fun rxOnlySourceIsSubscribedExactlyOnce() = runTest {
        var calls = 0
        val source = object : Catalogue() {
            override fun fetchVideoList(episode: SEpisode): Observable<List<Video>> =
                Observable.defer { Observable.just(listOf(valid)).also { calls++ } }
        }
        assertEquals(valid.videoUrl, source.playbackHosters(episode).single().videoList?.single()?.videoUrl)
        assertEquals(1, calls)
    }

    @Test
    fun placeholderAndUnresolvableVideosAreNeverUsedAsLinks() = runTest {
        val source = DirectSource()
        val hoster = Hoster(
            videoList = listOf(
                valid.copy(videoUrl = "null", preferred = true),
                valid.copy(videoUrl = " "),
                valid.copy(videoUrl = "http://localhost:1/needs-a-server"),
                valid,
            ),
        )
        val result = requireNotNull(HosterLoader.prepare(source, listOf(hoster)))
        assertEquals(valid.videoUrl, result.video.videoUrl)
        assertNull(HosterLoader.getResolvedVideo(source, valid.copy(videoUrl = "null")))
        assertNull(HosterLoader.getResolvedVideo(source, valid.copy(videoUrl = "")))
    }

    @Test
    fun partialPlayerLayerCannotReenterTheCatalogueDefault() = runTest {
        val source = object : Catalogue() {
            override suspend fun getHosterList(episode: SEpisode) = listOf(server)
        }
        val binding = AnimeLayerDispatch.Binding(object : AnimeLayerV1 {}) {}
        try {
            AnimeLayerDispatch.publish(mapOf(source to mapOf("player" to binding)))
            val host = source.playbackHosters(episode).single()
            assertTrue(EpisodeLoader.loadHosterVideos(source, host, force = true) is HosterState.Error)
        } finally {
            AnimeLayerDispatch.publish(emptyMap())
        }
    }

    @Test
    fun directSourceKeepsLayerOwnershipForLazyServers() = runTest {
        val source = DirectSource()
        val layer = object : AnimeLayerV1 {
            override suspend fun hosters(episode: SEpisode) = listOf(server)
            override suspend fun hosterVideos(hoster: Hoster) = listOf(valid)
        }
        val binding = AnimeLayerDispatch.Binding(layer) {}
        try {
            AnimeLayerDispatch.publish(mapOf(source to mapOf("player" to binding)))
            val hosters = source.playbackHosters(episode)
            AnimeLayerDispatch.publish(emptyMap())
            assertEquals(valid.videoUrl, HosterLoader.prepare(source, hosters)?.video?.videoUrl)
        } finally {
            AnimeLayerDispatch.publish(emptyMap())
        }
    }

    @Test
    fun incompatibleSourceCannotCrashThePlayerOrTriggerASecondExtraction() = runTest {
        val source = object : DirectSource() {
            override suspend fun getHosterList(episode: SEpisode): Nothing = throw AbstractMethodError()
            override suspend fun getVideoList(hoster: Hoster): Nothing = throw NoSuchMethodError()
        }
        val failure = runCatching { source.playbackHosters(episode) }.exceptionOrNull()
        assertTrue(failure is IOException && failure.cause is AbstractMethodError)
        assertTrue(EpisodeLoader.loadHosterVideos(source, server, force = true) is HosterState.Error)
    }

    @Test
    fun sourceCancellationPropagatesWithoutWaitingForAMissingChannelResult() = runTest {
        val source = object : DirectSource() {
            override suspend fun getVideoList(hoster: Hoster): Nothing = throw CancellationException("Source cancelled")
        }
        val failure = runCatching {
            withTimeout(1_000) { HosterLoader.prepare(source, listOf(server.copy(lazy = false))) }
        }.exceptionOrNull()
        assertTrue(failure is CancellationException)
        assertEquals("Source cancelled", failure?.message)
    }

    @Test
    fun httpSourceStillResolvesDeferredVideosOnlyOnce() = runTest {
        var resolves = 0
        val source = object : AnimeHttpSource() {
            override val name = "Test"
            override val lang = "en"
            override val baseUrl = "https://example.invalid"
            override val supportsLatest = false
            override suspend fun getHosterList(episode: SEpisode) =
                listOf(Hoster(videoList = listOf(valid.copy(videoUrl = "", internalData = "deferred"))))

            override suspend fun resolveVideo(video: Video): Video {
                resolves++
                assertEquals("deferred", video.internalData)
                return valid
            }
        }
        val result = requireNotNull(HosterLoader.prepare(source, source.playbackHosters(episode)))
        assertEquals(valid.videoUrl, HosterLoader.getResolvedVideo(source, result.video)?.videoUrl)
        assertEquals(1, resolves)
    }

    private open class DirectSource : AnimeSource {
        override val id = 7L
        override val name = "Test"
        override val supportsLatest = false
        override suspend fun getPopularAnime(page: Int): Nothing = error("Unused")
        override suspend fun getLatestUpdates(page: Int): Nothing = error("Unused")
        override suspend fun getSearchAnime(
            page: Int,
            query: String,
            filters: AnimeFilterList,
        ): Nothing = error("Unused")
        override suspend fun getAnimeEpisodeUpdate(
            anime: SAnime,
            episodes: List<SEpisode>,
            fetchDetails: Boolean,
            fetchEpisodes: Boolean,
        ): Nothing = error("Unused")
        override suspend fun getAnimeSeasonUpdate(
            anime: SAnime,
            seasons: List<SAnime>,
            fetchDetails: Boolean,
            fetchSeasons: Boolean,
        ): Nothing = error("Unused")
        override suspend fun getRelatedAnimeList(anime: SAnime): Nothing = error("Unused")
    }

    private open class Catalogue : AnimeCatalogueSource {
        override val id = 8L
        override val name = "Test"
        override val lang = "it"
        override val supportsLatest = false
        override fun fetchPopularAnime(page: Int): Nothing = error("Unused")
        override fun fetchLatestUpdates(page: Int): Nothing = error("Unused")
        override fun fetchSearchAnime(page: Int, query: String, filters: AnimeFilterList): Nothing = error("Unused")
    }
}
