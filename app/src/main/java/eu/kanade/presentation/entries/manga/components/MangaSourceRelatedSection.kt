package eu.kanade.presentation.entries.manga.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.entries.components.ItemCover
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreenModel
import tachiyomi.domain.entries.manga.model.Manga

@Composable
internal fun MangaSourceRelatedSection(
    state: MangaScreenModel.State.Success,
    onLoad: () -> Unit,
    onOpen: (Manga) -> Unit,
    onSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!state.canFetchSourceRelatedManga) return
    var expanded by rememberSaveable(state.manga.id) { mutableStateOf(false) }
    val related = state.sourceRelatedManga
    LaunchedEffect(expanded, related, state.isLoadingSourceRelatedManga, state.sourceRelatedMangaFailed) {
        if (expanded && related == null && !state.isLoadingSourceRelatedManga && !state.sourceRelatedMangaFailed) {
            onLoad()
        }
    }
    Column(modifier) {
        TextButton(onClick = { expanded = !expanded }) {
            Text(stringResource(if (expanded) R.string.entry_related_manga_hide else R.string.entry_related_manga))
        }
        if (!expanded) return@Column
        when {
            state.sourceRelatedMangaFailed -> TextButton(onClick = onLoad) {
                Text(stringResource(R.string.entry_related_manga_retry))
            }
            state.isLoadingSourceRelatedManga || related == null -> Text(
                stringResource(R.string.entry_related_manga_loading),
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            related.isEmpty() -> Text(
                stringResource(R.string.entry_related_manga_empty),
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            else -> LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                items(related, key = { "${it.source}:${it.url}" }) { manga ->
                    Column(
                        modifier = Modifier.width(RelatedEntryWidth).combinedClickable(
                            role = Role.Button,
                            onClick = { onOpen(manga) },
                            onLongClick = { onSearch(manga.title) },
                        ),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ItemCover.Book(manga)
                        Text(
                            manga.title,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.heightIn(min = 40.dp),
                        )
                    }
                }
            }
        }
    }
}

private val RelatedEntryWidth = 104.dp
