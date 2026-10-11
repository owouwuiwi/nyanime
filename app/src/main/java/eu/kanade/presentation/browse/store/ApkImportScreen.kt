package eu.kanade.presentation.browse.store

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.browse.store.safety.LocalScanAction
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.StateScreenModel
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.navigation.rememberScreenModel
import eu.kanade.presentation.navigation.screenModelScope
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.extensionstore.ExtensionStoreRepository
import eu.kanade.tachiyomi.data.imported.ApkImportException
import eu.kanade.tachiyomi.data.imported.ApkImportFailure
import eu.kanade.tachiyomi.data.imported.ExtensionUsageSessions
import eu.kanade.tachiyomi.data.imported.LocalApkImport
import eu.kanade.tachiyomi.extension.ExtensionPackageConsent
import it.lorelore.nyanime.presentation.design.components.ActivityIndicator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import tachiyomi.presentation.core.components.material.Scaffold

private class ApkImportModel(
    private val repository: ExtensionStoreRepository,
    private val uri: String,
    private val migrationPackage: String?,
) : StateScreenModel<ApkImportModel.State>(State.Loading) {
    sealed interface State {
        data object Loading : State
        data class Preview(val candidate: LocalApkImport, val installing: Boolean = false) : State
        data class Failed(val reason: ApkImportFailure) : State
        data class Done(val name: String) : State
    }

    init {
        screenModelScope.launch {
            try {
                val selected = Uri.parse(uri)
                val candidate = if (migrationPackage == null) {
                    repository.imported.prepareLocal(selected)
                } else {
                    repository.imported.prepareMangaPublisherMigration(migrationPackage, selected)
                }
                mutableState.value = if (candidate.previous?.let {
                        it.sha256 == candidate.record.sha256 &&
                            ExtensionPackageConsent.trusted(it)
                    } == true
                ) {
                    State.Done(candidate.record.manifest.name)
                } else {
                    State.Preview(candidate)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: ApkImportException) {
                mutableState.value = State.Failed(error.reason)
            } catch (_: Exception) {
                mutableState.value = State.Failed(ApkImportFailure.INVALID)
            }
        }
    }

    fun install() {
        val preview = state.value as? State.Preview ?: return
        if (preview.installing) return
        if (ExtensionUsageSessions.busy.value || eu.kanade.tachiyomi.data.addon.ImportedAddonRuntime.busy.value) {
            mutableState.value = State.Failed(ApkImportFailure.BUSY)
            return
        }
        mutableState.value = preview.copy(installing = true)
        val job = repository.installLocal(preview.candidate, migratePublisher = migrationPackage != null)
        screenModelScope.launch {
            job.join()
            val record = preview.candidate.record
            val installed = repository.imported.storage.record(record.manifest.packageName)
            mutableState.value =
                if (installed != null &&
                    installed.sha256 == record.sha256 &&
                    ExtensionPackageConsent.trusted(installed)
                ) {
                    State.Done(record.manifest.name)
                } else {
                    State.Failed(ApkImportFailure.CHANGED)
                }
        }
    }
}

class ApkImportScreen(private val uri: String, private val migrationPackage: String? = null) : Screen() {
    @Composable
    override fun Content() {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        val model = rememberScreenModel { ApkImportModel(ExtensionStoreRepository.get(context), uri, migrationPackage) }
        val state by model.state.collectAsState()
        var showSignature by rememberSaveable { mutableStateOf(false) }
        Scaffold(topBar = { behavior ->
            AppBar(
                title = stringResource(R.string.apk_import_load),
                navigateUp = navigator::pop,
                scrollBehavior = behavior,
            )
        }) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            ) {
                Icon(
                    if (state is ApkImportModel.State.Done) Icons.Outlined.CheckCircle else Icons.Outlined.Extension,
                    null,
                    Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                when (val current = state) {
                    ApkImportModel.State.Loading -> {
                        ActivityIndicator()
                        Text(stringResource(R.string.apk_import_verifying))
                    }
                    is ApkImportModel.State.Preview -> {
                        val record = current.candidate.record
                        Text(record.manifest.name, style = MaterialTheme.typography.headlineSmall)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = MaterialTheme.shapes.large,
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(stringResource(R.string.apk_import_version, record.manifest.versionName))
                                current.candidate.previous?.let {
                                    Text(stringResource(R.string.apk_import_previous_version, it.manifest.versionName))
                                }
                                TextButton(onClick = { showSignature = !showSignature }) {
                                    Text(
                                        stringResource(
                                            if (showSignature) {
                                                R.string.store_hide_signatures
                                            } else {
                                                R.string.store_show_signatures
                                            },
                                        ),
                                    )
                                }
                                if (showSignature) {
                                    Text(
                                        record.signer.chunked(8).joinToString(" "),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                        record.manifest.mangaLayer?.let {
                            LayerPresentationBlock(it)
                            MangaLayerScope(it)
                        }
                        Text(
                            stringResource(
                                when {
                                    migrationPackage != null -> R.string.store_manga_migration_hint
                                    record.manifest.mangaLayer != null -> R.string.store_manga_layer_hint
                                    else -> R.string.apk_import_import_hint
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(stringResource(R.string.store_approve_code_notice))
                        if (!current.installing) LocalScanAction(current.candidate)
                        Button(
                            onClick = model::install,
                            enabled = !current.installing,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (current.installing) {
                                ActivityIndicator(Modifier.size(20.dp))
                            } else {
                                Text(
                                    stringResource(
                                        when {
                                            migrationPackage != null -> R.string.store_manga_migration_confirm
                                            current.candidate.previous == null -> R.string.store_approve_add
                                            else -> R.string.apk_import_update
                                        },
                                    ),
                                )
                            }
                        }
                    }
                    is ApkImportModel.State.Failed -> {
                        val message = when {
                            migrationPackage != null &&
                                current.reason == ApkImportFailure.CHANGED -> R.string.store_manga_migration_mismatch
                            else -> when (current.reason) {
                                ApkImportFailure.INCOMPATIBLE -> R.string.apk_import_incompatible
                                ApkImportFailure.LEGACY -> R.string.apk_import_legacy
                                ApkImportFailure.CHANGED -> R.string.apk_import_changed
                                ApkImportFailure.BUSY -> R.string.apk_import_busy
                                ApkImportFailure.INVALID -> R.string.apk_import_invalid
                                ApkImportFailure.SYSTEM_REQUIRED -> R.string.package_system_required
                            }
                        }
                        Text(stringResource(message))
                        Button(onClick = { navigator.pop() }) { Text(stringResource(R.string.action_close)) }
                    }
                    is ApkImportModel.State.Done -> {
                        Text(current.name, style = MaterialTheme.typography.headlineSmall)
                        Text(stringResource(R.string.apk_import_import_done))
                        Button(onClick = { navigator.pop() }) { Text(stringResource(R.string.catalogue_open_store)) }
                    }
                }
            }
        }
    }
}
