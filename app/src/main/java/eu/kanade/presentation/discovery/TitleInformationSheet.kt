package eu.kanade.presentation.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.privacy.nsfwPrivacy
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.interests.TitleInterestControls
import kotlinx.coroutines.launch
import tachiyomi.domain.entries.manga.model.Manga
import androidx.compose.ui.res.stringResource as androidStringResource

/** Compact cards retain their complete extension metadata in an accessible information sheet. */
@Composable
internal fun TitleInformationSheet(
    title: String,
    metadata: String?,
    description: String?,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    cover: Any? = null,
    mangaVariants: List<Manga> = emptyList(),
) {
    val sheetState = rememberExpandedHomeSheetState()
    val scope = rememberCoroutineScope()
    var opening by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.nsfwPrivacy(cover).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (cover != null) {
                    SourceHomeArtwork(
                        cover,
                        Modifier.width(92.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)),
                        allowDetailLookup = false,
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (!metadata.isNullOrBlank()) Text(metadata, style = MaterialTheme.typography.bodyMedium)
                }
            }
            TitleInterestControls(cover, mangaVariants)
            if (!description.isNullOrBlank()) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = {
                    if (!opening) {
                        opening = true
                        scope.launch {
                            try {
                                sheetState.hide()
                                if (!sheetState.isVisible) {
                                    onDismiss()
                                    onOpen()
                                }
                            } finally {
                                // A gesture can interrupt hide(); keep the action usable afterwards.
                                opening = false
                            }
                        }
                    }
                },
                enabled = !opening,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(androidStringResource(R.string.home_open_details)) }
        }
    }
}
