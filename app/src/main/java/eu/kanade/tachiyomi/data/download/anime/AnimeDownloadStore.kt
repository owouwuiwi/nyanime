// Modified for Nyanime.
package eu.kanade.tachiyomi.data.download.anime

import android.content.Context
import androidx.core.content.edit
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.download.anime.model.AnimeDownload
import eu.kanade.tachiyomi.data.download.transfer.DownloadQueuePersistence
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.atomic.AtomicInteger

/**
 * This class is used to persist active downloads across application restarts.
 */
class AnimeDownloadStore(
    context: Context,
    private val sourceManager: AnimeSourceManager = Injekt.get(),
    private val json: Json = Injekt.get(),
    private val getAnime: GetAnime = Injekt.get(),
    private val getEpisode: GetEpisode = Injekt.get(),
) {

    /**
     * Preference file where active downloads are stored.
     */
    private val preferences = context.getSharedPreferences("active_downloads", Context.MODE_PRIVATE)

    /**
     * Counter used to keep the queue order.
     */
    private val counter = AtomicInteger()

    /**
     * Adds a list of downloads to the store.
     *
     * @param downloads the list of downloads to add.
     */
    fun addAll(downloads: List<AnimeDownload>) {
        preferences.edit {
            downloads.forEach {
                val entry = it.stored(counter.getAndIncrement())
                putString(getKey(entry.episodeId), json.encodeToString(entry))
            }
        }
    }

    /** Persist a single reordered snapshot while retaining records for sources that are still unavailable. */
    fun reorder(previous: List<AnimeDownload>, downloads: List<AnimeDownload>) {
        val replacedIds = (previous.asSequence() + downloads.asSequence()).map { it.episode.id }.toSet()
        val dormant = storedDownloads().filter { it.episodeId !in replacedIds }
        val reordered = downloads.mapIndexed { order, download -> download.stored(order) } + dormant
        preferences.edit {
            replacedIds.forEach { remove(getKey(it)) }
            reordered.forEachIndexed { order, download ->
                putString(getKey(download.episodeId), json.encodeToString(download.copy(order = order)))
            }
        }
        counter.set(reordered.size)
    }

    /**
     * Removes a list of downloads from the store.
     *
     * @param downloads the download to remove.
     */
    fun removeAll(downloads: List<AnimeDownload>) {
        preferences.edit {
            downloads.forEach { remove(getKey(it.episode.id)) }
        }
    }

    /**
     * Removes all the downloads from the store.
     */
    fun clear() {
        preferences.edit {
            preferences.all.keys.filter { it.startsWith("anime:") }.forEach(::remove)
        }
        counter.set(0)
    }

    fun isQueued(download: AnimeDownload): Boolean = preferences.contains(getKey(download.episode.id))

    /**
     * Returns the list of downloads to restore. It should be called in a background thread.
     */
    suspend fun restore(): List<AnimeDownload> {
        DownloadQueuePersistence.migrate(preferences, "anime") { deserialize(it)?.episodeId?.toString() }
        val stored = storedDownloads()
        counter.updateAndGet { maxOf(it, (stored.lastOrNull()?.order ?: -1) + 1) }

        // Missing sources remain persisted and can be restored when their extension becomes ready.
        val cachedAnime = mutableMapOf<Long, Anime?>()
        return stored.mapNotNull { (animeId, episodeId) ->
            if (animeId !in cachedAnime) cachedAnime[animeId] = getAnime.await(animeId)
            val anime = cachedAnime[animeId] ?: return@mapNotNull null
            val source = sourceManager.get(anime.source) as? AnimeHttpSource ?: return@mapNotNull null
            val episode = getEpisode.await(episodeId) ?: return@mapNotNull null
            AnimeDownload(source, anime, episode)
        }
    }

    private fun storedDownloads(): List<AnimeDownloadObject> = preferences.all
        .asSequence()
        .filter { (key) -> key.startsWith("anime:") }
        .mapNotNull { (_, value) -> (value as? String)?.let(::deserialize) }
        .sortedBy { it.order }
        .toList()

    private fun getKey(episodeId: Long): String = "anime:$episodeId"

    private fun AnimeDownload.stored(order: Int): AnimeDownloadObject = AnimeDownloadObject(anime.id, episode.id, order)

    /**
     * Restore a download from a string.
     *
     * @param string the download as string.
     */
    private fun deserialize(string: String): AnimeDownloadObject? {
        return try {
            json.decodeFromString<AnimeDownloadObject>(string)
        } catch (e: Exception) {
            null
        }
    }
}

/**
 * Class used for download serialization
 *
 * @param animeId the id of the anime.
 * @param episodeId the id of the episode.
 * @param order the order of the download in the queue.
 */
@Serializable
private data class AnimeDownloadObject(val animeId: Long, val episodeId: Long, val order: Int)
