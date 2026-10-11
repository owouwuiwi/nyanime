package eu.kanade.presentation.discovery

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.domain.discovery.SourceHomeGroup

import it.lorelore.nyanime.presentation.main.HomeCategory

object HomeCategories {
    fun choices(homes: List<SourceHomeGroup>, savedOrder: String, nativeFallback: Boolean = false): List<HomeCategory> {
        val defaults = (if (!nativeFallback) emptyList() else listOf(HomeCategory(null, "Anime"))) +
            homes.sortedWith(compareByDescending<SourceHomeGroup> { it.primary }.thenBy { it.title })
                .map { HomeCategory(it.id, it.title) }
        val positions = decodeOrder(savedOrder).withIndex().associate { it.value to it.index }
        return defaults.sortedWith(compareBy<HomeCategory> { positions[it.orderKey] ?: Int.MAX_VALUE })
    }

    fun moveFirst(savedOrder: String, category: HomeCategory): String {
        val order = decodeOrder(savedOrder).filterNot { it == category.orderKey }
        return Json.encodeToString(listOf(category.orderKey) + order)
    }

    fun next(current: String?, choices: List<HomeCategory>): String? {
        if (choices.isEmpty()) return current
        val index = choices.indexOfFirst { it.id == current }
        return choices[(index + 1) % choices.size].id
    }

    private fun decodeOrder(value: String): List<String> = runCatching {
        Json.decodeFromString<List<String>>(value).distinct()
    }.getOrDefault(emptyList())
}
