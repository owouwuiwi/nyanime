package eu.kanade.tachiyomi.ui.player.utils

import okhttp3.Headers
import java.util.Locale

// Some external players match the header name verbatim.
internal fun Headers.externalHeaderPairs(): List<Pair<String, String>> = map { (name, value) ->
    val canonicalName = name.split('-').joinToString("-") { part ->
        part.lowercase(Locale.ROOT).replaceFirstChar { it.uppercaseChar() }
    }
    canonicalName to value
}
