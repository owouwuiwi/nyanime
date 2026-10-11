package eu.kanade.presentation.discovery

import java.util.Locale

/** Keep short, distinct facts from the work. Long descriptions belong to the full-screen view. */
internal fun featuredCaption(
    year: Int? = null,
    badges: List<String> = emptyList(),
    genres: List<String> = emptyList(),
    details: List<String> = emptyList(),
): String = sequenceOf(
    badges.asSequence().take(1),
    sequenceOf(year?.takeIf { it > 0 }?.toString()).filterNotNull(),
    genres.asSequence(),
    badges.asSequence().drop(1),
    details.asSequence(),
).flatten()
    .map(String::trim)
    .filter { it.length in 1..36 && '\n' !in it }
    .distinctBy { it.lowercase(Locale.ROOT) }
    .take(3)
    .joinToString("  ·  ")
