package eu.kanade.tachiyomi.ui.interests

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.Screen
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.interests.HomeInterests
import eu.kanade.tachiyomi.data.interests.Interest
import eu.kanade.tachiyomi.data.interests.InterestChoice
import eu.kanade.tachiyomi.data.interests.InterestKey
import eu.kanade.tachiyomi.data.interests.InterestKind
import eu.kanade.tachiyomi.data.interests.InterestMedia
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.launch
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.roundToInt

internal class HomeInterestsScreen(private val initialMedia: InterestMedia = InterestMedia.VIDEO) : Screen {
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val interests = remember { Injekt.get<HomeInterests>() }
        val state by interests.state.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()
        val snackbar = remember { SnackbarHostState() }
        val context = LocalContext.current
        var media by rememberSaveable { mutableStateOf(initialMedia) }
        var selected by remember(state.private) { mutableStateOf<InterestKey?>(null) }
        var confirmClear by remember { mutableStateOf(false) }
        var query by remember(media, state.private, state.after) { mutableStateOf("") }

        fun write(confirmation: Int? = null, change: () -> Deferred<Boolean>) {
            selected = null
            val pending = change()
            scope.launch {
                val message = if (pending.await()) confirmation else R.string.interests_save_error
                if (message != null) {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(context.getString(message))
                }
            }
        }

        val topics = remember(state.profile, media) {
            state.profile.topics.values.filter { it.key.media == media }
                .sortedWith(compareByDescending<Interest> { it.strength }.thenBy { it.label })
        }
        val filter = query.trim()
        val filtered = if (filter.isEmpty()) {
            topics
        } else {
            topics.filter { interestLabel(it).contains(filter, ignoreCase = true) }
        }
        val status = when {
            state.unavailable -> R.string.interests_error
            !state.enabled -> R.string.interests_off
            state.private -> R.string.interests_private
            else -> R.string.interests_explanation
        }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.interests_title)) },
                    navigationIcon = {
                        IconButton({ navigator.pop() }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.interests_back))
                        }
                    },
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 64.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item("state") {
                    val available = !state.loading && !state.unavailable
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .toggleable(
                                value = state.enabled,
                                enabled = available,
                                role = Role.Switch,
                                onValueChange = { write { interests.setEnabled(it) } },
                            ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.interests_toggle),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Switch(
                            checked = state.enabled,
                            onCheckedChange = null,
                            enabled = available,
                        )
                    }
                    if (!state.loading) {
                        Text(
                            stringResource(status),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (state.loading) {
                    item("loading") { CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp)) }
                } else if (state.personalized) {
                    item("media") {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (type in InterestMedia.entries) {
                                val name = if (type ==
                                    InterestMedia.VIDEO
                                ) {
                                    R.string.interests_videos
                                } else {
                                    R.string.interests_reading
                                }
                                FilterChip(selected = media == type, onClick = {
                                    media = type
                                }, label = { Text(stringResource(name)) })
                            }
                        }
                    }
                    if (topics.size > 10 || query.isNotEmpty()) {
                        item("filter") {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it.take(64) },
                                label = { Text(stringResource(R.string.interests_search)) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                        }
                    }
                    if (topics.isEmpty()) {
                        item("empty") { Text(stringResource(R.string.interests_empty)) }
                    } else {
                        if (filtered.isEmpty()) item("none") { Text(stringResource(R.string.interests_no_matches)) }
                        for (type in InterestKind.entries) {
                            val group = filtered.filter { it.key.kind == type }
                            if (group.isEmpty()) continue
                            item(type.name) {
                                val heading = if (type ==
                                    InterestKind.GENRE
                                ) {
                                    R.string.interests_genres
                                } else {
                                    R.string.interests_sources
                                }
                                Text(
                                    stringResource(heading),
                                    Modifier.padding(top = 8.dp).semantics { heading() },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            val maximum = topics.asSequence().filter { it.key.kind == type }
                                .maxOf { it.strength }.coerceAtLeast(.01)
                            items(group, key = { "${it.key.media}:${it.key.kind}:${it.key.value}" }) { topic ->
                                InterestRow(topic, maximum) { selected = topic.key }
                            }
                        }
                    }
                }
                item("reset") {
                    TextButton(onClick = { confirmClear = true }, enabled = !state.loading) {
                        Icon(Icons.Outlined.DeleteOutline, null)
                        Text(stringResource(R.string.interests_clear), Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
        selected?.let { state.profile.topics[it] }?.let { topic ->
            InterestControls(
                interest = topic,
                onChoice = { choice -> write(R.string.interests_saved) { interests.choose(topic.key, choice) } },
                onForget = { write(R.string.interests_saved) { interests.forget(topic.key) } },
                onDismiss = { selected = null },
            )
        }
        if (confirmClear) {
            AlertDialog(
                onDismissRequest = { confirmClear = false },
                title = { Text(stringResource(R.string.interests_clear_title)) },
                text = { Text(stringResource(R.string.interests_clear_message)) },
                confirmButton = {
                    TextButton({
                        confirmClear = false
                        write(R.string.interests_cleared) { interests.clear() }
                    }) { Text(stringResource(R.string.interests_reset)) }
                },
                dismissButton = {
                    TextButton({ confirmClear = false }) { Text(stringResource(R.string.interests_cancel)) }
                },
            )
        }
    }
}

@Composable
private fun InterestRow(topic: Interest, maximum: Double, onClick: () -> Unit) {
    val fraction = (topic.strength / maximum).toFloat().coerceIn(0f, 1f)
    val weight = stringResource(R.string.interests_confidence, (fraction * 100).roundToInt())
    Column(
        Modifier.fillMaxWidth().semantics { stateDescription = weight }
            .clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(interestLabel(topic), style = MaterialTheme.typography.titleMedium)
                Text(
                    interestEvidence(topic),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (topic.choice != InterestChoice.AUTO) {
                    Text(
                        stringResource(topic.choice.label()),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Icon(Icons.Outlined.Tune, stringResource(R.string.interests_edit), Modifier.size(20.dp))
        }
        Box(
            Modifier.fillMaxWidth().height(
                4.dp,
            ).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape),
        ) {
            Box(
                Modifier.fillMaxWidth(fraction)
                    .height(4.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
            )
        }
    }
}
