package eu.kanade.tachiyomi.data.discovery

/** An ID shared by two providers establishes identity; any conflicting ID vetoes it. */
object MangaHomeMerge {
    fun samePublicWork(left: MangaHomeItem, right: MangaHomeItem): Boolean {
        val a = left.presentation?.catalogIds.orEmpty()
        val b = right.presentation?.catalogIds.orEmpty()
        var shared = false
        for ((catalog, id) in a) {
            val other = b[catalog] ?: continue
            if (other != id) return false
            shared = true
        }
        return shared
    }

    fun merge(
        pages: List<MangaHomePage>,
        preferredSource: Long? = null,
        preserveChapterEvents: Boolean = false,
    ): MangaHomePage {
        val result = mutableListOf<MangaHomeItem>()
        val keys = hashMapOf<String, Int>()
        val identities = hashMapOf<Pair<String, Long>, MutableSet<Int>>()
        val length = pages.maxOfOrNull { it.items.size } ?: 0
        for (pageIndex in 0 until length) {
            for (page in pages) {
                val incoming = page.items.getOrNull(pageIndex) ?: continue
                val chapterEvent = preserveChapterEvents && incoming.isChapterEvent
                val entry = select(incoming, preferredSource.takeUnless { chapterEvent })
                val key = entry.key
                val ids = entry.presentation?.catalogIds.orEmpty()
                var match = keys[key] ?: result.size
                if (!chapterEvent) {
                    // The earliest eligible entry wins, including when a later candidate has the exact key.
                    for ((catalog, id) in ids) {
                        for (position in identities[catalog to id].orEmpty()) {
                            if (position < match && matchesIdentity(result[position], entry, preserveChapterEvents)) {
                                match = position
                            }
                        }
                    }
                }
                if (match == result.size) {
                    keys[key] = match
                    result += entry
                    for ((catalog, id) in ids) identities.getOrPut(catalog to id, ::mutableSetOf).add(match)
                } else {
                    val current = result[match]
                    val previousIds = current.presentation?.catalogIds.orEmpty()
                    for ((catalog, id) in ids) {
                        val previous = previousIds[catalog]
                        if (previous == id) continue
                        if (previous != null) identities[catalog to previous]?.remove(match)
                        identities.getOrPut(catalog to id, ::mutableSetOf).add(match)
                    }
                    result[match] = mergeItems(current, entry, previousIds + ids, preferredSource, preserveChapterEvents)
                }
            }
        }
        return MangaHomePage(result, pages.any { it.hasNextPage })
    }

    private fun matchesIdentity(existing: MangaHomeItem, entry: MangaHomeItem, preserveChapterEvents: Boolean): Boolean {
        if (preserveChapterEvents && (existing.isChapterEvent || entry.isChapterEvent)) return false
        if (!samePublicWork(existing, entry)) return false
        return existing.manga.source != entry.manga.source ||
            existing.sourceVariants.isNotEmpty() &&
            (existing.manga.url == entry.manga.url || existing.sourceVariants.any {
                it.manga.source == entry.manga.source && it.manga.url == entry.manga.url
            })
    }

    private fun mergeItems(
        current: MangaHomeItem,
        entry: MangaHomeItem,
        ids: Map<String, Long>,
        preferredSource: Long?,
        preserveChapterEvents: Boolean,
    ): MangaHomeItem {
        val variants = (listOf(current.variant()) + current.sourceVariants + entry.variant() + entry.sourceVariants)
            .distinctBy { it.manga.source to it.manga.url }
        val selected = if (preserveChapterEvents && current.isChapterEvent) {
            current.variant()
        } else {
            variants.firstOrNull { it.manga.source == preferredSource } ?: current.variant()
        }
        return MangaHomeItem(
            manga = selected.manga,
            presentation = (selected.presentation ?: MangaHomePresentation()).copy(catalogIds = ids),
            sourceTitle = selected.sourceTitle,
            sourceVariants = variants.filterNot {
                it.manga.source == selected.manga.source && it.manga.url == selected.manga.url
            },
            stableKey = current.key,
        )
    }

    private fun select(item: MangaHomeItem, preferredSource: Long?): MangaHomeItem {
        val selected = item.sourceVariants.firstOrNull { it.manga.source == preferredSource } ?: return item
        return MangaHomeItem(
            selected.manga,
            (selected.presentation ?: MangaHomePresentation()).copy(
                catalogIds = item.presentation?.catalogIds.orEmpty(),
            ),
            selected.sourceTitle,
            (listOf(item.variant()) + item.sourceVariants).filterNot {
                it.manga.source == selected.manga.source &&
                    it.manga.url == selected.manga.url
            },
            item.key,
        )
    }
}
