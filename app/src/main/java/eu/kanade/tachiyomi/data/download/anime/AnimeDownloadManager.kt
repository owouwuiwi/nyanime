// Modified for Nyanime.
package eu.kanade.tachiyomi.data.download.anime

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.download.anime.model.AnimeDownload
import eu.kanade.tachiyomi.data.download.anime.ultra.UltraFiles
import eu.kanade.tachiyomi.data.download.transfer.TransferWait
import eu.kanade.tachiyomi.util.size
import eu.kanade.tachiyomi.util.storage.DiskUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.storage.service.StorageManager
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.source.local.entries.anime.LocalAnimeSource
import tachiyomi.source.local.io.ArchiveAnime
import tachiyomi.source.local.io.anime.LocalAnimeSourceFileSystem
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.UUID

private const val IMPORT_PROBE_SIZE = 64

/**
 * This class is used to manage episode downloads in the application. It must be instantiated once
 * and retrieved through dependency injection. You can use this class to queue new episodes or query
 * downloaded episodes.
 */
class AnimeDownloadManager(
    private val context: Context,
    private val storageManager: StorageManager = Injekt.get(),
    private val provider: AnimeDownloadProvider = Injekt.get(),
    private val cache: AnimeDownloadCache = Injekt.get(),
    private val getCategories: GetAnimeCategories = Injekt.get(),
    private val sourceManager: AnimeSourceManager = Injekt.get(),
    private val downloadPreferences: DownloadPreferences = Injekt.get(),
) {

    /**
     * Downloader whose only task is to download episodes.
     */
    private val downloader = AnimeDownloader(context, provider, cache, sourceManager)

    val isRunning: Boolean
        get() = downloader.isRunning

    /**
     * Queue to delay the deletion of a list of episodes until triggered.
     */
    private val pendingDeleter = AnimeDownloadPendingDeleter(context)

    val queueState
        get() = downloader.queueState

    // For use by DownloadService only
    fun downloaderStart() = downloader.start()
    fun downloaderStop(reason: String? = null) = downloader.stop(reason)
    fun downloaderWait(reason: TransferWait) = downloader.waitFor(reason)
    suspend fun awaitReady() = downloader.ready.await()
    suspend fun awaitStopped() = downloader.awaitStopped()

    val isDownloaderRunning
        get() = AnimeDownloadJob.isRunningFlow(context)

    val manuallyPaused: Flow<Boolean>
        get() = downloadPreferences.downloadManuallyPaused(true).changes()

    val queueScheduled: Flow<Boolean>
        get() = AnimeDownloadJob.isScheduledFlow(context)

    /**
     * Tells the downloader to begin downloads.
     */
    fun startDownloads(userInitiated: Boolean = true) {
        if (userInitiated) {
            downloadPreferences.downloadManuallyPaused(true).set(false)
            downloader.retryErrors()
        }
        if (downloadPreferences.downloadManuallyPaused(true).get()) return
        if (downloader.isRunning) return
        AnimeDownloadJob.start(context, userInitiated)
    }

    fun retryDownload(episodeId: Long) {
        if (!downloader.retryErrors(episodeId)) return
        downloadPreferences.downloadManuallyPaused(true).set(false)
        AnimeDownloadJob.start(context, userInitiated = true)
    }

    /**
     * Tells the downloader to pause downloads.
     */
    fun pauseDownloads() {
        downloadPreferences.downloadManuallyPaused(true).set(true)
        downloader.waitFor(TransferWait.MANUAL)
        AnimeDownloadJob.stop(context)
    }

    /**
     * Empties the download queue.
     */
    fun clearQueue() {
        downloadPreferences.downloadManuallyPaused(true).set(false)
        downloader.clearQueue()
        downloader.stop()
    }

    /**
     * Returns the download from queue if the episode is queued for download
     * else it will return null which means that the episode is not queued for download
     *
     * @param episodeId the episode to check.
     */
    fun getQueuedDownloadOrNull(episodeId: Long): AnimeDownload? {
        return queueState.value.find { it.episode.id == episodeId }
    }

    internal suspend fun previewEpisodeImports(
        anime: Anime,
        episodes: List<Episode>,
        files: List<Uri>,
    ): List<EpisodeImportCandidate> = withContext(Dispatchers.IO) {
        val source = sourceManager.get(anime.source) as? AnimeHttpSource ?: return@withContext emptyList()
        val resolver = context.contentResolver
        val uris = files.distinct()
        val names = uris.map { uri ->
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull() ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')
        }
        val matches = matchEpisodeImports(names, episodes.filter { it.animeId == anime.id })
        val existing = provider.findAnimeDir(anime.title, source)?.listFiles().orEmpty().mapNotNull { it.name }.toSet()
        uris.indices.map { index ->
            val episode = matches[index]
            val status = when {
                names[index].episodeImportFormat() == null -> EpisodeImportStatus.Unsupported
                episode == null -> EpisodeImportStatus.Unmatched
                provider.getValidEpisodeDirNames(episode.name, episode.scanlator).any(existing::contains) ->
                    EpisodeImportStatus.Exists
                else -> EpisodeImportStatus.Ready
            }
            EpisodeImportCandidate(uris[index], names[index], episode, status)
        }
    }

    internal suspend fun importEpisode(anime: Anime, candidate: EpisodeImportCandidate): Boolean =
        withContext(Dispatchers.IO) {
            if (candidate.status != EpisodeImportStatus.Ready) return@withContext false
            val expected = candidate.episode ?: return@withContext false
            val format = candidate.fileName.episodeImportFormat() ?: return@withContext false
            val source = sourceManager.get(anime.source) as? AnimeHttpSource ?: return@withContext false
            awaitReady()
            downloader.withEpisodeFiles(expected.id) {
                val episode = Injekt.get<GetEpisode>().await(expected.id)
                    ?.takeIf {
                        it.animeId == anime.id && it.url == expected.url && it.name == expected.name &&
                            it.scanlator == expected.scanlator
                    }
                    ?: return@withEpisodeFiles false
                if (getQueuedDownloadOrNull(episode.id) != null) return@withEpisodeFiles false
                try {
                    persistEpisodeImport(anime, episode, source, candidate.uri, format)
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    logcat(LogPriority.WARN, error) { "Could not import the selected episode" }
                    false
                }
            }
        }

    private suspend fun persistEpisodeImport(
        anime: Anime,
        episode: Episode,
        source: AnimeHttpSource,
        uri: Uri,
        format: VideoTransferFormat,
    ): Boolean {
        val animeDir = provider.getAnimeDir(anime.title, source)
        val alternatives = provider.getValidEpisodeDirNames(episode.name, episode.scanlator)
        if (alternatives.any { animeDir.findFile(it) != null }) return false

        val finalName = provider.getEpisodeDirName(episode.name, episode.scanlator)
        val stageName = "episode-import-${UUID.randomUUID()}${AnimeDownloader.TMP_DIR_SUFFIX}"
        val stage = animeDir.createDirectory(stageName) ?: return false
        try {
            val opened = context.contentResolver.openInputStream(uri) ?: return false
            opened.buffered().use { input ->
                input.mark(IMPORT_PROBE_SIZE)
                val prefix = ByteArray(IMPORT_PROBE_SIZE)
                var filled = 0
                while (filled < prefix.size) {
                    val count = input.read(prefix, filled, prefix.size - filled)
                    if (count < 0) break
                    filled += count
                }
                input.reset()
                if (VideoTransferFormat.fromBytes(prefix.copyOf(filled), context.contentResolver.getType(uri)) != format) {
                    return false
                }

                val output = stage.createFile("video.${format.extension}") ?: return false
                output.openOutputStream().use { stream ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        stream.write(buffer, 0, read)
                    }
                }
            }
            DiskUtil.createNoMediaFile(stage, context)
            currentCoroutineContext().ensureActive()
            return withContext(NonCancellable) {
                if (getQueuedDownloadOrNull(episode.id) != null || alternatives.any { animeDir.findFile(it) != null }) {
                    return@withContext false
                }
                if (!stage.renameTo(finalName)) return@withContext false
                runCatching { cache.addEpisode(finalName, animeDir, anime) }.onFailure { cache.invalidateCache() }
                true
            }
        } finally {
            animeDir.findFile(stageName)?.delete()
        }
    }

    fun startDownloadNow(episodeId: Long) {
        val existingDownload = getQueuedDownloadOrNull(episodeId)
        // If not in queue try to start a new download
        val toAdd = existingDownload ?: runBlocking { AnimeDownload.fromEpisodeId(episodeId) } ?: return
        downloader.updateQueue(listOf(toAdd), addMissing = existingDownload == null, interruptActive = true)
        startDownloads()
    }

    /**
     * Reorders the download queue.
     *
     * @param downloads value to set the download queue to
     */
    fun reorderQueue(downloads: List<AnimeDownload>) {
        downloader.updateQueue(downloads)
    }

    /**
     * Tells the downloader to enqueue the given list of episodes.
     *
     * @param anime the anime of the episodes.
     * @param episodes the list of episodes to enqueue.
     * @param autoStart whether to start the downloader after enqueuing the episodes.
     * @param alt whether to use the alternative downloader
     */
    fun downloadEpisodes(
        anime: Anime,
        episodes: List<Episode>,
        autoStart: Boolean = true,
        alt: Boolean = false,
        video: Video? = null,
    ) {
        val filteredEpisodes = getEpisodesToDownload(episodes)
        downloader.queueEpisodes(anime, filteredEpisodes, autoStart, alt, video)
    }

    /**
     * Tells the downloader to enqueue the given list of downloads at the start of the queue.
     *
     * @param downloads the list of downloads to enqueue.
     */
    fun addDownloadsToStartOfQueue(downloads: List<AnimeDownload>) {
        if (downloads.isEmpty()) return
        downloader.updateQueue(downloads, addMissing = true)
        if (!AnimeDownloadJob.isRunning(context)) startDownloads()
    }

    /**
     * Builds the page list of a downloaded episode.
     *
     * @param source the source of the episode.
     * @param anime the anime of the episode.
     * @param episode the downloaded episode.
     * @return an observable containing the list of pages from the episode.
     */
    fun buildVideo(source: AnimeSource, anime: Anime, episode: Episode): Video {
        val episodeDir =
            provider.findEpisodeDir(episode.name, episode.scanlator, anime.title, source)
        val files = episodeDir?.listFiles().orEmpty()
            .filter { "video" in it.type.orEmpty() }

        if (files.isEmpty()) {
            throw Exception(context.stringResource(AYMR.strings.video_list_empty_error))
        }

        val ultra = episodeDir?.let { UltraFiles.completed(context, it) }
        val file = ultra ?: files.firstOrNull { it.name != UltraFiles.VIDEO }
            ?: throw Exception(context.stringResource(AYMR.strings.video_list_empty_error))

        return Video(
            videoUrl = file.uri.toString(),
            videoTitle = "download: " + file.uri.toString(),
            memo = if (ultra != null) UltraFiles.memo else kotlinx.serialization.json.JsonObject(emptyMap()),
            initialized = true,
        ).apply { status = Video.State.READY }
    }

    /** File discovery stays off the UI thread; progress itself comes from the durable Ultra journal. */
    internal suspend fun describeUltra(
        anime: Anime,
        episode: Episode,
    ): eu.kanade.tachiyomi.data.download.anime.ultra.UltraTask? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val source = sourceManager.getOrStub(anime.source)
            val folder = provider.findEpisodeDir(episode.name, episode.scanlator, anime.title, source)
                ?: return@withContext null
            eu.kanade.tachiyomi.data.download.anime.ultra.UltraDownloads.describe(
                context,
                folder,
                "${anime.title} · ${episode.name}",
                anime.id,
                episode.id,
            )
        }

    internal suspend fun deleteStoredDownload(
        task: eu.kanade.tachiyomi.data.download.anime.ultra.UltraTask,
        onlyUltra: Boolean,
    ) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
        if (!onlyUltra) {
            queueState.value.filter { it.episode.id == task.episodeId }.map { it.episode }
                .takeIf { it.isNotEmpty() }?.let(::removeFromDownloadQueue)
        }
        try {
            eu.kanade.tachiyomi.data.download.anime.ultra.UltraDownloads.delete(context, task, onlyUltra)
            if (!onlyUltra) {
                val episode = Injekt.get<tachiyomi.domain.items.episode.interactor.GetEpisode>().await(task.episodeId)
                val anime = Injekt.get<tachiyomi.domain.entries.anime.interactor.GetAnime>().await(task.animeId)
                if (episode != null && anime != null) cache.removeEpisodes(listOf(episode), anime)
            }
        } finally {
            // Includes partially successful deletion: badges and occupied space must reflect the filesystem.
            cache.invalidateCache()
        }
    }

    /**
     * Returns true if the episode is downloaded.
     *
     * @param episodeName the name of the episode to query.
     * @param episodeScanlator scanlator of the episode to query
     * @param animeTitle the title of the anime to query.
     * @param sourceId the id of the source of the episode.
     * @param skipCache whether to skip the directory cache and check in the filesystem.
     */
    fun isEpisodeDownloaded(
        episodeName: String,
        episodeScanlator: String?,
        animeTitle: String,
        sourceId: Long,
        skipCache: Boolean = false,
    ): Boolean {
        return cache.isEpisodeDownloaded(
            episodeName,
            episodeScanlator,
            animeTitle,
            sourceId,
            skipCache,
        )
    }

    /**
     * Returns the amount of downloaded episodes.
     */
    fun getDownloadCount(): Int {
        return cache.getTotalDownloadCount()
    }

    /**
     * Returns the amount of downloaded/local episodes for an anime.
     *
     * @param anime the anime to check.
     */
    fun getDownloadCount(anime: Anime): Int {
        return if (anime.source == LocalAnimeSource.ID) {
            LocalAnimeSourceFileSystem(storageManager).getFilesInAnimeDirectory(anime.url)
                .count { ArchiveAnime.isSupported(it) }
        } else {
            cache.getDownloadCount(anime)
        }
    }

    /**
     * Returns the size of downloaded episodes.
     */
    fun getDownloadSize(): Long {
        return cache.getTotalDownloadSize()
    }

    /**
     * Returns the size of downloaded/local episodes for an anime.
     *
     * @param anime the anime to check.
     */
    fun getDownloadSize(anime: Anime): Long {
        return if (anime.source == LocalAnimeSource.ID) {
            LocalAnimeSourceFileSystem(storageManager).getAnimeDirectory(anime.url)
                ?.size() ?: 0L
        } else {
            cache.getDownloadSize(anime)
        }
    }

    fun cancelQueuedDownloads(downloads: List<AnimeDownload>) {
        downloader.cancelQueued(downloads)
    }

    /**
     * Deletes the directories of a list of downloaded episodes.
     *
     * @param episodes the list of episodes to delete.
     * @param anime the anime of the episodes.
     * @param source the source of the episodes.
     */
    fun deleteEpisodes(episodes: List<Episode>, anime: Anime, source: AnimeSource) {
        launchIO {
            val filteredEpisodes = getEpisodesToDelete(episodes, anime)
            if (filteredEpisodes.isEmpty()) {
                return@launchIO
            }

            removeFromDownloadQueue(filteredEpisodes)
            val (animeDir, episodeDirs) = provider.findEpisodeDirs(
                filteredEpisodes,
                anime,
                source,
            )
            episodeDirs.forEach {
                eu.kanade.tachiyomi.data.download.anime.ultra.UltraDownloads.removeFolder(context, it.uri)
                it.delete()
            }
            cache.removeEpisodes(filteredEpisodes, anime)

            // Delete anime directory if empty
            if (animeDir?.listFiles()?.isEmpty() == true) {
                deleteAnime(anime, source, removeQueued = false)
            }
        }
    }

    /**
     * Deletes the directory of a downloaded anime.
     *
     * @param anime the anime to delete.
     * @param source the source of the anime.
     * @param removeQueued whether to also remove queued downloads.
     */
    fun deleteAnime(anime: Anime, source: AnimeSource, removeQueued: Boolean = true) {
        launchIO {
            if (removeQueued) {
                downloader.removeFromQueue(anime)
            }
            provider.findAnimeDir(anime.title, source)?.let { directory ->
                directory.listFiles().orEmpty().filter { it.isDirectory }.forEach {
                    eu.kanade.tachiyomi.data.download.anime.ultra.UltraDownloads.removeFolder(context, it.uri)
                }
                directory.delete()
            }
            cache.removeAnime(anime)
            // Delete source directory if empty
            val sourceDir = provider.findSourceDir(source)
            if (sourceDir?.listFiles()?.isEmpty() == true) {
                sourceDir.delete()
                cache.removeSource(source)
            }
        }
    }

    private fun removeFromDownloadQueue(episodes: List<Episode>) {
        val wasRunning = downloader.isRunning
        if (wasRunning) {
            downloader.pause()
        }

        downloader.removeFromQueue(episodes)

        if (wasRunning) {
            if (queueState.value.isEmpty()) {
                downloader.stop()
            } else if (queueState.value.isNotEmpty()) {
                downloader.start()
            }
        }
    }

    /**
     * Adds a list of episodes to be deleted later.
     *
     * @param episodes the list of episodes to delete.
     * @param anime the anime of the episodes.
     */
    suspend fun enqueueEpisodesToDelete(episodes: List<Episode>, anime: Anime) {
        pendingDeleter.addEpisodes(getEpisodesToDelete(episodes, anime), anime)
    }

    /**
     * Triggers the execution of the deletion of pending episodes.
     */
    fun deletePendingEpisodes() {
        val pendingEpisodes = pendingDeleter.getPendingEpisodes()
        for ((anime, episodes) in pendingEpisodes) {
            val source = sourceManager.get(anime.source) ?: continue
            deleteEpisodes(episodes, anime, source)
        }
    }

    /**
     * Renames source download folder
     *
     * @param oldSource the old source.
     * @param newSource the new source.
     */
    fun renameSource(oldSource: AnimeSource, newSource: AnimeSource) {
        val oldFolder = provider.findSourceDir(oldSource) ?: return
        val newName = provider.getSourceDirName(newSource)

        if (oldFolder.name == newName) return

        val capitalizationChanged = oldFolder.name.equals(newName, ignoreCase = true)
        if (capitalizationChanged) {
            val tempName = newName + AnimeDownloader.TMP_DIR_SUFFIX
            if (!oldFolder.renameTo(tempName)) {
                logcat(LogPriority.ERROR) { "Failed to rename source download folder: ${oldFolder.name}" }
                return
            }
        }

        if (!oldFolder.renameTo(newName)) {
            logcat(LogPriority.ERROR) { "Failed to rename source download folder: ${oldFolder.name}" }
        }
    }

    /**
     * Renames an already downloaded episode
     *
     * @param source the source of the anime.
     * @param anime the anime of the episode.
     * @param oldEpisode the existing episode with the old name.
     * @param newEpisode the target episode with the new name.
     */
    suspend fun renameEpisode(source: AnimeSource, anime: Anime, oldEpisode: Episode, newEpisode: Episode) {
        val oldNames = provider.getValidEpisodeDirNames(oldEpisode.name, oldEpisode.scanlator)
        val animeDir = provider.getAnimeDir(anime.title, source)

        // Assume there's only 1 version of the episode name formats present
        val oldFolder = oldNames.asSequence()
            .mapNotNull { animeDir.findFile(it) }
            .firstOrNull()

        val newName = provider.getEpisodeDirName(newEpisode.name, newEpisode.scanlator)

        if (oldFolder?.name == newName) return

        if (oldFolder?.renameTo(newName) == true) {
            cache.removeEpisode(oldEpisode, anime)
            cache.addEpisode(newName, animeDir, anime)
        } else {
            logcat(LogPriority.ERROR) { "Could not rename downloaded episode: ${oldNames.joinToString()}" }
        }
    }

    private suspend fun getEpisodesToDelete(episodes: List<Episode>, anime: Anime): List<Episode> {
        // Retrieve the categories that are set to exclude from being deleted on read
        val categoriesToExclude =
            downloadPreferences.removeExcludeAnimeCategories().get().map(String::toLong)

        val categoriesForAnime = getCategories.await(anime.id)
            .map { it.id }
            .ifEmpty { listOf(0) }
        val filteredCategoryAnime = if (categoriesForAnime.intersect(categoriesToExclude).isNotEmpty()) {
            episodes.filterNot { it.seen }
        } else {
            episodes
        }

        return if (!downloadPreferences.removeBookmarkedChapters().get()) {
            filteredCategoryAnime.filterNot { it.bookmark }
        } else {
            filteredCategoryAnime
        }
    }

    private fun getEpisodesToDownload(episodes: List<Episode>): List<Episode> {
        return if (!downloadPreferences.downloadFillermarkedItems().get()) {
            episodes.filterNot { it.fillermark }
        } else {
            episodes
        }
    }

    fun statusFlow(): Flow<AnimeDownload> = queueState
        .flatMapLatest { downloads ->
            downloads
                .map { download ->
                    download.statusFlow.drop(1).map { download }
                }
                .merge()
        }
        .onStart {
            emitAll(
                queueState.value.filter { download -> download.status == AnimeDownload.State.DOWNLOADING }
                    .asFlow(),
            )
        }

    fun progressFlow(): Flow<AnimeDownload> = queueState
        .flatMapLatest { downloads ->
            downloads
                .map { download ->
                    merge(download.progressFlow.drop(1), download.transfer.state).map { download }
                }
                .merge()
        }
        .onStart {
            emitAll(
                queueState.value.filter { download -> download.status == AnimeDownload.State.DOWNLOADING }
                    .asFlow(),
            )
        }
}
