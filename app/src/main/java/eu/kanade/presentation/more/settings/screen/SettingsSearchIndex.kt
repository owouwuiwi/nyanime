package eu.kanade.presentation.more.settings.screen

import java.text.Normalizer
import java.util.Locale

private val accents = Regex("[\u0300-\u036f]+")
private val separators = Regex("[\\s\\p{P}]+")

private fun normalizeSearch(value: String): String = Normalizer
    .normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
    .replace(accents, "")
    .replace(separators, " ")
    .trim()

/** Search plain labels only. The index never needs to hold preference values or their actions. */
internal class SettingsSearchIndex<T>(
    entries: List<T>,
    title: (T) -> String,
    details: (T) -> String,
    rowId: (T) -> String?,
) {
    constructor(entries: List<T>, title: (T) -> String, details: (T) -> String) :
        this(entries, title, details, { null })

    private class Entry<T>(val item: T, val title: String, val details: String, val rowId: String?)

    private val rows = entries.map {
        Entry(it, normalizeSearch(title(it)), normalizeSearch(details(it)), rowId(it))
    }

    fun search(query: String): List<T> {
        val needle = normalizeSearch(query)
        if (needle.isEmpty()) return emptyList()
        val terms = needle.split(' ').toSet()
        val targets = settingsIntentTargets(terms)
        val exact = mutableListOf<T>()
        val titles = mutableListOf<T>()
        val actions = mutableListOf<Entry<T>>()
        val related = mutableListOf<T>()
        for (row in rows) {
            when {
                row.title == needle -> exact.add(row.item)
                terms.all { it in row.title } -> titles.add(row.item)
                row.rowId != null && row.rowId in targets -> actions.add(row)
                terms.all { it in row.title || it in row.details } -> related.add(row.item)
            }
        }
        return exact + titles + actions.sortedBy { targets.indexOf(it.rowId.orEmpty()) }.map { it.item } + related
    }
}
