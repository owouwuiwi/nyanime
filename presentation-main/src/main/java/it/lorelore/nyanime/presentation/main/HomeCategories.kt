package it.lorelore.nyanime.presentation.main

data class HomeCategory(val id: String?, val title: String) {
    val orderKey: String get() = id?.let { "source:$it" } ?: "default"
}

/** Fills the first row before the second; extra categories remain available on further pages. */
fun categoryPages(widths: List<Float>, availableWidth: Float, gap: Float): List<List<List<Int>>> {
    if (widths.isEmpty()) return emptyList()
    val limit = availableWidth.coerceAtLeast(1f)
    val safeWidths = widths.map { it.coerceAtMost(limit) }
    val pages = mutableListOf<List<List<Int>>>()
    var next = 0
    while (next < widths.size) {
        val rows = mutableListOf<List<Int>>()
        repeat(2) {
            if (next >= widths.size) return@repeat
            val row = mutableListOf<Int>()
            var used = 0f
            while (next < widths.size) {
                val itemWidth = safeWidths[next]
                val required = itemWidth + if (row.isEmpty()) 0f else gap
                if (row.isNotEmpty() && used + required > limit) break
                row += next++
                used += required
            }
            rows += row
        }
        pages += rows
    }
    return pages
}
