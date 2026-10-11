package eu.kanade.presentation.more.settings.screen.about

import java.net.URI

/** Keep a single copy of each original file. Compose only lays out the visible ranges. */
internal class LicenseText(
    val title: String,
    val content: String,
    val website: String? = null,
) {
    fun blocks(): List<LicenseBlock> = buildList {
        val links = WEB_LINK.findAll(content).mapNotNull { match ->
            val raw = match.value.trimEnd('.', ',', ';', ':', '!', '?', '}', ']')
            val unmatched = raw.count { it == ')' } - raw.count { it == '(' }
            val address = if (unmatched >
                0
            ) {
                raw.dropLast(minOf(unmatched, raw.takeLastWhile { it == ')' }.length))
            } else {
                raw
            }
            val url = licenseWebsite(address) ?: return@mapNotNull null
            LicenseLink(match.range.first, match.range.first + url.length, url)
        }.iterator()
        var link = links.nextOrNull()
        var start = 0
        while (start < content.length) {
            val end = nextBoundary(start)
            val visibleLinks = mutableListOf<LicenseLink>()
            while (true) {
                val current = link ?: break
                if (current.start >= end) break
                visibleLinks += current
                if (current.end > end) break
                link = links.nextOrNull()
            }
            add(LicenseBlock(this@LicenseText, start, end, visibleLinks))
            start = end
        }
    }

    private fun nextBoundary(start: Int): Int {
        val limit = minOf(start + MAX_CHARS, content.length)
        var lines = 0
        var lineEnd = start
        var wordEnd = start
        for (index in start until limit) {
            val char = content[index]
            if (char.isWhitespace()) wordEnd = index + 1
            if (char == '\n' || char == '\r' && content.getOrNull(index + 1) != '\n') {
                lineEnd = index + 1
                if (++lines >= MAX_LINES) return lineEnd
            }
        }
        if (limit == content.length) return limit
        val minimum = start + MAX_CHARS / 2
        if (lineEnd >= minimum) return lineEnd
        val end = if (wordEnd >= minimum) wordEnd else limit
        val previous = content[end - 1]
        return if (previous.isHighSurrogate() || previous == '\r' && content[end] == '\n') end - 1 else end
    }

    companion object {
        const val MAX_CHARS = 1_024
        const val MAX_LINES = 24
        private val WEB_LINK = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    }
}

private fun <T> Iterator<T>.nextOrNull() = if (hasNext()) next() else null

internal data class LicenseLink(val start: Int, val end: Int, val url: String)

internal class LicenseBlock(
    val file: LicenseText,
    val start: Int,
    val end: Int,
    val links: List<LicenseLink>,
) {
    fun text(): String = file.content.substring(start, end)

    /** Read a small overlap so both halves of a match are highlighted across a wrap. */
    fun highlights(query: String): List<IntRange> {
        if (query.isBlank()) return emptyList()
        val offset = (start - query.length + 1).coerceAtLeast(0)
        val window = file.content.substring(offset, minOf(end + query.length - 1, file.content.length))
        return buildList {
            var position = window.indexOf(query, ignoreCase = true)
            while (position >= 0) {
                val local = offset + position - start
                add(maxOf(0, local) until minOf(local + query.length, end - start))
                position = window.indexOf(query, position + query.length, ignoreCase = true)
            }
        }
    }
}

internal data class LicenseMatch(val block: Int, val offset: Int)

/** A delayed search must not undo a drag, fling, scrollbar jump or accessibility scroll. */
internal data class LicenseReadingPosition(val firstItem: Int, val scrollOffset: Int, val scrolling: Boolean) {
    fun stillAt(current: LicenseReadingPosition): Boolean = !scrolling && this == current
}

/**
 * LazyList offsets are relative to the item, whereas TextLayoutResult is relative to the text.
 * The first block in each file also has a variable-height heading above the text. Leave one line
 * of context when possible, but put the hit first if the keyboard leaves only one readable line.
 */
internal fun licenseMatchScrollOffset(
    itemHeight: Int,
    textHeight: Int,
    lineTop: Int,
    lineBottom: Int,
    viewportHeight: Int,
): Int {
    val heading = (itemHeight - textHeight).coerceAtLeast(0)
    val lineHeight = (lineBottom - lineTop).coerceAtLeast(1)
    val context = minOf(lineHeight, (viewportHeight - lineHeight).coerceAtLeast(0) / 3)
    return (heading + lineTop - context).coerceAtLeast(0)
}

/** One jump per matching block. Search the source, so a wrap at a block boundary never hides a match. */
internal fun List<LicenseBlock>.matchingLicenseBlocks(query: String): List<LicenseMatch> {
    if (query.isBlank()) return emptyList()
    val hits = mutableListOf<LicenseMatch>()
    var previous: LicenseText? = null
    var next = -1
    forEachIndexed { index, block ->
        if (block.file !== previous || next != -1 && next < block.start) {
            previous = block.file
            next = block.file.content.indexOf(query, block.start, ignoreCase = true)
        }
        if (next in block.start until block.end) hits += LicenseMatch(index, next)
    }
    return hits
}

internal fun licenseWebsite(value: String?): String? {
    val address = value?.trim()?.takeIf(String::isNotEmpty) ?: return null
    val uri = try {
        URI(address)
    } catch (_: java.net.URISyntaxException) {
        return null
    }
    return address.takeIf {
        (uri.scheme.equals("https", true) || uri.scheme.equals("http", true)) &&
            !uri.host.isNullOrBlank() &&
            uri.userInfo == null
    }
}
