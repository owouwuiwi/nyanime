package eu.kanade.presentation.browse.store

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.extensionstore.StoreEntry
import eu.kanade.tachiyomi.data.extensionstore.StoreInstallMode
import eu.kanade.tachiyomi.data.layer.MangaLayerDeclaration
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension

@Composable
internal fun StoreApprovalDialog(
    entry: StoreEntry,
    mode: StoreInstallMode? = null,
    bridges: List<StoreEntry> = emptyList(),
    showDetails: Boolean,
    onShowDetails: () -> Unit,
    onDismiss: () -> Unit,
    onApprove: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (mode == null) R.string.store_review_approval else R.string.store_review_addition,
                ),
            )
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(entry.name, style = MaterialTheme.typography.titleMedium)
                val origin = if (mode == null && entry.importedRecord != null) {
                    entry.importedRecord.repository.takeIf(String::isNotBlank)?.let { repository ->
                        entry.repositoryName.takeIf { entry.repository == repository } ?: repository
                    }
                } else {
                    entry.repositoryName ?: entry.repository
                }
                Text(
                    if (origin != null) stringResource(R.string.store_approval_origin, origin)
                    else stringResource(R.string.store_approval_no_origin),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(stringResource(R.string.store_approve_code_notice))
                when (mode) {
                    StoreInstallMode.PRIVATE -> Text(stringResource(R.string.store_in_app_hint))
                    StoreInstallMode.SYSTEM -> Text(stringResource(R.string.store_android_handoff_hint))
                    null -> Unit
                }
                val declaration = (entry.packageCandidate?.manifest ?: entry.importedRecord?.manifest)?.mangaLayer
                declaration?.let { LayerApprovalSummary(it) }
                if (bridges.isNotEmpty()) {
                    HorizontalDivider()
                    Text(stringResource(R.string.store_included_bridges), style = MaterialTheme.typography.titleSmall)
                    bridges.forEach { bridge ->
                        Text(bridge.name, style = MaterialTheme.typography.titleSmall)
                        bridge.packageCandidate?.manifest?.mangaLayer?.let { LayerApprovalSummary(it) }
                    }
                }
                val signers = rememberApprovalSigners(entry, bridges, installing = mode != null)
                if (signers.isNotEmpty() || declaration != null || bridges.isNotEmpty()) {
                    TextButton(onClick = onShowDetails) {
                        Text(
                            stringResource(
                                if (showDetails) R.string.store_hide_approval_details else R.string.store_show_approval_details,
                            ),
                        )
                    }
                    if (showDetails) {
                        declaration?.let { MangaLayerScope(it) }
                        bridges.forEach { bridge ->
                            bridge.packageCandidate?.manifest?.mangaLayer?.let {
                                Text(bridge.name, style = MaterialTheme.typography.titleSmall)
                                LayerPresentationBlock(it)
                                MangaLayerScope(it)
                            }
                        }
                        signers.forEach { (name, fingerprint) ->
                            Text(name, style = MaterialTheme.typography.labelLarge)
                            Text(
                                stringResource(R.string.store_bridge_signing_fingerprint, fingerprint.chunked(8).joinToString(" ")),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onApprove) {
                Text(
                    stringResource(
                        mode?.let { StoreEntryUi.installLabel(it, approve = true) } ?: R.string.store_approve_enable,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.store_not_now)) }
        },
    )
}

@Composable
private fun LayerApprovalSummary(declaration: MangaLayerDeclaration) {
    val presentation = declaration.presentationFor(LocalConfiguration.current.locales[0])
    Text(
        presentation?.summary ?: stringResource(R.string.store_layer_no_description),
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun rememberApprovalSigners(entry: StoreEntry, bridges: List<StoreEntry>, installing: Boolean) =
    remember(entry, bridges, installing) {
        (listOf(entry) + bridges).flatMap { item ->
            val fingerprint = if (installing) {
                item.candidateSigner
            } else {
                (item.anime as? AnimeExtension.Untrusted)?.signatureHash
                    ?: (item.manga as? MangaExtension.Untrusted)?.signatureHash
            }
            val signers = fingerprint?.let(::setOf) ?: item.installedMetadata?.signers.orEmpty()
            signers.map { item.name to it }
        }
    }
