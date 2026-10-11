package eu.kanade.tachiyomi.ui.interests

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.discovery.HomeLayout
import eu.kanade.presentation.discovery.SourceHomeArtwork
import eu.kanade.presentation.motion.posterForeground
import eu.kanade.presentation.motion.posterOpen
import eu.kanade.presentation.motion.posterSource
import eu.kanade.presentation.motion.posterSourcePlaceholder
import eu.kanade.presentation.motion.rememberPosterSource
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.privacy.nsfwPrivacy
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.interests.HomeInterests
import eu.kanade.tachiyomi.data.interests.InterestKey
import eu.kanade.tachiyomi.data.interests.InterestKind
import eu.kanade.tachiyomi.data.interests.InterestMedia
import eu.kanade.tachiyomi.data.interests.Suggestion
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.launch

@Composable
internal fun <T> SuggestedTitles(
    media: InterestMedia,
    suggestions: List<Suggestion<T>>,
    manager: HomeInterests,
    refreshKey: Int,
    title: (T) -> String,
    cover: (T) -> Any,
    id: (T) -> String,
    onOpen: (T) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navigator = LocalNavigator.currentOrThrow
    var explanation by remember(media) { mutableStateOf<String?>(null) }
    if (suggestions.isEmpty()) return
    val why = stringResource(R.string.interests_explain)
    val settings = { navigator.push(HomeInterestsScreen(media)) }
    val shape = RoundedCornerShape(12.dp)
    Column {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp)
                .clickable(onClickLabel = stringResource(R.string.interests_edit)) { settings() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.interests_foryou),
                Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            IconButton(onClick = { settings() }) {
                Icon(Icons.Outlined.Tune, stringResource(R.string.interests_edit))
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(suggestions, key = { id(it.item) }) { suggestion ->
                val item = suggestion.item
                val artwork = cover(item)
                val poster = rememberPosterSource(artwork, shape)
                val open = posterOpen(poster, title(item)) { onOpen(item) }
                val explain = { explanation = id(item) }
                val label = interestLabel(suggestion.reason)
                Column(
                    Modifier.nsfwPrivacy(artwork).width(HomeLayout.currentPosterWidth())
                        .combinedClickable(
                            role = Role.Button,
                            onClick = open,
                            onLongClick = explain,
                            onLongClickLabel = why,
                        ),
                ) {
                    SourceHomeArtwork(
                        artwork,
                        Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(shape).posterSource(poster),
                        refreshKey = refreshKey,
                        allowDetailLookup = false,
                        initialPainter = posterSourcePlaceholder(poster),
                        onPainterReady = { poster.painter = it },
                    )
                    Text(
                        title(item),
                        Modifier.padding(top = 8.dp).posterForeground(poster),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        minLines = 2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable(onClickLabel = why, role = Role.Button, onClick = explain)
                            .posterForeground(poster),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Tune,
                            null,
                            Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            if (suggestion.reason.key.kind == InterestKind.SOURCE) {
                                stringResource(R.string.interests_from_source, label)
                            } else {
                                label
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    fun apply(change: () -> Deferred<Boolean>) {
        explanation = null
        val pending = change()
        scope.launch {
            val result = if (pending.await()) R.string.interests_saved else R.string.interests_save_error
            Toast.makeText(context, result, Toast.LENGTH_SHORT).show()
        }
    }
    val suggestion = suggestions.firstOrNull { id(it.item) == explanation }
    if (suggestion != null) {
        var selected by remember(explanation) { mutableStateOf<InterestKey?>(null) }
        val reason = suggestion.matches.firstOrNull { it.key == selected } ?: suggestion.reason
        InterestControls(
            interest = reason,
            title = why,
            related = suggestion.matches,
            onSelect = { selected = it.key },
            onChoice = { choice -> apply { manager.choose(reason.key, choice) } },
            onForget = { apply { manager.forget(reason.key) } },
            onDismiss = { explanation = null },
        )
    }
}
