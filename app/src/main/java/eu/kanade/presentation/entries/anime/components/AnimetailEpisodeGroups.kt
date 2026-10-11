package eu.kanade.presentation.entries.anime.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.entries.anime.EpisodeList
import tachiyomi.domain.items.episode.model.EpisodeGroup
import tachiyomi.domain.items.episode.model.group

internal class AnimetailEpisodeGroups(
    val choices: List<EpisodeGroup?>,
    val selectedId: String?,
    val episodes: List<EpisodeList.Item>,
    val select: (String?) -> Unit,
)

@Composable
internal fun rememberAnimetailEpisodeGroups(
    animeId: Long,
    episodes: List<EpisodeList.Item>,
): AnimetailEpisodeGroups? {
    val groups = remember(episodes) { episodes.groupBy { it.episode.group?.id.orEmpty() } }
    if (groups.size < 2) return null
    val choices = remember(groups) {
        groups.values.map { it.first().episode.group }.sortedBy { it?.order ?: Int.MAX_VALUE }
    }
    var storedId by rememberSaveable(animeId) { mutableStateOf<String?>(null) }
    val selectedId = storedId?.takeIf(groups::containsKey)
    val visible = selectedId?.let(groups::getValue) ?: episodes
    return AnimetailEpisodeGroups(choices, selectedId, visible) { storedId = it }
}

@Composable
internal fun AnimetailEpisodeGroupFilter(
    groups: AnimetailEpisodeGroups,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        item {
            FilterChip(
                selected = groups.selectedId == null,
                enabled = enabled,
                onClick = { groups.select(null) },
                label = { Text(stringResource(R.string.entry_all_episode_groups)) },
            )
        }
        items(groups.choices, key = { "group:${it?.id.orEmpty()}" }) { group ->
            val id = group?.id.orEmpty()
            FilterChip(
                selected = id == groups.selectedId,
                enabled = enabled,
                onClick = { groups.select(id) },
                label = { Text(group?.title ?: stringResource(R.string.episode_section_other)) },
            )
        }
    }
}
