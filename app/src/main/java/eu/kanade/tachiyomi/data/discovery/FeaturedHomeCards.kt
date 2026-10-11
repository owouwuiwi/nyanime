package eu.kanade.tachiyomi.data.discovery

import tachiyomi.data.discovery.mergeHomeCards
import tachiyomi.domain.discovery.SourceHomeChoice
import tachiyomi.domain.discovery.SourceHomePresentation
import tachiyomi.domain.discovery.homeItemKey
import tachiyomi.domain.discovery.homePresentation
import tachiyomi.domain.discovery.homeTitleVariantKey
import tachiyomi.domain.entries.anime.model.Anime

/** Featured covers represent works; the original episode feed remains untouched. */
internal object FeaturedHomeCards {
    fun items(entries: List<Anime>): List<Anime> {
        val works = linkedMapOf<String, Anime>()
        for (entry in entries) {
            val id = key(entry)
            val previous = works[id]
            works[id] = if (previous == null) SourceHomeMetadata.enrich(entry) else retainChoices(previous, entry)
        }
        // Feed keys can coincide for different complete labels. Merge only within a label and
        // restore declaration order across labels, including when several feeds share a work.
        val variants = works.values.groupBy { it.homeTitleVariantKey }
        if (variants.size == works.size) return works.values.toList()
        val merged = variants.values.flatMap { cards ->
            if (cards.size == 1) return@flatMap cards
            mergeHomeCards(
                cards,
                mergeSourceVariants = true,
                requireVerifiedIdentity = true,
                preserveTitleVariants = true,
            )
        }.associateBy(::key)
        return works.keys.mapNotNull(merged::get)
    }

    // The same anchor can arrive alone in one section and with concrete alternatives in another.
    // Keep the first card's artwork and episode, including when the later card names a new episode.
    private fun retainChoices(first: Anime, other: Anime): Anime {
        val incoming = other.homePresentation ?: return first
        if (incoming.choices.isEmpty() || incoming.identityConflict) return first
        val original = first.homePresentation ?: SourceHomePresentation()
        val conflict = original.catalogIds.any { (key, id) ->
            incoming.catalogIds[key]?.let { it != id } == true
        }
        if (original.identityConflict || conflict) return first
        val choices = original.choices.ifEmpty {
            listOf(SourceHomeChoice(first.id, first.source, first.title, original.episodeTarget, original.workUrl))
        }
        val additional = incoming.choices.filterNot { candidate ->
            candidate.animeId == other.id || choices.any { it.animeId == candidate.animeId }
        }
        if (additional.isEmpty()) return first
        val combined = original.copy(
            catalogIds = original.catalogIds + incoming.catalogIds,
            workUrl = original.workUrl ?: incoming.workUrl,
            choices = choices + additional,
        )
        return first.copy(memo = combined.attachTo(first.memo))
    }

    fun key(card: Anime): String {
        val variant = card.homeTitleVariantKey
        val work = if (card.url.isBlank()) card.homeItemKey else "${card.source}:${card.url.length}:${card.url}"
        return "$work:${variant.length}:$variant"
    }
}
