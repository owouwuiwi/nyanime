// Modified for Nyanime.
package eu.kanade.tachiyomi.source

import kotlin.coroutines.cancellation.CancellationException

/** Optional extension data may be absent or implemented against a different host version. */
internal inline fun <T> sourceValueOrNull(read: () -> T): T? = try {
    read()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
} catch (_: LinkageError) {
    null
} catch (_: NotImplementedError) {
    null
}

internal fun Any.sourceDisplayName(name: String, language: String, enabledLanguages: Set<String>): String {
    val active = enabledLanguages.filterNot { it == "all" || it == "other" }
    if (active.singleOrNull() == language && name.isNotBlank()) return name

    // Respect an extension's own display format, never the default class-name@hash.
    val custom = sourceValueOrNull {
        if (javaClass.getMethod("toString").declaringClass == Any::class.java) null else toString().trim()
    }
    if (!custom.isNullOrBlank() && !custom.startsWith("${javaClass.name}@")) return custom
    return if (language.isBlank() ||
        language == "all" ||
        language == "other"
    ) {
        name
    } else {
        "$name (${language.uppercase()})"
    }
}
