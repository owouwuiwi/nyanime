package tachiyomi.data.discovery

import tachiyomi.domain.discovery.SourceHomeChoice
import tachiyomi.domain.discovery.SourceHomePresentation
import tachiyomi.domain.discovery.homeItemKey
import tachiyomi.domain.discovery.homePresentation
import tachiyomi.domain.discovery.homeTitleVariantKey
import tachiyomi.domain.entries.anime.model.Anime
import java.text.Normalizer
import java.util.Locale

/** Merge public cards, including cards already merged on an earlier catalogue page. */
fun mergeHomeCards(
    cards: List<Anime>,
    mergeSourceVariants: Boolean = false,
    requireVerifiedIdentity: Boolean = false,
    preserveTitleVariants: Boolean = false,
): List<Anime> {
    val groups = mutableListOf<MutableList<HomeCardIdentity>>()
    cards.distinctBy { it.homeItemKey }.forEach { anime ->
        val card = HomeCardIdentity(anime, preserveTitleVariants)
        val group = groups.firstOrNull { members ->
            members.first().titleVariant == card.titleVariant &&
                members.none { member ->
                    catalogueConflict(member, card) ||
                        (
                            member.sources.any { it in card.sources } &&
                                (!mergeSourceVariants || !verifiedIdentityMatch(member, card))
                            )
                } &&
                members.any { sameWork(it, card, mergeSourceVariants, requireVerifiedIdentity) }
        }
        if (group == null) groups.add(mutableListOf(card)) else group.add(card)
    }
    return groups.map { members ->
        val first = members.first().anime
        if (members.size == 1) return@map first
        val choices = members.flatMap { member ->
            member.presentation?.choices?.takeIf { it.isNotEmpty() }
                ?: listOf(
                    SourceHomeChoice(
                        member.anime.id,
                        member.anime.source,
                        member.anime.title,
                        member.presentation?.episodeTarget,
                        member.presentation?.workUrl,
                    ),
                )
        }
        val ids = members.flatMap { it.ids.entries }
            .associate { it.key to it.value }
        val years = members.mapNotNull { it.presentation?.releaseYear }.distinct()
        val aliases = members.flatMap { member -> listOf(member.anime.title) + member.presentation?.aliases.orEmpty() }
            .distinct()
        val presentation = (members.first().presentation ?: SourceHomePresentation()).copy(
            catalogIds = ids,
            aliases = aliases,
            releaseYear = years.singleOrNull(),
            choices = choices,
        )
        first.copy(memo = presentation.attachTo(first.memo))
    }
}

private class HomeCardIdentity(val anime: Anime, preserveTitleVariants: Boolean) {
    val presentation = anime.homePresentation
    val ids = presentation?.catalogIds.orEmpty()
    val titleVariant = if (preserveTitleVariants) anime.homeTitleVariantKey else null
    val sources = presentation?.choices.orEmpty().mapTo(hashSetOf(), SourceHomeChoice::sourceId)
        .ifEmpty { setOf(anime.source) }
    val workUrls = buildSet {
        presentation?.workUrl?.let(::add)
        for (choice in presentation?.choices.orEmpty()) choice.workUrl?.let(::add)
    }
    val normalizedTitles by lazy(LazyThreadSafetyMode.NONE) {
        (listOf(anime.title) + presentation?.aliases.orEmpty()).map(::normalTitle).filter(String::isNotEmpty).toSet()
    }
}

private fun sameWork(
    left: HomeCardIdentity,
    right: HomeCardIdentity,
    mergeSourceVariants: Boolean,
    requireVerifiedIdentity: Boolean,
): Boolean {
    if (left.anime.source == right.anime.source && !mergeSourceVariants) return false
    if (catalogueConflict(left, right)) return false
    if (left.ids.any { (kind, id) -> right.ids[kind] == id }) return true
    if (sameWorkAddress(left, right)) return true
    if (requireVerifiedIdentity) return false
    // Editions inside a provider need a verified common ID; title/year alone is insufficient.
    if (left.anime.source == right.anime.source) return false
    // Without catalogue IDs, require another independent signal; identical titles alone can name different works.
    val year = left.presentation?.releaseYear ?: return false
    if (year != right.presentation?.releaseYear) return false
    return left.normalizedTitles.any { it in right.normalizedTitles }
}

// Used only for pairs already checked for catalogue conflicts.
private fun verifiedIdentityMatch(left: HomeCardIdentity, right: HomeCardIdentity): Boolean =
    left.ids.any { (kind, id) -> right.ids[kind] == id } || sameWorkAddress(left, right)

private fun sameWorkAddress(left: HomeCardIdentity, right: HomeCardIdentity): Boolean =
    left.workUrls.any { it in right.workUrls }

private fun catalogueConflict(left: HomeCardIdentity, right: HomeCardIdentity): Boolean =
    left.presentation?.identityConflict == true || right.presentation?.identityConflict == true ||
        left.ids.any { (kind, id) -> right.ids[kind]?.let { it != id } == true }

private val marks = Regex("\\p{M}+")
private val translatedSuffix = Regex("(?:\\s*[(\\[]?(?:sub[ -]?ita|dub[ -]?ita|ita)[)\\]]?)+$")
private val punctuation = Regex("[^a-z0-9]+")
private val whitespace = Regex("\\s+")

private fun normalTitle(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKD)
    .replace(marks, "")
    .lowercase(Locale.ROOT)
    .replace(translatedSuffix, "")
    .replace(punctuation, " ")
    .trim()
    .replace(whitespace, " ")
