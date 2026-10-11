package eu.kanade.tachiyomi.data.discovery

import tachiyomi.domain.discovery.SourceHomeGroup
import tachiyomi.domain.discovery.SourceHomeListing
import tachiyomi.domain.discovery.SourceHomeSource

/** Extension-declared reading categories share the same navigation and search identity. */
object MangaHomeCategories {
    const val DEFAULT_HOME = "manga"
    const val DEFAULT_CATEGORY = "nyanime:manga"
    private const val PREFIX = "nyanime:manga-home:"

    fun key(homeId: String): String = if (homeId == DEFAULT_HOME) DEFAULT_CATEGORY else PREFIX + homeId

    fun homeId(category: String?): String? = when {
        category == DEFAULT_CATEGORY -> DEFAULT_HOME
        category?.startsWith(PREFIX) == true -> category.removePrefix(PREFIX).takeIf(String::isNotEmpty)
        else -> null
    }

    fun groups(listing: SourceHomeListing): List<SourceHomeGroup> {
        val declared = listing.groups.map { it.copy(id = key(it.id)) }
        return if (!listing.nativeFallback || declared.any { it.id == DEFAULT_CATEGORY }) {
            declared
        } else {
            listOf(SourceHomeGroup(DEFAULT_CATEGORY, "Manga", emptyList())) + declared
        }
    }

    fun sources(listing: SourceHomeListing, homeId: String): List<SourceHomeSource> =
        listing.homes.filter { it.homeId == homeId }

    fun includesSource(listing: SourceHomeListing, homeId: String, sourceId: Long): Boolean {
        return includesSource(homeId, listing.homes.filter { it.id == sourceId }.map { it.homeId }.toSet())
    }

    fun includesSource(homeId: String, declaredHomeIds: Set<String>): Boolean =
        if (declaredHomeIds.isEmpty()) homeId == DEFAULT_HOME else homeId in declaredHomeIds

    /** Use the same effective declarations as the feed, including active layers. */
    internal class LocalRows(
        listing: SourceHomeListing,
        private val homeId: String,
        private val declaredHomeIds: (Long) -> Set<String>,
    ) {
        private val loading = listing.loading
        private val homes = listing.homes.groupBy({ it.id }, { it.homeId })
        val visibleSources = homes.keys + listing.browseSources.map { it.id }

        fun <T> select(rows: List<T>, selectedSource: Long?, limit: Int, sourceId: (T) -> Long): List<T> {
            if (loading || rows.isEmpty()) return emptyList()
            // A hidden category must not move to the default Home. Consult the live registry
            // only for sources without visible declarations, once per source in this batch.
            val membership = mutableMapOf<Long, Boolean>()
            return rows.asSequence().filter { row ->
                val owner = sourceId(row)
                (selectedSource == null || selectedSource == owner) &&
                    membership.getOrPut(owner) {
                        homes[owner]?.contains(homeId) ?: includesSource(homeId, declaredHomeIds(owner))
                    }
            }.take(limit).toList()
        }
    }
}
