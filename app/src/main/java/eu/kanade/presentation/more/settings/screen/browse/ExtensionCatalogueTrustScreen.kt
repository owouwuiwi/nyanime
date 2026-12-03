package eu.kanade.presentation.more.settings.screen.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.domain.extension.ExtensionCatalogueTrust
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mihon.domain.extension.anime.repository.AnimeExtensionStoreRepository
import mihon.domain.extensionrepo.manga.repository.MangaExtensionRepoRepository
import tachiyomi.presentation.core.components.material.Scaffold
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class ExtensionCatalogueTrustScreen : Screen() {
    private data class Catalogue(val url: String, val name: String, val key: String)

    @Composable override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val trust = remember { ExtensionCatalogueTrust(Injekt.get()) }
        val approvals by trust.changes.collectAsState(trust.get())
        var pendingApproval by remember { mutableStateOf<Catalogue?>(null) }
        val catalogues by produceState<List<Catalogue>?>(null) {
            value = withContext(Dispatchers.IO) {
                (
                    Injekt.get<AnimeExtensionStoreRepository>().getAll().map {
                        Catalogue(it.indexUrl, it.name, it.signingKey.lowercase())
                    } +
                        Injekt.get<MangaExtensionRepoRepository>().getAll().map {
                            Catalogue(it.baseUrl, it.name, it.signingKeyFingerprint.lowercase())
                        }
                    ).groupBy { it.url }.values.mapNotNull { copies ->
                    copies.first().takeIf { copies.map { it.key }.distinct().size == 1 }
                }.sortedBy { it.name }
            }
        }
        Scaffold(topBar = { behavior ->
            AppBar(
                title = stringResource(R.string.catalogue_setup_approval_settings),
                navigateUp = navigator::pop,
                scrollBehavior = behavior,
            )
        }) { padding ->
            LazyColumn(
                Modifier.padding(padding).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        stringResource(R.string.package_catalogue_trust_hint),
                        Modifier.padding(vertical = 16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                items(catalogues.orEmpty(), key = Catalogue::url) { catalogue ->
                    val approved = approvals.any { it.url == catalogue.url && it.signer == catalogue.key }
                    val label = stringResource(R.string.store_catalogue_approval_label, catalogue.name)
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(catalogue.name, style = MaterialTheme.typography.titleMedium)
                                Text(catalogue.url, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    stringResource(
                                        if (approved) R.string.store_catalogue_preapproved
                                        else R.string.store_catalogue_ask_each,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = approved,
                                onCheckedChange = {
                                    if (it) pendingApproval = catalogue else trust.set(catalogue.url, catalogue.key, false)
                                },
                                modifier = Modifier.semantics { contentDescription = label },
                                enabled = ExtensionCatalogueTrust.validRepository(catalogue.url) && catalogue.key.matches(Regex("[a-f0-9]{64}")),
                            )
                        }
                    }
                }
                if (catalogues?.isEmpty() == true) item { Text(stringResource(R.string.store_empty_catalogue)) }
            }
        }
        pendingApproval?.let { catalogue ->
            AlertDialog(
                onDismissRequest = { pendingApproval = null },
                title = { Text(catalogue.name) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.package_catalogue_trust_hint))
                        Text(stringResource(R.string.store_approve_code_notice))
                        Text(
                            stringResource(R.string.store_bridge_signing_fingerprint, catalogue.key.chunked(8).joinToString(" ")),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        trust.set(catalogue.url, catalogue.key, true)
                        pendingApproval = null
                    }) { Text(stringResource(R.string.store_trust_accept)) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingApproval = null }) { Text(stringResource(R.string.store_not_now)) }
                },
            )
        }
    }
}
