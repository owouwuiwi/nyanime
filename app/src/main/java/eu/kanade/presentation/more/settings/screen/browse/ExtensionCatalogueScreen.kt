package eu.kanade.presentation.more.settings.screen.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.navigation.rememberScreenModel
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.domain.extension.ExtensionCatalogueLink
import eu.kanade.domain.extension.UnifiedExtensionCatalogue.LinkedCatalogue
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.screen.browse.ExtensionCatalogueScreenModel.LinkedCataloguePreview
import eu.kanade.presentation.more.settings.screen.browse.ExtensionCatalogueScreenModel.NativeCatalogue
import eu.kanade.presentation.more.settings.screen.browse.ExtensionCatalogueScreenModel.State
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.home.HomeScreen
import it.lorelore.nyanime.presentation.design.components.ActivityIndicator
import kotlinx.coroutines.launch
import tachiyomi.presentation.core.components.material.Scaffold

class ExtensionCatalogueScreen(
    private val url: String = "",
    private val returnToStore: Boolean = false,
) : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val model = rememberScreenModel { ExtensionCatalogueScreenModel(url) }
        val state by model.state.collectAsState()
        var link by rememberSaveable { mutableStateOf(url) }
        val focus = LocalFocusManager.current
        val submit = {
            focus.clearFocus()
            model.inspect(link.trim())
        }
        LaunchedEffect(state, returnToStore) {
            if (returnToStore && state is State.Done) navigator.pop()
        }
        Scaffold(topBar = { scrollBehavior ->
            AppBar(
                title = stringResource(R.string.extensions_catalogue_add),
                navigateUp = navigator::pop,
                scrollBehavior = scrollBehavior,
            )
        }) { padding ->
            Box(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Icon(
                        if (state is State.Done) {
                            Icons.Outlined.CheckCircle
                        } else {
                            Icons.Outlined.Extension
                        },
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    when (val current = state) {
                        State.Edit, is State.Failed -> {
                            val error = (current as? State.Failed)?.let {
                                when {
                                    it.driveFolder -> R.string.catalogue_drive_folder_error
                                    it.driveFile -> R.string.catalogue_drive_file_error
                                    else -> R.string.extensions_catalogue_error
                                }
                            }
                            CatalogueAddress(
                                link,
                                {
                                    link = it
                                    if (error != null) model.edit()
                                },
                                submit,
                                error,
                            )
                        }
                        State.Loading -> {
                            ActivityIndicator()
                            Text(stringResource(R.string.catalogue_preview_checking))
                            Text(link, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        is State.Preview -> {
                            Text(
                                current.catalogue.name,
                                style = MaterialTheme.typography.headlineSmall,
                                textAlign = TextAlign.Center,
                            )
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    val animeCount = current.catalogue.count("anime")
                                    val mangaCount = current.catalogue.count("manga")
                                    val newsCount = current.catalogue.count("news")
                                    val bridgeCount = current.catalogue.bridgeCount
                                    if (animeCount + mangaCount + newsCount > 0 ||
                                        bridgeCount == 0 && current.linkedCatalogues.isEmpty()
                                    ) {
                                        Text(
                                            stringResource(R.string.extensions_catalogue_counts, animeCount, mangaCount, newsCount),
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                    }
                                    if (bridgeCount > 0) {
                                        Text(
                                            stringResource(R.string.catalogue_bridge_count, bridgeCount),
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                    }
                                    Text(
                                        current.indexUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (current.linkedCatalogues.isNotEmpty()) {
                                LinkedCataloguesPreview(current.linkedCatalogues)
                                if (!current.linksVerified) {
                                    Text(
                                        stringResource(R.string.catalogue_links_incomplete),
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center,
                                    )
                                    TextButton(onClick = model::load) { Text(stringResource(R.string.extensions_retry)) }
                                }
                            }
                            Text(stringResource(R.string.catalogue_setup_add_hint), textAlign = TextAlign.Center)
                            ConfirmCatalogue(current, model::add, model::edit)
                            CatalogueApprovalOptions(current, model::trustExtensions)
                        }
                        is State.NativePreview -> {
                            NativeCatalogueOptions(current, model::selectCatalogue)
                            Text(stringResource(R.string.catalogue_setup_add_hint), textAlign = TextAlign.Center)
                            ConfirmCatalogue(current, model::add, model::edit)
                        }
                        is State.Done -> {
                            Text(current.name, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                            Text(
                                stringResource(
                                    if (current.includesLinks) R.string.catalogue_links_done
                                    else R.string.extensions_catalogue_done,
                                ),
                                textAlign = TextAlign.Center,
                            )
                            Button(onClick = {
                                scope.launch {
                                    navigator.popUntilRoot()
                                    HomeScreen.openTab(HomeScreen.Tab.Browse())
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.catalogue_open_store)) }
                            TextButton(onClick = {
                                navigator.pop()
                            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_close)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogueApprovalOptions(preview: State.Preview, onChange: (Boolean) -> Unit) {
    var expanded by rememberSaveable(preview.indexUrl) { mutableStateOf(false) }
    if (!expanded) {
        TextButton(onClick = { expanded = true }, enabled = preview.canAdd) {
            Text(stringResource(R.string.catalogue_setup_approval_settings))
        }
        return
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.package_catalogue_trust), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(
                        if (preview.linkedCatalogues.isEmpty()) R.string.package_catalogue_trust_hint
                        else R.string.catalogue_primary_trust_hint,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(preview.catalogue.signingKey.chunked(8).joinToString(" "), style = MaterialTheme.typography.bodySmall)
            }
            val label = stringResource(R.string.package_catalogue_trust)
            Switch(
                preview.trustExtensions,
                onChange,
                enabled = preview.canAdd,
                modifier = Modifier.semantics { contentDescription = label },
            )
        }
    }
}

@Composable
private fun CatalogueAddress(
    address: String,
    onChange: (String) -> Unit,
    onSubmit: () -> Unit,
    error: Int? = null,
) {
    val trimmed = address.trim()
    val valid = ExtensionCatalogueLink.parse(trimmed) != null || ExtensionCatalogueLink.isLegacyRepositoryUrl(trimmed)
    val invalid = address.isNotBlank() && !valid
    Text(stringResource(R.string.catalogue_setup_address_title), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(R.string.catalogue_setup_address_hint), textAlign = TextAlign.Center)
    OutlinedTextField(
        value = address,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.catalogue_link_address)) },
        singleLine = true,
        isError = invalid,
        supportingText = if (invalid) {
            { Text(stringResource(R.string.catalogue_link_invalid)) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { if (valid) onSubmit() }),
    )
    if (error != null) {
        CatalogueError(error)
    }
    Button(onClick = onSubmit, enabled = valid, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.catalogue_setup_check_link))
    }
}

@Composable
private fun NativeCatalogueOptions(
    preview: State.NativePreview,
    onSelect: (NativeCatalogue) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val options = preview.options
    if (options.size > 1) {
        Text(stringResource(R.string.catalogue_setup_choose_type), style = MaterialTheme.typography.titleMedium)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainer,
    ) {
        Column(Modifier.selectableGroup()) {
            options.forEachIndexed { index, catalogue ->
                if (index > 0) HorizontalDivider()
                val type = when (catalogue) {
                    is NativeCatalogue.Anime -> R.string.catalogue_setup_anime
                    is NativeCatalogue.Manga -> R.string.catalogue_setup_manga
                }
                val selection = if (options.size > 1) {
                    Modifier.selectable(
                        selected = preview.selected == catalogue,
                        enabled = !preview.processing,
                        role = Role.RadioButton,
                        onClick = { onSelect(catalogue) },
                    )
                } else {
                    Modifier
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).then(selection).padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (options.size > 1) RadioButton(selected = preview.selected == catalogue, onClick = null)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(catalogue.name, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(type), style = MaterialTheme.typography.labelLarge)
                        Text(catalogue.address, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmCatalogue(confirm: State.Confirm, onAdd: () -> Unit, onEdit: () -> Unit) {
    val error = when (confirm.failure) {
        ExtensionCatalogueScreenModel.Failure.PUBLISHER -> R.string.catalogue_setup_publisher_conflict
        ExtensionCatalogueScreenModel.Failure.ADD -> R.string.extensions_catalogue_error
        null -> null
    }
    if (error != null) {
        CatalogueError(error)
    }
    Button(onClick = onAdd, enabled = confirm.canAdd, modifier = Modifier.fillMaxWidth()) {
        if (confirm.processing) ActivityIndicator(Modifier.size(20.dp))
        Text(stringResource(R.string.extensions_catalogue_add))
    }
    TextButton(onClick = onEdit, enabled = !confirm.processing) {
        Text(stringResource(R.string.catalogue_setup_edit_address))
    }
}

@Composable
private fun CatalogueError(message: Int) {
    Text(
        stringResource(message),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun LinkedCataloguesPreview(catalogues: List<LinkedCataloguePreview>) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainer,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.catalogue_links_title), style = MaterialTheme.typography.titleMedium)
            catalogues.forEachIndexed { index, catalogue ->
                if (index > 0) HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    catalogue.name?.let {
                        Text(it, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    val type = when (catalogue.reference.type) {
                        LinkedCatalogue.Type.ANIME -> R.string.store_anime
                        LinkedCatalogue.Type.MANGA -> R.string.store_manga
                    }
                    val status = when (catalogue) {
                        is LinkedCataloguePreview.Verified -> R.string.catalogue_link_verified
                        is LinkedCataloguePreview.Mismatch -> R.string.catalogue_link_identity_mismatch
                        is LinkedCataloguePreview.Unavailable -> R.string.catalogue_link_unavailable
                    }
                    Text(
                        listOf(stringResource(type), stringResource(status)).joinToString(" · "),
                        color = if (catalogue is LinkedCataloguePreview.Verified) colors.onSurfaceVariant else colors.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        catalogue.reference.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
