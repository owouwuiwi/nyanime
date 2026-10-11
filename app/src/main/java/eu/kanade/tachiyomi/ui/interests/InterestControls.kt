package eu.kanade.tachiyomi.ui.interests

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.interests.Interest
import eu.kanade.tachiyomi.data.interests.InterestChoice
import eu.kanade.tachiyomi.data.interests.InterestKind
import eu.kanade.tachiyomi.data.interests.InterestMedia
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

internal fun InterestChoice.label() = when (this) {
    InterestChoice.AUTO -> R.string.interests_choice_auto
    InterestChoice.MORE -> R.string.interests_choice_more
    InterestChoice.LESS -> R.string.interests_choice_less
    InterestChoice.EXCLUDE -> R.string.interests_choice_exclude
}

@Composable
internal fun interestLabel(interest: Interest): String {
    val key = interest.key
    if (key.kind == InterestKind.GENRE) return interest.label.replaceFirstChar { it.titlecase() }
    val fallback = stringResource(R.string.interests_source_label)
    return remember(interest, fallback) {
        val id = key.value.toLongOrNull() ?: return@remember fallback
        try {
            val name = when (key.media) {
                InterestMedia.VIDEO -> Injekt.get<AnimeSourceManager>().get(id)?.name
                InterestMedia.MANGA -> Injekt.get<MangaSourceManager>().get(id)?.name
            }
            name?.takeIf(String::isNotBlank) ?: fallback
        } catch (_: RuntimeException) {
            fallback
        } catch (_: LinkageError) {
            fallback
        }
    }
}

@Composable
internal fun interestEvidence(interest: Interest): String {
    if (interest.works == 0) {
        return stringResource(
            if (interest.choice == InterestChoice.AUTO) R.string.interests_first_choice else R.string.interests_manual,
        )
    }
    val counts = when (interest.key.media) {
        InterestMedia.VIDEO -> R.string.interests_counts_video
        InterestMedia.MANGA -> R.string.interests_counts_manga
    }
    return stringResource(counts, interest.favorites, interest.engaged)
}

@Composable
internal fun InterestControls(
    interest: Interest,
    onChoice: (InterestChoice) -> Unit,
    onForget: () -> Unit,
    onDismiss: () -> Unit,
    title: String? = null,
    related: List<Interest> = emptyList(),
    onSelect: ((Interest) -> Unit)? = null,
) {
    val label = interestLabel(interest)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title ?: label) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (onSelect != null && related.size > 1) {
                    InterestChips(related, interest, onSelect)
                }
                if (title != null) {
                    val reason = if (interest.key.kind == InterestKind.GENRE) {
                        R.string.interests_why_genre
                    } else {
                        R.string.interests_why_source
                    }
                    Text(stringResource(reason, label), style = MaterialTheme.typography.titleMedium)
                }
                Text(interestEvidence(interest), Modifier.padding(bottom = 6.dp))
                Column(Modifier.selectableGroup()) {
                    for (choice in InterestChoice.entries) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(interest.choice == choice, role = Role.RadioButton) {
                                    onChoice(choice)
                                }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = interest.choice == choice, onClick = null)
                            Text(stringResource(choice.label()), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                if (interest.works > 0 || interest.choice != InterestChoice.AUTO) {
                    TextButton(onClick = onForget) { Text(stringResource(R.string.interests_forget_one)) }
                }
                if (title != null) {
                    Text(stringResource(R.string.interests_forget_one_note), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.interests_close)) }
        },
    )
}

@Composable
internal fun InterestChips(
    options: List<Interest>,
    selected: Interest?,
    onSelect: (Interest) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (interest in options) {
            val label = interestLabel(interest)
            val text = if (interest.key.kind == InterestKind.SOURCE) {
                stringResource(R.string.interests_from_source, label)
            } else {
                label
            }
            FilterChip(
                selected = if (selected ==
                    null
                ) {
                    interest.choice != InterestChoice.AUTO
                } else {
                    selected.key == interest.key
                },
                onClick = { onSelect(interest) },
                label = {
                    Text(
                        if (selected == null && interest.choice != InterestChoice.AUTO) {
                            text + " · " + stringResource(interest.choice.label())
                        } else {
                            text
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}
