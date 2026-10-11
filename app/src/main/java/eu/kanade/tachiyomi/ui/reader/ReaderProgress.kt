package eu.kanade.tachiyomi.ui.reader

/**
 * The visible page and its owner are a single checkpoint. A spread may record a different page
 * in chapter progress, but a recreated viewer must still focus the page the reader selected.
 */
internal class ReaderPosition(
    initialChapter: Long,
    initialPage: Int,
    private val checkpoint: (Long, Int) -> Unit,
) {
    var chapterId: Long = initialChapter
        private set
    private var pageIndex = initialPage

    fun select(id: Long, index: Int) {
        if (id == chapterId && index == pageIndex) return
        chapterId = id
        pageIndex = index
        checkpoint(id, index)
    }

    fun pageFor(id: Long, requested: Int?, repeatPage: Long?, fallback: Int, lastPage: Int): Int {
        val page = requested
            ?: pageIndex.takeIf { chapterId == id && it >= 0 }
            ?: repeatPage?.coerceIn(0, Int.MAX_VALUE.toLong())?.toInt()
            ?: fallback
        return page.coerceIn(0, lastPage.coerceAtLeast(0))
    }
}

/** Drain on the UI thread before launching a database write, which may finish after a resume. */
internal class ReaderSessionTimer(private val elapsedMillis: () -> Long) {
    private var startedAt: Long? = null

    fun start() {
        if (startedAt == null) startedAt = elapsedMillis()
    }

    fun drain(restart: Boolean): Long? {
        val start = startedAt ?: return null
        val now = elapsedMillis()
        startedAt = now.takeIf { restart }
        return (now - start).coerceAtLeast(0L)
    }
}
