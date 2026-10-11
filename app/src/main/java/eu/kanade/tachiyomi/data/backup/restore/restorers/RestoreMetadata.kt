package eu.kanade.tachiyomi.data.backup.restore.restorers

/** Prefer the newer favorite's original date. A cached non-favorite has no date to contribute. */
internal fun restoredFavoriteDate(newer: Long?, older: Long?, now: Long = System.currentTimeMillis()): Long {
    return newer?.takeIf { it in 1..now } ?: older?.takeIf { it in 1..now } ?: 0L
}

/** Older history-only backups carry URLs and timestamps, with no episode or chapter metadata. */
internal inline fun <T> List<T>.activeHistoryUrls(url: (T) -> String, time: (T) -> Long): Set<String> {
    val urls = linkedSetOf<String>()
    for (event in this) {
        if (time(event) > 0L) url(event).takeIf { it.isNotBlank() }?.let(urls::add)
    }
    return urls
}
