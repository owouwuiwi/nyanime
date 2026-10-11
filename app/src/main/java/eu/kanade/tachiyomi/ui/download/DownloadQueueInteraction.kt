package eu.kanade.tachiyomi.ui.download

import eu.kanade.tachiyomi.data.download.transfer.TransferRuntime

/**
 * A transfer retains its runtime through progress changes, pauses and retries. A newly
 * queued copy of the same episode or chapter has a different runtime. Keep that distinction
 * while a confirmation is open, including when an entire title or queue was selected.
 */
internal class DownloadCancellation private constructor(
    val scope: Scope,
    private val transfers: Set<TransferRuntime>,
) {
    enum class Scope { ITEM, TITLE, QUEUE }

    fun <T : DownloadQueueEntry> remaining(queue: List<T>): List<T> = queue.filter { it.runtime in transfers }

    companion object {
        fun item(entry: DownloadQueueEntry) = DownloadCancellation(Scope.ITEM, setOf(entry.runtime))

        fun title(queue: List<DownloadQueueEntry>, entry: DownloadQueueEntry) = DownloadCancellation(
            Scope.TITLE,
            queue.filter { it.titleId == entry.titleId }.mapTo(hashSetOf(), DownloadQueueEntry::runtime),
        )

        fun all(queue: List<DownloadQueueEntry>) =
            DownloadCancellation(Scope.QUEUE, queue.mapTo(hashSetOf(), DownloadQueueEntry::runtime))
    }
}

/** Reconcile the drag with live entries so arrivals, completions and replacements survive. */
internal fun <T : DownloadQueueEntry> downloadOrder(
    queue: List<T>,
    draft: List<TransferRuntime>?,
): List<T> {
    if (draft == null) return queue
    val live = queue.associateByTo(linkedMapOf(), DownloadQueueEntry::runtime)
    return draft.mapNotNull(live::remove) + live.values
}
