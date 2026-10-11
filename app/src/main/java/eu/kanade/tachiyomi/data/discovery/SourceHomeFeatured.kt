package eu.kanade.tachiyomi.data.discovery

import tachiyomi.domain.discovery.SectionState
import tachiyomi.domain.discovery.SourceHomeGroup
import tachiyomi.domain.discovery.SourceHomeGroupAccess
import tachiyomi.domain.discovery.SourceHomePage
import tachiyomi.domain.discovery.SourceHomeSectionRole
import tachiyomi.domain.discovery.homePresentation
import tachiyomi.domain.entries.anime.model.Anime

/** A projection of the selected Home and the provider scope that supplied its preview. */
internal class SourceHomeFeatured private constructor(
    private val access: SourceHomeGroupAccess,
    private val requested: List<SourceHomeGroup.Section>,
    private val classicFallback: Boolean,
) {
    val first = requested.first()
    private val observed = requested.mapTo(hashSetOf()) { it.id }
    private val sources = requireNotNull(access.group).sourceIds

    fun replaces(row: SourceHomeGroup.Row): Boolean {
        val section = row.sections.singleOrNull() ?: return false
        return section.editorialRole == SourceHomeSectionRole.FEATURED && section in requested
    }

    fun requests(
        current: SourceHomeGroupAccess,
        sections: Map<String, SectionState<SourceHomePage>>,
        retry: Boolean,
    ): List<String> {
        if (current != access) return emptyList()
        return requested.map { it.id }.filter { id ->
            val state = sections[id]
            !retry || state == null || (!state.loading && (state.error != null || state.stale))
        }
    }

    fun snapshot(
        current: SourceHomeGroupAccess,
        sections: Map<String, SectionState<SourceHomePage>>,
    ): Map<String, SectionState<SourceHomePage>> =
        if (current == access) sections.filterKeys { it in observed } else emptyMap()

    fun collect(
        sections: Map<String, SectionState<SourceHomePage>>,
        viewing: HomeViewingSignals,
    ): SectionState<SourceHomePage> {
        val states = requested.map { sections[it.id] ?: SectionState<SourceHomePage>() }
        val pages = states.mapNotNull { it.data }
        val loading = states.any { it.loading }
        val errors = states.mapNotNull { it.error }.distinct()
        val entries = pages.flatMap { it.items }.filter { it.inScope() }
        val works = FeaturedHomeCards.items(entries)
        val ranked = viewing.rankSourceFeatured(works)
        val items = if (classicFallback) ranked.take(CLASSIC_FALLBACK_LIMIT) else ranked
        return SectionState(
            data = if (items.isEmpty() && (loading || pages.isEmpty())) {
                null
            } else {
                // An individual section title may describe only a subset of a combined feed.
                val singleFeed = requested.size == 1
                val heading = if (singleFeed) pages.firstOrNull()?.title ?: first.title else null
                SourceHomePage(items, pages.any { it.hasNextPage }, heading)
            },
            loading = loading,
            stale = states.any { it.stale },
            error = errors.takeIf { it.isNotEmpty() }?.joinToString("\n"),
        )
    }

    private fun Anime.inScope(): Boolean =
        source in sources && homePresentation?.choices.orEmpty().all { it.sourceId in sources }

    companion object {
        private const val CLASSIC_FALLBACK_LIMIT = 8
        private val fallbackRoles = setOf(SourceHomeSectionRole.DEFAULT, SourceHomeSectionRole.ADDITIONS)

        fun create(access: SourceHomeGroupAccess, editorial: Boolean): SourceHomeFeatured? {
            if (access.offline || access.loading) return null
            val group = access.group ?: return null
            // Group sections already collapse identical IDs across providers in declaration order.
            val sections = group.sections.filterNot { it.supportsDate }
            val featured = sections.filter { it.editorialRole == SourceHomeSectionRole.FEATURED }
            // A declared selection is authoritative, even if it is short or currently empty.
            // A regular shelf can supply a fallback only for Homes without a featured section.
            val requested = featured.ifEmpty {
                listOfNotNull(
                    sections.firstOrNull {
                        it.layout == "posters" &&
                            it.group == null &&
                            it.editorialRole in fallbackRoles
                    },
                )
            }
            if (requested.isEmpty()) return null
            return SourceHomeFeatured(
                access,
                requested,
                classicFallback = !editorial && featured.isEmpty(),
            )
        }
    }
}
