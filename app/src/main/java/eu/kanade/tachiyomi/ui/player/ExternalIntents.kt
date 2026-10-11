// Modified for Nyanime.
package eu.kanade.tachiyomi.ui.player

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import eu.kanade.domain.source.anime.interactor.GetAnimeIncognitoState
import eu.kanade.domain.track.anime.model.toDbTrack
import eu.kanade.domain.track.anime.service.DelayedAnimeTrackingUpdateJob
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.player.service.HttpServerService
import eu.kanade.tachiyomi.data.track.AnimeTracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.ui.player.loader.EpisodeLoader
import eu.kanade.tachiyomi.ui.player.loader.HosterLoader
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.player.utils.externalHeaderPairs
import eu.kanade.tachiyomi.util.system.LocaleHelper
import eu.kanade.tachiyomi.util.system.isOnline
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import logcat.LogPriority
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.launchUI
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.history.anime.interactor.UpsertAnimeHistory
import tachiyomi.domain.history.anime.model.AnimeHistoryUpdate
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.source.local.entries.anime.LocalAnimeSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import java.io.File
import java.util.Date

class ExternalIntents {

    private data class EpisodePlayback(val anime: Anime, val episode: Episode, val source: AnimeSource)

    /**
     * Returns the [Intent] to be sent to an external player.
     *
     * @param context the application context.
     * @param animeId the id of the anime.
     * @param episodeId the id of the episode.
     */
    suspend fun getExternalIntent(
        context: Context,
        animeId: Long,
        episodeId: Long,
        chosenVideo: Video?,
    ): Intent? {
        val anime = getAnime.await(animeId) ?: return null
        val source = sourceManager.get(anime.source) ?: return null
        val episode = getEpisodesByAnimeId.await(anime.id).firstOrNull { it.id == episodeId } ?: return null
        val playback = EpisodePlayback(anime, episode, source)
        val offered = chosenVideo
            ?: HosterLoader.getBestVideo(source, EpisodeLoader.getHosters(episode, anime, source))
            ?: throw Exception("Video list is empty")
        val resolved = HosterLoader.getResolvedVideo(source, offered)
        if (resolved == null || resolved.videoUrl.isEmpty()) {
            makeErrorToast(context, Exception("Video URL is empty."))
            return null
        }

        val video = if (resolved.usesHttpServer()) {
            val (success, port) = HttpServerService.start(context, source.id)
            if (!success) {
                launchUI { context.toast(AYMR.strings.http_server_start_failure) }
                return null
            }
            resolved.copyHttpServer(port)
        } else {
            resolved
        }
        val videoUrl = playback.externalVideoUri(context, video) ?: return null

        val pkgName = playerPreferences.externalPlayerPreference().get()

        return if (pkgName.isEmpty()) {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndTypeAndNormalize(videoUrl, getMime(videoUrl))
                playback.addExtrasAndFlags(false, this)
                playback.addVideoHeaders(false, video, this)
            }
        } else {
            playback.getIntentForPackage(pkgName, context, videoUrl, video)
        }
    }

    private fun EpisodePlayback.externalVideoUri(context: Context, video: Video): Uri? {
        val uri = video.videoUrl.toUri()
        if (uri.scheme != null && uri.scheme != "file") return uri
        val onDevice = anime.source == LocalAnimeSource.ID ||
            downloadManager.isEpisodeDownloaded(
                episodeName = episode.name,
                episodeScanlator = episode.scanlator,
                animeTitle = anime.title,
                sourceId = anime.source,
                skipCache = true,
            )
        if (!onDevice) return uri

        val path = uri.path ?: return null
        return FileProvider.getUriForFile(context, context.packageName + ".provider", File(path))
    }

    /**
     * Returns the second to start the external player at.
     */
    private fun EpisodePlayback.getLastSecondSeen(): Long {
        val preserveWatchPos = playerPreferences.preserveWatchingPosition().get()
        val isEpisodeWatched = episode.lastSecondSeen == episode.totalSeconds

        return if (episode.seen && (!preserveWatchPos || (preserveWatchPos && isEpisodeWatched))) {
            1L
        } else {
            episode.lastSecondSeen
        }
    }

    /**
     * Display an error toast in this [context].
     *
     * @param context the application context.
     * @param e the exception error to be displayed.
     */
    private suspend fun makeErrorToast(context: Context, e: Exception?) {
        withUIContext { context.toast(e?.message ?: "Cannot open episode") }
    }

    /**
     * Returns the [Intent] with added data to send to the given external player.
     *
     * @param pkgName the name of the package to send the [Intent] to.
     * @param context the application context.
     * @param uri the path data of the video.
     * @param video the video being sent to the external player.
     */
    private fun EpisodePlayback.getIntentForPackage(pkgName: String, context: Context, uri: Uri, video: Video): Intent {
        return when (pkgName) {
            WEB_VIDEO_CASTER -> webVideoCasterIntent(pkgName, context, uri, video)
            else -> standardIntentForPackage(pkgName, context, uri, video)
        }
    }

    private fun EpisodePlayback.webVideoCasterIntent(
        pkgName: String,
        context: Context,
        uri: Uri,
        video: Video,
    ): Intent {
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/*")
            if (isPackageInstalled(pkgName, context.packageManager)) setPackage(WEB_VIDEO_CASTER)
            addExtrasAndFlags(true, this)

            val headers = Bundle()
            videoHeaderPairs(video).forEach { (name, value) -> headers.putString(name, value) }

            val localLangName = LocaleHelper.getSimpleLocaleDisplayName()
            video.subtitleTracks.firstOrNull {
                it.lang.contains(localLangName, true)
            }?.let {
                putExtra("subtitle", it.url)
            } ?: video.subtitleTracks.firstOrNull()?.let {
                putExtra("subtitle", it.url)
            }

            putExtra("android.media.intent.extra.HTTP_HEADERS", headers)
        }
    }

    /**
     * Returns the [Intent] with added data to send to the given external player.
     *
     * @param pkgName the name of the package to send the [Intent] to.
     * @param context the application context.
     * @param uri the path data of the video.
     * @param video the video being sent to the external player.
     */
    private fun EpisodePlayback.standardIntentForPackage(
        pkgName: String,
        context: Context,
        uri: Uri,
        video: Video,
    ): Intent {
        return Intent(Intent.ACTION_VIEW).apply {
            if (isPackageInstalled(pkgName, context.packageManager)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && pkgName.contains("vlc")) {
                    setPackage(pkgName)
                } else {
                    component = getComponent(pkgName)
                }
            }
            setDataAndType(uri, "video/*")
            addExtrasAndFlags(true, this)
            addVideoHeaders(true, video, this)

            // Add support for Subtitles to external players

            val localLangName = LocaleHelper.getSimpleLocaleDisplayName()
            val langIndex = video.subtitleTracks.indexOfFirst {
                it.lang.contains(localLangName, true)
            }
            val requestedLanguage = if (langIndex == -1) 0 else langIndex
            val requestedUrl = video.subtitleTracks.getOrNull(requestedLanguage)?.url

            // Just, Next, MX Player, mpv
            putExtra("subs", video.subtitleTracks.map { it.url.toUri() }.toTypedArray())
            putExtra("subs.name", video.subtitleTracks.map { it.lang }.toTypedArray())
            putExtra("subs.enable", requestedUrl?.let { arrayOf(it.toUri()) } ?: emptyArray())

            // VLC - seems to only work for local sub files
            requestedUrl?.let { putExtra("subtitles_location", it) }
        }
    }

    /**
     * Adds extras and flags to the given [Intent].
     *
     * @param isSupportedPlayer is it a supported external player.
     * @param intent the [Intent] that the extras and flags are added to.
     */
    private fun EpisodePlayback.addExtrasAndFlags(isSupportedPlayer: Boolean, intent: Intent): Intent {
        return intent.apply {
            putExtra("title", anime.title + " - " + episode.name)
            putExtra("position", getLastSecondSeen().toInt())
            putExtra("return_result", true)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (isSupportedPlayer && data?.scheme == "content") putExtra("secure_uri", true)
        }
    }

    /**
     * Adds the headers of the video to the given [Intent].
     *
     * @param isSupportedPlayer is it a supported external player.
     * @param video the [Video] to get the headers from.
     * @param intent the [Intent] that the headers are added to.
     */
    private fun EpisodePlayback.addVideoHeaders(isSupportedPlayer: Boolean, video: Video, intent: Intent): Intent {
        return intent.apply {
            val headers = videoHeaderPairs(video)
            if (headers.isEmpty()) return@apply
            putExtra("headers", headers.flatMap { (name, value) -> listOf(name, value) }.toTypedArray())
            if (!isSupportedPlayer) {
                putExtra("http-header-fields", headers.joinToString(",") { (name, value) -> "$name: $value" })
            }
        }
    }

    private fun EpisodePlayback.videoHeaderPairs(video: Video) =
        (video.headers ?: (source as? AnimeHttpSource)?.headers)?.externalHeaderPairs().orEmpty()

    /**
     * Returns the MIME type based on the video's extension.
     *
     * @param uri the path data of the video.
     */
    private fun getMime(uri: Uri): String {
        return when (uri.path?.substringAfterLast(".")) {
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "m3u8" -> "application/x-mpegURL"
            else -> "video/any"
        }
    }

    /**
     * Returns the specific activity to be called.
     * If the package is a part of the supported external players
     *
     * @param packageName the name of the package.
     */
    private fun getComponent(packageName: String): ComponentName? {
        return when (packageName) {
            MPV_PLAYER -> ComponentName(packageName, "$packageName.MPVActivity")
            MX_PLAYER, MX_PLAYER_FREE, MX_PLAYER_PRO -> ComponentName(
                packageName,
                "$packageName.ActivityScreen",
            )
            VLC_PLAYER -> ComponentName(packageName, "$packageName.gui.video.VideoPlayerActivity")
            MPV_KT, MPV_KT_PREVIEW -> ComponentName(packageName, "live.mehiz.mpvkt.ui.player.PlayerActivity")
            MPV_REMOTE -> ComponentName(packageName, "$packageName.MainActivity")
            JUST_PLAYER -> ComponentName(packageName, "$packageName.PlayerActivity")
            NEXT_PLAYER -> ComponentName(packageName, "$packageName.feature.player.PlayerActivity")
            X_PLAYER -> ComponentName(packageName, "com.inshot.xplayer.activities.PlayerActivity")
            else -> null
        }
    }

    /**
     * Returns true if the given package is installed on the device.
     *
     * @param packageName the name of the package to be found.
     * @param packageManager the instance of the package manager provided by the device.
     */
    private fun isPackageInstalled(packageName: String, packageManager: PackageManager): Boolean {
        return try {
            packageManager.getPackageInfo(packageName, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    /** Accept the two result conventions without treating a missing position as a seek to zero. */
    @OptIn(DelicateCoroutinesApi::class)
    @Suppress("DEPRECATION")
    fun onActivityResult(animeId: Long, episodeId: Long, data: Intent?) {
        val extras = data?.extras ?: return
        val completed = data.getStringExtra("end_by") == "playback_completion"
        val position = PlaybackProgress.milliseconds(extras.get("extra_position") ?: extras.get("position"))
        val duration = PlaybackProgress.milliseconds(extras.get("extra_duration") ?: extras.get("duration"))
        if (!completed && (position == null || position < 0 || duration == null || duration <= 0)) return

        launchIO {
            val anime = getAnime.await(animeId) ?: return@launchIO
            if (getIncognitoState.await(anime.source)) return@launchIO
            val episode = getEpisodesByAnimeId.await(anime.id).firstOrNull { it.id == episodeId } ?: return@launchIO
            val progress = PlaybackProgress.update(
                episodeId = episode.id,
                seen = episode.seen,
                position = position,
                duration = duration,
                threshold = playerPreferences.progressPreference().get(),
                completed = completed,
                knownDuration = episode.totalSeconds,
            ) ?: return@launchIO
            updateEpisode.await(progress)
            upsertHistory.await(AnimeHistoryUpdate(episode.id, Date()))
            if (!episode.seen && progress.seen == true) {
                updateTrackEpisodeSeen(episode.episodeNumber, anime)
                deleteEpisodeIfNeeded(episode, anime)
            }
        }
    }

    // List of all the required Injectable classes
    private val upsertHistory: UpsertAnimeHistory = Injekt.get()
    private val updateEpisode: UpdateEpisode = Injekt.get()
    private val getAnime: GetAnime = Injekt.get()
    private val sourceManager: AnimeSourceManager = Injekt.get()
    private val getEpisodesByAnimeId: GetEpisodesByAnimeId = Injekt.get()
    private val getIncognitoState: GetAnimeIncognitoState by injectLazy()
    private val downloadManager: AnimeDownloadManager by injectLazy()
    private val playerPreferences: PlayerPreferences = Injekt.get()
    private val downloadPreferences: DownloadPreferences = Injekt.get()
    private val trackPreferences: TrackPreferences = Injekt.get()

    private suspend fun deleteEpisodeIfNeeded(episode: Episode, anime: Anime) {
        val slots = downloadPreferences.removeAfterReadSlots().get()
        if (slots < 0) return
        PlaybackProgress.deletionCandidate(anime, getEpisodesByAnimeId.await(anime.id), episode.id, slots)
            ?.let { enqueueDeleteSeenEpisodes(it, anime) }
    }

    /**
     * Starts the service that updates the last episode seen in sync services.
     * This operation will run in a background thread and errors are ignored.
     *
     * @param episodeNumber the episode number to be updated.
     * @param anime the anime of the episode.
     */
    private suspend fun updateTrackEpisodeSeen(episodeNumber: Double, anime: Anime) {
        if (!trackPreferences.autoUpdateTrack().get()) return

        it.lorelore.nyanime.tracking.TrackingAutomaticProgress.enqueue(
            Injekt.get<Application>(),
            false,
            anime.id,
            episodeNumber,
        )
    }

    /**
     * Enqueues an [Episode] to be deleted later.
     *
     * @param episode the episode being deleted.
     * @param anime the anime of the episode.
     */
    private suspend fun enqueueDeleteSeenEpisodes(episode: Episode, anime: Anime) {
        if (episode.seen) {
            withIOContext {
                downloadManager.enqueueEpisodesToDelete(
                    listOf(episode),
                    anime,
                )
            }
        }
    }

    companion object {

        val externalIntents: ExternalIntents by injectLazy()

        /**
         * Used to direct the [Intent] of a chosen episode to an external player.
         *
         * @param context the application context.
         * @param animeId the id of the anime.
         * @param episodeId the id of the episode.
         */
        suspend fun newIntent(context: Context, animeId: Long, episodeId: Long, video: Video?): Intent? {
            return externalIntents.getExternalIntent(context, animeId, episodeId, video)
        }
    }
}

// List of supported external players and their packages
const val MPV_PLAYER = "is.xyz.mpv"
const val MX_PLAYER = "com.mxtech.videoplayer"
const val MX_PLAYER_FREE = "com.mxtech.videoplayer.ad"
const val MX_PLAYER_PRO = "com.mxtech.videoplayer.pro"
const val VLC_PLAYER = "org.videolan.vlc"
const val MPV_KT = "live.mehiz.mpvkt"
const val MPV_KT_PREVIEW = "live.mehiz.mpvkt.preview"
const val MPV_REMOTE = "com.husudosu.mpvremote"
const val JUST_PLAYER = "com.brouken.player"
const val NEXT_PLAYER = "dev.anilbeesetti.nextplayer"
const val X_PLAYER = "video.player.videoplayer"
const val WEB_VIDEO_CASTER = "com.instantbits.cast.webvideo"
