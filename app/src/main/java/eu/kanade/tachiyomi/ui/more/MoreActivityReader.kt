package eu.kanade.tachiyomi.ui.more

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.history.anime.repository.AnimeHistoryRepository
import tachiyomi.domain.history.manga.model.MangaHistoryWithRelations
import tachiyomi.domain.history.manga.repository.MangaHistoryRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

internal sealed interface MoreRecentActivity {
    val title: String
    val cover: Any

    data class Anime(val history: AnimeHistoryWithRelations) : MoreRecentActivity {
        override val title get() = history.title
        override val cover get() = history.coverData
    }

    data class Manga(val history: MangaHistoryWithRelations) : MoreRecentActivity {
        override val title get() = history.title
        override val cover get() = history.coverData
    }
}

internal class MoreActivityReader(
    private val animeHistory: AnimeHistoryRepository = Injekt.get(),
    private val mangaHistory: MangaHistoryRepository = Injekt.get(),
) {
    suspend operator fun invoke(): MoreRecentActivity? = coroutineScope {
        val anime = async { readLatest(animeHistory::getLastAnimeHistory) }
        val manga = async { readLatest(mangaHistory::getLastMangaHistory) }
        latestMoreActivity(anime.await(), manga.await())
    }

    private suspend fun <T> readLatest(read: suspend () -> T?): T? = try {
        read()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        logcat(LogPriority.WARN, error) { "Unable to read recent activity for More" }
        null
    }
}

internal fun latestMoreActivity(
    anime: AnimeHistoryWithRelations?,
    manga: MangaHistoryWithRelations?,
): MoreRecentActivity? {
    val watchedAt = anime?.seenAt?.time?.takeIf { it > 0 }
    val readAt = manga?.readAt?.time?.takeIf { it > 0 }
    return when {
        anime != null && watchedAt != null && (readAt == null || watchedAt >= readAt) -> MoreRecentActivity.Anime(anime)
        manga != null && readAt != null -> MoreRecentActivity.Manga(manga)
        else -> null
    }
}
