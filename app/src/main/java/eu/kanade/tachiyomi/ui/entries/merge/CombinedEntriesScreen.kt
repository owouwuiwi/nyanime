package eu.kanade.tachiyomi.ui.entries.merge

import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import aniyomi.core.common.torrent.TorrentPreferences
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.Screen
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.torrent.service.TorrentServerService
import eu.kanade.tachiyomi.source.anime.isSourceForTorrents
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.merge.model.EntryMerge
import tachiyomi.domain.entries.merge.model.MergeEntryRef
import tachiyomi.domain.entries.merge.model.MergeMedia
import tachiyomi.domain.entries.merge.repository.EntryMergeRepository
import tachiyomi.domain.items.chapter.interactor.GetChapter
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import androidx.compose.ui.res.stringResource as androidStringResource

data class CombinedEntriesScreen(
    private val media: MergeMedia,
    private val sourceId: Long,
    private val url: String,
) : Screen {
    @Composable
    override fun Content() = CombinedEntriesContent(media, sourceId, url)
}

internal fun EntryMerge.toGroupScreen() = CombinedEntriesScreen(media, metadata.sourceId, metadata.url)

@Composable
private fun CombinedEntriesContent(media: MergeMedia, sourceId: Long, url: String) {
    val context = LocalContext.current
    val navigator = LocalNavigator.currentOrThrow
    val seed = remember(sourceId, url) { MergeEntryRef(sourceId, url) }
    val repository = Injekt.get<EntryMergeRepository>()
    val scope = rememberCoroutineScope()
    val updates = remember(repository) {
        repository.observeAll().map { Result.success(it) }.catch { emit(Result.failure(it)) }
    }
    val state by updates.collectAsStateWithLifecycle(initialValue = null)
    var editing by rememberSaveable { mutableStateOf(false) }
    var selectedGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmUnlink by rememberSaveable { mutableStateOf(false) }
    val groups = state?.getOrNull()
    val group = groups?.firstOrNull { it.media == media && (it.id == selectedGroupId || seed in it.members) }
    val inEditor = group == null || editing

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        androidStringResource(
                            if (inEditor) R.string.entry_merge_edit else R.string.entry_merge_title,
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { if (editing) editing = false else navigator.pop() }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(MR.strings.action_cancel))
                    }
                },
                actions = {
                    if (group != null && !inEditor) {
                        IconButton(onClick = { editing = true }) {
                            Icon(Icons.Outlined.Edit, androidStringResource(R.string.entry_merge_edit))
                        }
                        IconButton(onClick = { confirmUnlink = true }) {
                            Icon(Icons.Outlined.Delete, androidStringResource(R.string.entry_merge_unlink))
                        }
                    }
                },
            )
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when {
            state == null -> LoadingScreen(modifier)

            groups == null -> EmptyScreen(MR.strings.unknown_error, modifier)

            inEditor -> EntryMergeEditor(
                media = media,
                seed = seed,
                current = group,
                unavailable = groups
                    .filter { it.media == media && it.id != group?.id }
                    .flatMapTo(hashSetOf()) { it.members },
                onSave = { draft ->
                    scope.launch {
                        try {
                            if (repository.save(draft)) {
                                selectedGroupId = draft.id
                                editing = false
                            } else {
                                context.toast(context.getString(R.string.entry_merge_conflict))
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            context.toast(MR.strings.unknown_error)
                        }
                    }
                },
                modifier = modifier,
            )

            else -> CombinedEntryParts(
                group = checkNotNull(group),
                openMember = { owner ->
                    navigator.push(
                        when (media) {
                            MergeMedia.Anime -> AnimeScreen(owner)
                            MergeMedia.Manga -> MangaScreen(owner)
                        },
                    )
                },
                openPart = { reference, owner, part ->
                    scope.launch { open(context, media, reference, owner, part) }
                },
                modifier = modifier,
            )
        }
    }

    if (confirmUnlink && group != null) {
        AlertDialog(
            onDismissRequest = { confirmUnlink = false },
            title = { Text(androidStringResource(R.string.entry_merge_unlink)) },
            text = { Text(androidStringResource(R.string.entry_merge_unlink_description)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmUnlink = false
                        scope.launch { unlink(context, group) }
                    },
                ) { Text(androidStringResource(R.string.entry_merge_unlink)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmUnlink = false }) { Text(stringResource(MR.strings.action_cancel)) }
            },
        )
    }
}

private suspend fun open(context: Context, media: MergeMedia, reference: MergeEntryRef, owner: Long, part: Long) {
    try {
        when (media) {
            MergeMedia.Anime -> {
                withIOContext {
                    val anime = checkNotNull(Injekt.get<GetAnime>().await(owner))
                    check(anime.source == reference.sourceId && anime.url == reference.url)
                    check(Injekt.get<GetEpisode>().await(part)?.animeId == owner)
                    val source = Injekt.get<AnimeSourceManager>().get(anime.source)
                    if (Injekt.get<TorrentPreferences>().torrServerEnable().get() && source.isSourceForTorrents()) {
                        TorrentServerService.start()
                    }
                }
                val external = Injekt.get<PlayerPreferences>().alwaysUseExternalPlayer().get()
                MainActivity.startPlayerActivity(context, owner, part, extPlayer = external)
            }

            MergeMedia.Manga -> {
                withIOContext {
                    val manga = checkNotNull(Injekt.get<GetManga>().await(owner))
                    check(manga.source == reference.sourceId && manga.url == reference.url)
                    check(Injekt.get<GetChapter>().await(part)?.mangaId == owner)
                }
                context.startActivity(ReaderActivity.newIntent(context, owner, part))
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        context.toast(MR.strings.unknown_error)
    }
}

private suspend fun unlink(context: Context, group: EntryMerge) {
    try {
        Injekt.get<EntryMergeRepository>().remove(group.id)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        context.toast(MR.strings.unknown_error)
    }
}
