// Modified for Nyanime.
package eu.kanade.presentation.more.settings.screen.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.WarningBanner
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.StateScreenModel
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.navigation.rememberScreenModel
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.backup.BackupFormat
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.util.system.DeviceUtil
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.update
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.LabeledCheckbox
import tachiyomi.presentation.core.components.LazyColumnWithAction
import tachiyomi.presentation.core.components.SectionCard
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import androidx.compose.ui.res.stringResource as androidStringResource

class CreateBackupScreen(private val completePreset: Boolean = true) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = rememberScreenModel {
            CreateBackupScreenModel(completePreset)
        }
        val state by model.state.collectAsState()
        val export = rememberBackupExport(state.options) { navigator.pop() }
        val beyond = state.format == BackupFormat.BEYOND_CODE

        Scaffold(
            topBar = {
                AppBar(
                    title = stringResource(MR.strings.pref_create_backup),
                    navigateUp = navigator::pop,
                    scrollBehavior = it,
                )
            },
        ) { contentPadding ->
            LazyColumnWithAction(
                contentPadding = contentPadding,
                actionLabel = androidStringResource(
                    if (beyond) R.string.backup_static_save else R.string.backup_static_legacy,
                ),
                actionEnabled = state.options.canCreate() && !export.busy,
                onClickAction = { export.start(state.format) },
            ) {
                if (DeviceUtil.isMiui && DeviceUtil.isMiuiOptimizationDisabled()) {
                    item {
                        WarningBanner(MR.strings.restore_miui_warning)
                    }
                }

                item {
                    SectionCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                if (beyond) BackupArtwork(modifier = Modifier.size(62.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        androidStringResource(R.string.backup_static_select_format),
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        androidStringResource(R.string.backup_static_save_where),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                            Column(modifier = Modifier.selectableGroup()) {
                                FormatChoice(
                                    label = "Beyond Code · PNG",
                                    description = androidStringResource(R.string.backup_static_optical),
                                    selected = beyond,
                                    onSelect = { model.selectFormat(BackupFormat.BEYOND_CODE) },
                                )
                                FormatChoice(
                                    label = androidStringResource(R.string.backup_static_legacy_name) + " · .nyabk",
                                    description = androidStringResource(R.string.backup_static_compat),
                                    selected = !beyond,
                                    onSelect = { model.selectFormat(BackupFormat.NYABK) },
                                )
                            }
                        }
                    }
                }
                item {
                    Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                        Text(
                            androidStringResource(R.string.backup_static_overview),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            androidStringResource(backupPrivacyWarning(state.options)),
                            modifier = Modifier.padding(top = 6.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(onClick = model::selectComplete) {
                            Text(androidStringResource(R.string.backup_static_reset))
                        }
                    }
                }

                item {
                    SectionCard(MR.strings.label_library) {
                        Options(BackupOptions.libraryOptions, state, model)
                    }
                }

                item {
                    SectionCard(MR.strings.label_settings) {
                        Options(BackupOptions.settingsOptions, state, model)
                        Text(
                            androidStringResource(R.string.backup_static_private_selected),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                        )
                    }
                }

                item {
                    SectionCard(MR.strings.label_extensions) {
                        Options(BackupOptions.extensionOptions, state, model)
                    }
                }
            }
        }
    }

    @Composable
    private fun FormatChoice(
        label: String,
        description: String,
        selected: Boolean,
        onSelect: () -> Unit,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .heightIn(min = 56.dp)
                .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RadioButton(selected = selected, onClick = null)
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall)
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    @Composable
    private fun Options(
        options: ImmutableList<BackupOptions.Entry>,
        state: CreateBackupScreenModel.State,
        model: CreateBackupScreenModel,
    ) {
        options.forEach { option ->
            LabeledCheckbox(
                label = stringResource(option.label),
                checked = option.getter(state.options),
                onCheckedChange = {
                    model.toggle(option, it)
                },
                enabled = option.enabled(state.options),
            )
        }
    }
}

internal class CreateBackupScreenModel(completePreset: Boolean = true) :
    StateScreenModel<CreateBackupScreenModel.State>(
        State(options = if (completePreset) BackupOptions.complete() else BackupOptions()),
    ) {

    fun selectFormat(format: BackupFormat) {
        mutableState.update { it.copy(format = format) }
    }

    fun selectComplete() {
        mutableState.update { it.copy(options = BackupOptions.complete()) }
    }

    fun toggle(option: BackupOptions.Entry, enabled: Boolean) {
        mutableState.update { current ->
            if (!option.enabled(current.options)) return@update current
            val selected = option.setter(current.options, enabled)
            // Do not retain consent for private values after both settings groups are cleared.
            val keepPrivate = selected.privateSettings && (selected.appSettings || selected.sourceSettings)
            current.copy(options = selected.copy(privateSettings = keepPrivate))
        }
    }

    @Immutable
    data class State(
        val options: BackupOptions,
        val format: BackupFormat = BackupFormat.BEYOND_CODE,
    )
}
