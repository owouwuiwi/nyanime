package eu.kanade.presentation.more.settings.screen.about

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.openInBrowser
import it.lorelore.nyanime.presentation.design.components.ActivityIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.ceil
import androidx.compose.ui.res.stringResource as androidStringResource

class OpenSourceLibraryLicenseScreen(
    private val id: String,
    private val bundled: Boolean,
    private val catalog: String? = null,
) : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current.applicationContext
        val list = rememberLazyListState()
        var attempt by remember { mutableIntStateOf(0) }
        var searching by rememberSaveable { mutableStateOf(false) }
        val result by produceState<Result<LicenseDetail>?>(
            initialValue = null,
            context,
            id,
            bundled,
            catalog,
            attempt,
        ) {
            value = null
            value = withContext(Dispatchers.IO) {
                val detail = readLicensePart { readLicenseDetail(context, id, bundled, catalog) }
                if (detail == null) Result.failure(IllegalStateException()) else Result.success(detail)
            }
        }
        val license = result?.getOrNull()
        fun back() {
            if (searching) searching = false else navigator.pop()
        }
        BackHandler(enabled = searching, onBack = ::back)

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = license?.name ?: stringResource(MR.strings.licenses),
                    subtitle = license?.subtitle,
                    navigateUp = ::back,
                    actions = {
                        if (license?.blocks?.isNotEmpty() == true && !searching) {
                            IconButton(onClick = { searching = true }) {
                                Icon(Icons.Outlined.Search, androidStringResource(R.string.licenses_find))
                            }
                        }
                        license?.website?.let { WebsiteButton(it) }
                    },
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                when {
                    result == null -> Box(Modifier.align(Alignment.Center)) { ActivityIndicator() }
                    license == null -> LicenseReadWarning { attempt++ }
                    else -> LicenseReader(license, list, searching, { searching = false }, { attempt++ })
                }
            }
        }
    }
}

@Composable
private fun WebsiteButton(url: String) {
    val context = LocalContext.current
    IconButton(onClick = { context.openInBrowser(url.toUri()) }) {
        Icon(Icons.Default.Public, stringResource(MR.strings.website))
    }
}

@Composable
private fun LicenseReader(
    license: LicenseDetail,
    list: LazyListState,
    searching: Boolean,
    closeSearch: () -> Unit,
    retry: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val term = if (searching) query.trim() else ""
    var selected by rememberSaveable(term) { mutableIntStateOf(0) }
    val matches = key(license, term) {
        val result by produceState<List<LicenseMatch>?>(initialValue = null) {
            if (term.isNotEmpty()) {
                delay(180)
                value = withContext(Dispatchers.Default) { license.blocks.matchingLicenseBlocks(term) }
            }
        }
        result
    }
    // A scroll is requested only by an explicit edit or navigation command. Restoring a saved
    // search, dismissing the keyboard or recycling a paragraph must preserve the reading position.
    var pending by remember(searching) { mutableStateOf<LicenseJump?>(null) }
    fun requestJump() {
        pending = LicenseJump(list.readingPosition())
    }
    val target = matches?.getOrNull(selected)
    val jump = pending
    LaunchedEffect(jump, matches, selected) {
        if (jump == null || matches == null) return@LaunchedEffect
        try {
            if (target != null) {
                val item = target.block + if (license.incomplete) 1 else 0
                list.revealMatch(jump, item, target.offset - license.blocks[target.block].start)
            }
        } finally {
            if (pending === jump) pending = null
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (searching) {
            val focus = remember { FocusRequester() }
            val focusManager = LocalFocusManager.current
            LaunchedEffect(Unit) { focus.requestFocus() }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it.take(256)
                        if (query.trim() != term) {
                            if (query.isBlank()) pending = null else requestJump()
                        }
                    },
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    label = { Text(androidStringResource(R.string.licenses_find)) },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = closeSearch) {
                            Icon(Icons.Outlined.Close, stringResource(MR.strings.action_close))
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            focusManager.clearFocus()
                            if (term.isNotEmpty()) requestJump()
                        },
                    ),
                    supportingText = {
                        if (matches != null) {
                            val label = if (matches.isEmpty()) {
                                stringResource(MR.strings.no_results_found)
                            } else {
                                androidStringResource(R.string.licenses_found, selected + 1, matches.size)
                            }
                            Text(label, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        }
                    },
                )
                val count = matches?.size ?: 0
                if (count > 1) {
                    IconButton(onClick = {
                        selected = (selected + count - 1) % count
                        requestJump()
                    }) {
                        Icon(Icons.Outlined.KeyboardArrowUp, androidStringResource(R.string.licenses_previous))
                    }
                    IconButton(onClick = {
                        selected = (selected + 1) % count
                        requestJump()
                    }) {
                        Icon(Icons.Outlined.KeyboardArrowDown, androidStringResource(R.string.licenses_next))
                    }
                }
            }
        }
        FastScrollLazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
        ) {
            if (license.incomplete) item("warning") { LicenseReadWarning(retry) }
            itemsIndexed(license.blocks, contentType = { _, block -> block.start == 0 }) { index, block ->
                Column {
                    if (block.start == 0) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                block.file.title,
                                Modifier.weight(1f).semantics { heading() },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            block.file.website?.let { WebsiteButton(it) }
                        }
                    }
                    LicenseParagraph(block, term, jump?.takeIf { target?.block == index })
                }
            }
        }
    }
}

