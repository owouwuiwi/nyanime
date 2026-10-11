package eu.kanade.tachiyomi.data.discovery

import eu.kanade.tachiyomi.ui.discovery.manga.MangaHomeRowState
import tachiyomi.domain.discovery.SourceHomeSection
import tachiyomi.domain.discovery.SourceHomeSectionRole

internal val SourceHomeSection.preservesChapterEvents: Boolean
    get() = layout == "chapters" || editorialRole == SourceHomeSectionRole.FEATURED

internal val SourceHomeSection.editorialGroup: Pair<SourceHomeSectionRole, String>?
    get() = group?.let { editorialRole to it.id }

/** Every provider's featured section participates, even when its section ID is different. */
internal object MangaHomeFeatured {
    data class Content(val items: List<MangaHomeItem>, val loading: Boolean)

    /** A group loads the current variant, or its first choice before the shelf is visible. */
    fun sectionsForRefresh(sections: List<SourceHomeSection>, selected: Collection<String>): List<SourceHomeSection> {
        val selectedInGroup = sections.filter { it.group != null }
            .groupBy { it.editorialGroup }
            .values.mapTo(hashSetOf()) { variants ->
                (variants.firstOrNull { it.id in selected } ?: variants.first()).id
            }
        val featured = featuredSections(sections).mapTo(hashSetOf()) { it.id }
        return sections.distinctBy { it.id }.filter {
            it.group == null || it.id in selectedInGroup || it.id in featured
        }
    }

    fun collect(sections: List<SourceHomeSection>, rows: Map<String, MangaHomeRowState>): Content {
        val featured = featuredSections(sections)
        val chosen = featured.ifEmpty { sections.take(1) }
        val items = MangaHomeMerge.merge(chosen.mapNotNull { rows[it.id]?.page }, preserveChapterEvents = true).items
        val loading = items.isEmpty() &&
            chosen.any {
                val row = rows[it.id]
                row?.page == null && row?.error == null && row?.loading != false
            }
        return Content(if (featured.isEmpty()) items.take(8) else items, loading)
    }

    private fun featuredSections(sections: List<SourceHomeSection>) =
        sections.filter { it.editorialRole == SourceHomeSectionRole.FEATURED }.distinctBy { it.id }
}
