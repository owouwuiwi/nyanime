// Modified for Nyanime.
package eu.kanade.tachiyomi.data.download.manga.model

import nyanime.extension.internal.MangaLayerReading

import eu.kanade.tachiyomi.data.download.transfer.TransferPhase
import eu.kanade.tachiyomi.data.download.transfer.TransferRuntime
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.interactor.GetChapter
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.source.manga.service.MangaSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class MangaDownload(
    val source: HttpSource,
    val manga: Manga,
    val chapter: Chapter,
) {
    @Transient
    val transfer = TransferRuntime()

    private val loadedPages = MutableStateFlow<List<Page>?>(null)
    var pages: List<Page>?
        get() = loadedPages.value
        set(value) { loadedPages.value = value }
    val reading by lazy { MangaLayerReading(source) }

    val totalProgress: Int
        get() = pages?.sumOf(Page::progress) ?: 0

    val downloadedImages: Int
        get() = pages?.count { it.status == Page.State.READY } ?: 0

    @Transient
    private val _statusFlow = MutableStateFlow(State.NOT_DOWNLOADED)

    @Transient
    val statusFlow = _statusFlow.asStateFlow()
    var status: State
        get() = _statusFlow.value
        set(status) {
            _statusFlow.value = status
            if (status == State.ERROR) transfer.phase(TransferPhase.FAILED)
        }

    @Transient
    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    val progressFlow = loadedPages.flatMapLatest { pages ->
        if (pages.isNullOrEmpty()) flowOf(0) else combine(pages.map(Page::progressFlow)) { it.average().toInt() }
    }
        .distinctUntilChanged()
        .debounce(50)

    val progress: Int
        get() {
            val pages = pages.orEmpty()
            return if (pages.isEmpty()) 0 else pages.sumOf(Page::progress) / pages.size
        }

    enum class State(val value: Int) {
        NOT_DOWNLOADED(0),
        QUEUE(1),
        DOWNLOADING(2),
        DOWNLOADED(3),
        ERROR(4),
    }

    companion object {
        suspend fun fromChapterId(
            chapterId: Long,
            getChapter: GetChapter = Injekt.get(),
            getManga: GetManga = Injekt.get(),
            sourceManager: MangaSourceManager = Injekt.get(),
        ): MangaDownload? {
            val chapter = getChapter.await(chapterId) ?: return null
            val manga = getManga.await(chapter.mangaId) ?: return null
            val source = sourceManager.get(manga.source) as? HttpSource ?: return null

            return MangaDownload(source, manga, chapter)
        }
    }
}