private class LicenseJump(val origin: LicenseReadingPosition) {
    var layout by mutableStateOf<TextLayoutResult?>(null)
}

private fun LazyListState.readingPosition() = LicenseReadingPosition(
    firstVisibleItemIndex,
    firstVisibleItemScrollOffset,
    isScrollInProgress,
)

private suspend fun LazyListState.revealMatch(jump: LicenseJump, itemIndex: Int, character: Int) {
    if (!jump.origin.stillAt(readingPosition())) return
    // Materialize at most the destination block. A visible block already has a measured layout.
    if (layoutInfo.visibleItemsInfo.none { it.index == itemIndex }) scrollToItem(itemIndex)
    val anchor = readingPosition()
    val (current, measured) = snapshotFlow { readingPosition() to jump.layout }
        .first { (position, layout) -> !anchor.stillAt(position) || layout != null }
    if (!anchor.stillAt(current) || measured == null) return
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex } ?: return
    val line = measured.getLineForOffset(character)
    val offset = licenseMatchScrollOffset(
        itemHeight = item.size,
        textHeight = measured.size.height,
        lineTop = measured.getLineTop(line).toInt(),
        lineBottom = ceil(measured.getLineBottom(line)).toInt(),
        viewportHeight = layoutInfo.viewportSize.height,
    )
    scrollToItem(itemIndex, offset)
}

@Composable
private fun LicenseParagraph(block: LicenseBlock, term: String, jump: LicenseJump?) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val text = remember(block, term, scheme, context) {
        buildAnnotatedString {
            append(block.text())
            val linkStyle = TextLinkStyles(
                style = SpanStyle(color = scheme.primary, textDecoration = TextDecoration.Underline),
            )
            for (link in block.links) {
                addLink(
                    LinkAnnotation.Url(link.url, linkStyle) { context.openInBrowser(link.url.toUri()) },
                    maxOf(link.start - block.start, 0),
                    minOf(link.end, block.end) - block.start,
                )
            }
            val highlight = SpanStyle(color = scheme.onTertiaryContainer, background = scheme.tertiaryContainer)
            for (range in block.highlights(term)) addStyle(highlight, range.first, range.last + 1)
        }
    }
    var layout by remember(block) { mutableStateOf<TextLayoutResult?>(null) }
    if (jump != null) {
        val measured = layout
        SideEffect { jump.layout = measured }
    }
    // Keep selection local: a multi-megabyte document must never go into the clipboard in one transaction.
    SelectionContainer {
        Text(
            text,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyMedium,
            onTextLayout = { layout = it },
        )
    }
}

private class LicenseDetail(
    val name: String,
    val subtitle: String?,
    val website: String?,
    val blocks: List<LicenseBlock>,
    val incomplete: Boolean,
)

private fun readLicenseDetail(context: Context, id: String, bundled: Boolean, catalog: String?): LicenseDetail {
    if (bundled) {
        val entry = readBundledLicenses(context, catalog).first { it.id == id || it.name == id }
        val paths = listOfNotNull(entry.notice, entry.asset).distinct()
        val files = paths.mapNotNull { path ->
            readLicensePart {
                val content = context.assets.open(path).bufferedReader().use { it.readText() }
                LicenseText(path.substringAfterLast('/'), content).takeIf { content.isNotBlank() }
            }
        }
        return LicenseDetail(
            entry.name,
            entry.licenseName,
            licenseWebsite(entry.website),
            files.flatMap(LicenseText::blocks),
            incomplete = files.size != paths.size,
        )
    }
    val library = readDependencyLicenses(context).first { it.uniqueId == id }
    val files = library.licenses.map { license ->
        // The inventory is plain text. Rendering it as HTML loses literal terms such as <year> and <owner>.
        val content = license.licenseContent?.takeIf(String::isNotBlank) ?: license.name
        LicenseText(license.name, content, licenseWebsite(license.url))
    }
    return LicenseDetail(
        library.name.ifBlank { library.uniqueId },
        listOfNotNull(library.uniqueId, library.artifactVersion).joinToString(" · "),
        licenseWebsite(library.website),
        files.flatMap(LicenseText::blocks),
        incomplete = files.isEmpty() || library.licenses.any { it.licenseContent.isNullOrBlank() },
    )
}
