package eu.kanade.presentation.entries.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.request.ImageRequest
import coil3.request.crossfade
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.motion.posterDestination
import eu.kanade.presentation.motion.posterDetailPreview
import kotlinx.coroutines.Dispatchers
import tachiyomi.domain.entries.EntryCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
internal fun useAnimetailEntryLayout(): Boolean {
    val preferences = remember { Injekt.get<UiPreferences>() }
    return preferences.useAnimetailEntryLayout().collectAsState().value
}

@Composable
internal fun rememberEntryCoverRequest(cover: EntryCover?): ImageRequest {
    val context = LocalContext.current
    return remember(context, cover) {
        ImageRequest.Builder(context).data(cover)
            .interceptorCoroutineContext(Dispatchers.IO)
            .crossfade(true)
            .build()
    }
}

@Composable
internal fun AnimetailTitleHeader(
    cover: EntryCover?,
    isTabletUi: Boolean,
    appBarPadding: Dp,
    onCoverClick: (() -> Unit)?,
    content: @Composable ColumnScope.(TextAlign) -> Unit,
) {
    val preferences = remember { Injekt.get<UiPreferences>() }
    val panoramic = preferences.panoramicEntryCover().collectAsState().value
    val topAligned = preferences.topAlignEntryCover().collectAsState().value
    val model = rememberEntryCoverRequest(cover)
    val description = stringResource(MR.strings.manga_cover)
    val retainedCover = posterDetailPreview()?.artwork
    val coverModifier = Modifier.posterDestination()

    Column(
        modifier = Modifier.fillMaxWidth().padding(
            start = 16.dp,
            top = appBarPadding + 16.dp,
            end = 16.dp,
        ),
        horizontalAlignment = if (isTabletUi) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (panoramic || isTabletUi) {
            val shape = if (panoramic) ItemCover.Thumb else ItemCover.Book
            shape(
                model,
                modifier = coverModifier.fillMaxWidth(if (panoramic) 1f else TABLET_COVER_WIDTH),
                contentDescription = description,
                onClick = onCoverClick,
                initialPainter = retainedCover,
            )
            content(if (isTabletUi) TextAlign.Center else TextAlign.Start)
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ItemCover.Book(
                    model,
                    modifier = coverModifier
                        .sizeIn(maxWidth = 100.dp)
                        .align(if (topAligned) Alignment.Top else Alignment.CenterVertically),
                    contentDescription = description,
                    onClick = onCoverClick,
                    initialPainter = retainedCover,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    content(TextAlign.Start)
                }
            }
        }
    }
}

@Composable
internal fun AnimetailEntryLoading(isTabletUi: Boolean, navigateUp: () -> Unit) {
    val preview = posterDetailPreview()
    Scaffold(
        topBar = { AppBar(titleContent = {}, navigateUp = navigateUp, backgroundColor = Color.Transparent) },
    ) { padding ->
        if (preview == null) {
            LoadingScreen(Modifier.padding(padding))
        } else {
            Column {
                AnimetailTitleHeader(null, isTabletUi, padding.calculateTopPadding(), onCoverClick = null) { textAlign ->
                    Text(preview.title, style = MaterialTheme.typography.titleLarge, textAlign = textAlign)
                }
                LoadingScreen()
            }
        }
    }
}

private const val TABLET_COVER_WIDTH = 0.65f
