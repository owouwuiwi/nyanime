// Modified for Nyanime.
package eu.kanade.presentation.entries.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.R
import it.lorelore.nyanime.sources.EntryContentStatus
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.SECONDARY_ALPHA
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun ItemHeader(
    enabled: Boolean,
    itemCount: Int,
    status: EntryContentStatus,
    hasContent: Boolean,
    missingItemsCount: Int,
    onClick: () -> Unit,
    onRetry: () -> Unit,
    isManga: Boolean,
    modifier: Modifier = Modifier,
    fetchType: FetchType = FetchType.Episodes,
    film: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
    ) {
        Text(
            text = when {
                film && itemCount <= 1 -> androidx.compose.ui.res.stringResource(R.string.entry_content_film)
                itemCount == 0 -> when {
                    isManga -> stringResource(MR.strings.chapters)
                    fetchType == FetchType.Seasons -> androidx.compose.ui.res.stringResource(R.string.entry_content_seasons)
                    else -> stringResource(AYMR.strings.episodes)
                }
                else -> {
                    val pluralCount = if (isManga) {
                        MR.plurals.manga_num_chapters
                    } else {
                        when (fetchType) {
                            FetchType.Seasons -> AYMR.plurals.anime_num_seasons
                            FetchType.Episodes -> AYMR.plurals.anime_num_episodes
                        }
                    }
                    pluralStringResource(pluralCount, count = itemCount, itemCount)
                }
            },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxWidth().clickable(enabled = enabled && hasContent, onClick = onClick),
        )

        if (itemCount == 0) {
            val loading = !hasContent && (status == EntryContentStatus.Loading || status == EntryContentStatus.Ready)
            val message = when {
                hasContent -> R.string.entry_content_filtered
                loading -> R.string.entry_content_loading
                status == EntryContentStatus.Offline -> R.string.entry_content_offline
                status == EntryContentStatus.Failed -> R.string.entry_content_failed
                else -> R.string.entry_content_empty
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            androidx.compose.ui.res.stringResource(message),
                            modifier = Modifier.padding(vertical = 4.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!loading) {
                        TextButton(enabled = enabled, onClick = if (hasContent) onClick else onRetry) {
                            Text(stringResource(if (hasContent) MR.strings.action_filter else MR.strings.action_retry))
                        }
                    }
                }
            }
        } else {
            MissingItemsWarning(missingItemsCount)
        }
    }
}

@Composable
private fun MissingItemsWarning(count: Int) {
    if (count == 0) {
        return
    }

    Text(
        text = pluralStringResource(AYMR.plurals.missing_items, count = count, count),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error.copy(alpha = SECONDARY_ALPHA),
    )
}
