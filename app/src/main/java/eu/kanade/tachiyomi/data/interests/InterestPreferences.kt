package eu.kanade.tachiyomi.data.interests

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
internal enum class InterestKind { GENRE, SOURCE }

@Serializable
internal enum class InterestChoice { AUTO, MORE, LESS, EXCLUDE }

@Serializable
internal data class InterestKey(
    val media: InterestMedia,
    val kind: InterestKind,
    val value: String,
) {
    companion object {
        fun source(media: InterestMedia, sourceId: Long) = InterestKey(media, InterestKind.SOURCE, sourceId.toString())

        private val placeholders = setOf("n/a", "null", "undefined", "unknown")

        fun genre(media: InterestMedia, genre: String): InterestKey? {
            val label = genre.trim().takeIf { it.length in 1..64 && it.none(Char::isISOControl) } ?: return null
            val normalized = label.lowercase(Locale.ROOT)
            if (normalized in placeholders || "://" in label || label.none(Char::isLetter)) return null
            return InterestKey(media, InterestKind.GENRE, normalized)
        }
    }
}

@Serializable
internal data class InterestRule(
    val key: InterestKey,
    val choice: InterestChoice,
    val after: Long = 0L,
)

/** Only deliberate choices and reset boundaries are durable. No titles, URLs or history copies. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class InterestPreferences(
    // Older v1 files omitted this flag. Neither saved rules nor a reset timestamp imply an opt-in.
    @EncodeDefault
    val enabled: Boolean = false,
    val after: Long = 0L,
    val rules: List<InterestRule> = emptyList(),
) {
    fun choose(key: InterestKey, choice: InterestChoice): InterestPreferences {
        val existing = rules.firstOrNull { it.key == key }
        val remaining = rules.filterNot { it.key == key }
        val updated = if (choice == InterestChoice.AUTO && (existing?.after ?: 0L) == 0L) {
            remaining
        } else {
            remaining + InterestRule(key, choice, existing?.after ?: 0L)
        }
        return copy(rules = updated)
    }

    /** Forget existing evidence for this topic. A new interaction can make it relevant again. */
    fun forget(key: InterestKey, now: Long) = copy(
        rules = rules.filterNot { it.key == key } + InterestRule(key, InterestChoice.AUTO, after = now),
    )

    fun clear(now: Long) = InterestPreferences(enabled = enabled, after = now)

    /** Never import activity from a period during which learning was turned off. */
    fun setEnabled(value: Boolean, now: Long): InterestPreferences = when {
        value == enabled -> this
        value -> copy(enabled = true, after = now, rules = rules.filterNot { it.choice == InterestChoice.AUTO })
        else -> copy(enabled = false)
    }
}
