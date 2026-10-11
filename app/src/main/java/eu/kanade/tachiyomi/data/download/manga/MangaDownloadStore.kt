// Modified for Nyanime.
package eu.kanade.tachiyomi.data.download.manga

import android.content.Context
import androidx.core.content.edit
import eu.kanade.tachiyomi.data.download.manga.model.MangaDownload
import eu.kanade.tachiyomi.data.download.transfer.DownloadQueuePersistence
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.interactor.GetChapter
import tachiyomi.domain.source.manga.service.MangaSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.atomic.AtomicInteger

/**
 * This class is used to persist active downloads across application restarts.
 */
class MangaDownloadStore(
    context: Context,
    private val sourceManager: MangaSourceManager = Injekt.get(),
    private val json: Json = Injekt.get(),
    private val getManga: GetManga = Injekt.get(),
    private val getChapter: GetChapter = Injekt.get(),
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
    fun addAll(downloads: List<MangaDownload>) {
        preferences.edit {
            downloads.forEach {
                val entry = it.stored(counter.getAndIncrement())
                putString(getKey(entry.chapterId), json.encodeToString(entry))
            }
        }
    }

    fun reorder(downloads: List<MangaDownload>) {
        val ids = downloads.mapTo(hashSetOf()) { it.chapter.id }
        val dormant = storedDownloads().filterNot { it.chapterId in ids }
        val reordered = downloads.mapIndexed { order, download -> download.stored(order) } + dormant
        preferences.edit {
            reordered.forEachIndexed { order, download ->
                putString(getKey(download.chapterId), json.encodeToString(download.copy(order = order)))
            }
        }
        counter.set(reordered.size)
    }

    /**
     * Removes a list of downloads from the store.
     *
     * @param downloads the download to remove.
     */
    fun removeAll(downloads: List<MangaDownload>) {
        preferences.edit {
            downloads.forEach { remove(getKey(it.chapter.id)) }
        }
    }

    /**
     * Removes all the downloads from the store.
     */
    fun clear() {
        preferences.edit {
            preferences.all.keys.filter { it.startsWith("manga:") }.forEach(::remove)
        }
        counter.set(0)
    }

    private fun getKey(chapterId: Long): String = "manga:$chapterId"

    fun isQueued(download: MangaDownload): Boolean = preferences.contains(getKey(download.chapter.id))

    /**
     * Returns the list of downloads to restore. It should be called in a background thread.
     */
    suspend fun restore(): List<MangaDownload> {
        DownloadQueuePersistence.migrate(preferences, "manga") { deserialize(it)?.chapterId?.toString() }
        val stored = storedDownloads()
        counter.updateAndGet { maxOf(it, (stored.lastOrNull()?.order ?: -1) + 1) }

        // Missing sources remain persisted and can be restored when their extension becomes ready.
        val cachedManga = mutableMapOf<Long, Manga?>()
        return stored.mapNotNull { (mangaId, chapterId) ->
            if (mangaId !in cachedManga) cachedManga[mangaId] = getManga.await(mangaId)
            val manga = cachedManga[mangaId] ?: return@mapNotNull null
            val source = sourceManager.get(manga.source) as? HttpSource ?: return@mapNotNull null
            val chapter = getChapter.await(chapterId) ?: return@mapNotNull null
            MangaDownload(source, manga, chapter)
        }
    }

    private fun storedDownloads(): List<DownloadObject> = preferences.all
        .asSequence()
        .filter { (key) -> key.startsWith("manga:") }
        .mapNotNull { (_, value) -> (value as? String)?.let(::deserialize) }
        .sortedBy { it.order }
        .toList()

    private fun MangaDownload.stored(order: Int) = DownloadObject(manga.id, chapter.id, order)

    /**
     * Restore a download from a string.
     *
     * @param string the download as string.
     */
    private fun deserialize(string: String): DownloadObject? {
        return try {
            json.decodeFromString<DownloadObject>(string)
        } catch (e: Exception) {
            null
        }
    }
}

/**
 * Class used for download serialization
 *
 * @param mangaId the id of the manga.
 * @param chapterId the id of the chapter.
 * @param order the order of the download in the queue.
 */
@Serializable
private data class DownloadObject(val mangaId: Long, val chapterId: Long, val order: Int)
