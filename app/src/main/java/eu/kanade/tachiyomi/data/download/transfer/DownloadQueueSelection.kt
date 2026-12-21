package eu.kanade.tachiyomi.data.download.transfer

/** Apply an order to the live rows, preserving concurrent additions and ignoring stale removals. */
internal fun <T> applyDownloadOrder(
    current: List<T>,
    requested: List<T>,
    id: (T) -> Long,
    addMissing: Boolean,
): List<T> {
    val remaining = current.associateByTo(linkedMapOf(), id)
    val prioritized = requested.distinctBy(id).mapNotNull { download ->
        remaining.remove(id(download)) ?: download.takeIf { addMissing }
    }
    return prioritized + remaining.values
}

/** Keep ongoing items first; fill remaining slots fairly across sources. */
internal fun <T> selectDownloads(
    queue: List<T>,
    slots: Int,
    source: (T) -> Long,
    active: (T) -> Boolean,
): List<T> {
    val maximum = if (slots == 0) 3 else slots.coerceIn(1, 5)
    val result = ArrayList<T>(maximum)
    val occupied = mutableMapOf<Long, Int>()
    val waiting = linkedMapOf<Long, ArrayDeque<T>>()
    // Sample a transfer's state once. Keep its slot during reorders, and count that slot
    // when deciding which source gets the next turn. Ties follow the user's queue order.
    for (item in queue) {
        val key = source(item)
        if (active(item)) {
            result += item
            if (result.size == maximum) return result
            occupied[key] = occupied.getOrDefault(key, 0) + 1
        } else {
            waiting.getOrPut(key) { ArrayDeque() }.addLast(item)
        }
    }
    while (result.size < maximum && waiting.isNotEmpty()) {
        val (key, candidates) = waiting.minBy { occupied.getOrDefault(it.key, 0) }
        result += candidates.removeFirst()
        occupied[key] = occupied.getOrDefault(key, 0) + 1
        if (candidates.isEmpty()) waiting.remove(key)
    }
    return result
}
