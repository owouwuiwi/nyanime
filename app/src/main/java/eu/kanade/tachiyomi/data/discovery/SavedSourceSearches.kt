package eu.kanade.tachiyomi.data.discovery

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.data.discovery.SavedSourceFilter.Kind
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.Preference

@Serializable
internal data class SavedSourceSearch(
    val name: String,
    val query: String?,
    val exact: Boolean,
    val filters: List<SavedSourceFilter>,
)

internal class SavedSourceSearches(private val preference: Preference<String>) {
    val changes = preference.changes().map(::decode)

    fun save(search: SavedSourceSearch) {
        val name = search.name.trim()
        if (name.isEmpty()) return
        edit { listOf(search.copy(name = name)) + it.filterNot { entry -> entry.name.equals(name, true) } }
    }

    fun remove(search: SavedSourceSearch) = edit { it.filterNot { entry -> entry.name == search.name } }

    private fun edit(update: (List<SavedSourceSearch>) -> List<SavedSourceSearch>) = synchronized(lock) {
        preference.set(json.encodeToString(update(decode(preference.get()))))
    }

    private fun decode(raw: String) = runCatching { json.decodeFromString<List<SavedSourceSearch>>(raw) }
        .getOrDefault(emptyList())

    private companion object {
        val lock = Any()
        val json = Json { ignoreUnknownKeys = true }
    }
}

@Serializable
internal data class SavedSourceFilter(
    val name: String,
    val kind: Kind,
    val state: String? = null,
    val options: List<String> = emptyList(),
    val children: List<SavedSourceFilter> = emptyList(),
) {
    enum class Kind { Text, CheckBox, TriState, Select, Sort, Group }

    fun definition(): SavedSourceFilter = copy(state = null, children = children.map { it.definition() })
}

internal fun AnimeFilterList.snapshotForSearch() = mapNotNull(AnimeFilter<*>::savedState)
internal fun FilterList.snapshotForSearch() = mapNotNull(Filter<*>::savedState)

internal fun AnimeFilterList.restoreSearch(saved: List<SavedSourceFilter>): Boolean =
    canRestore(snapshotForSearch(), saved) && runCatching {
        filter { it.savedState() != null }.zip(saved).forEach { (filter, state) -> filter.restore(state) }
    }.isSuccess

internal fun FilterList.restoreSearch(saved: List<SavedSourceFilter>): Boolean =
    canRestore(snapshotForSearch(), saved) && runCatching {
        filter { it.savedState() != null }.zip(saved).forEach { (filter, state) -> filter.restore(state) }
    }.isSuccess

private fun canRestore(current: List<SavedSourceFilter>, saved: List<SavedSourceFilter>) =
    current.map { it.definition() } == saved.map { it.definition() } && runCatching {
        saved.forEach { it.validate() }
    }.isSuccess

private fun SavedSourceFilter.validate() {
    when (kind) {
        Kind.Text -> requireNotNull(state)
        Kind.CheckBox -> requireNotNull(state).toBooleanStrict()
        Kind.TriState -> index(0..2)
        Kind.Select -> index(options.indices)
        Kind.Sort -> sort(options.indices)
        Kind.Group -> children.forEach { it.validate() }
    }
}

private fun AnimeFilter<*>.savedState(): SavedSourceFilter? = when (this) {
    is AnimeFilter.Header, is AnimeFilter.Separator -> null
    is AnimeFilter.Text -> SavedSourceFilter(name, Kind.Text, state)
    is AnimeFilter.CheckBox -> SavedSourceFilter(name, Kind.CheckBox, state.toString())
    is AnimeFilter.TriState -> SavedSourceFilter(name, Kind.TriState, state.toString())
    is AnimeFilter.Select<*> -> SavedSourceFilter(name, Kind.Select, state.toString(), values.map { it.toString() })
    is AnimeFilter.Sort -> SavedSourceFilter(name, Kind.Sort, state?.let { "${it.index}:${it.ascending}" }, values.toList())
    is AnimeFilter.Group<*> -> SavedSourceFilter(
        name = name,
        kind = Kind.Group,
        children = state.filterIsInstance<AnimeFilter<*>>().mapNotNull { it.savedState() },
    )
}

private fun Filter<*>.savedState(): SavedSourceFilter? = when (this) {
    is Filter.Header, is Filter.Separator -> null
    is Filter.Text -> SavedSourceFilter(name, Kind.Text, state)
    is Filter.CheckBox -> SavedSourceFilter(name, Kind.CheckBox, state.toString())
    is Filter.TriState -> SavedSourceFilter(name, Kind.TriState, state.toString())
    is Filter.Select<*> -> SavedSourceFilter(name, Kind.Select, state.toString(), values.map { it.toString() })
    is Filter.Sort -> SavedSourceFilter(name, Kind.Sort, state?.let { "${it.index}:${it.ascending}" }, values.toList())
    is Filter.Group<*> -> SavedSourceFilter(
        name = name,
        kind = Kind.Group,
        children = state.filterIsInstance<Filter<*>>().mapNotNull { it.savedState() },
    )
}

private fun AnimeFilter<*>.restore(saved: SavedSourceFilter) {
    when (this) {
        is AnimeFilter.Header, is AnimeFilter.Separator -> Unit
        is AnimeFilter.Text -> state = requireNotNull(saved.state)
        is AnimeFilter.CheckBox -> state = requireNotNull(saved.state).toBooleanStrict()
        is AnimeFilter.TriState -> state = saved.index(0..2)
        is AnimeFilter.Select<*> -> state = saved.index(values.indices)
        is AnimeFilter.Sort -> state = saved.sort(values.indices)?.let { AnimeFilter.Sort.Selection(it.first, it.second) }
        is AnimeFilter.Group<*> -> state.filterIsInstance<AnimeFilter<*>>().filter { it.savedState() != null }
            .zip(saved.children).forEach { (item, value) -> item.restore(value) }
    }
}

private fun Filter<*>.restore(saved: SavedSourceFilter) {
    when (this) {
        is Filter.Header, is Filter.Separator -> Unit
        is Filter.Text -> state = requireNotNull(saved.state)
        is Filter.CheckBox -> state = requireNotNull(saved.state).toBooleanStrict()
        is Filter.TriState -> state = saved.index(0..2)
        is Filter.Select<*> -> state = saved.index(values.indices)
        is Filter.Sort -> state = saved.sort(values.indices)?.let { Filter.Sort.Selection(it.first, it.second) }
        is Filter.Group<*> -> state.filterIsInstance<Filter<*>>().filter { it.savedState() != null }
            .zip(saved.children).forEach { (item, value) -> item.restore(value) }
    }
}

private fun SavedSourceFilter.index(indices: IntRange) = requireNotNull(state?.toIntOrNull()).also { require(it in indices) }

private fun SavedSourceFilter.sort(indices: IntRange): Pair<Int, Boolean>? = state?.let {
    val index = it.substringBefore(':').toInt().also { selection -> require(selection in indices) }
    index to it.substringAfter(':').toBooleanStrict()
}
