// Modified for Nyanime.
package eu.kanade.presentation.more.settings.screen

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.core.net.toUri
import com.hippo.unifile.UniFile
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.data.BackupBrowserScreen
import eu.kanade.presentation.more.settings.screen.data.CreateBackupScreen
import eu.kanade.presentation.more.settings.screen.data.QuickBackupCard
import eu.kanade.presentation.more.settings.screen.data.RestoreBackupScreen
import eu.kanade.presentation.more.settings.screen.data.StorageInfo
import eu.kanade.presentation.more.settings.widget.BasePreferenceWidget
import eu.kanade.presentation.more.settings.widget.PrefsHorizontalPadding
import eu.kanade.presentation.navigation.LocalNavigator
import eu.kanade.presentation.navigation.currentOrThrow
import eu.kanade.presentation.util.relativeTimeSpanString
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.backup.create.BackupCreateJob
import eu.kanade.tachiyomi.data.cache.ChapterCache
import eu.kanade.tachiyomi.data.export.ExportEntry.Companion.toExportEntry
import eu.kanade.tachiyomi.data.export.LibraryExporter
import eu.kanade.tachiyomi.data.export.LibraryExporter.ExportOptions
import eu.kanade.tachiyomi.ui.storage.StorageTab
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.storage.displayablePath
import tachiyomi.core.common.util.lang.launchNonCancellable
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.backup.service.BackupPreferences
import tachiyomi.domain.entries.anime.interactor.GetAnimeFavorites
import tachiyomi.domain.entries.manga.interactor.GetMangaFavorites
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.storage.service.StoragePreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.TextButton
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import androidx.compose.ui.res.stringResource as androidStringResource

object SettingsDataScreen : SearchableSettings {

    val restorePreferenceKeyString = MR.strings.label_backup
    const val HELP_URL = "https://github.com/owouwuiwi/nyanime/blob/main/docs/support.md#archiviazione"

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.label_data_storage

    @Composable
    override fun RowScope.AppBarAction() {
        val uriHandler = LocalUriHandler.current
        IconButton(onClick = { uriHandler.openUri(HELP_URL) }) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                contentDescription = stringResource(MR.strings.tracking_guide),
            )
        }
    }

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val backupPreferences = Injekt.get<BackupPreferences>()
        val storagePreferences = Injekt.get<StoragePreferences>()
        val indexing = LocalSettingsSearchIndexing.current
        val installScope = rememberCoroutineScope()
        val migrationLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
        var removalAvailable by remember { mutableStateOf(false) }
        if (!indexing) {
            androidx.compose.runtime.DisposableEffect(context, migrationLifecycle) {
                val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                    if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                        installScope.launch {
                            removalAvailable = kotlinx.coroutines.withContext(Dispatchers.IO) {
                                eu.kanade.tachiyomi.data.migration.MigrationState.mayRemoveLegacy(context)
                            }
                        }
                    }
                }
                migrationLifecycle.addObserver(observer)
                onDispose { migrationLifecycle.removeObserver(observer) }
            }
            LaunchedEffect(Unit) {
                removalAvailable = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    eu.kanade.tachiyomi.data.migration.MigrationState.mayRemoveLegacy(context)
                }
            }
        }

        val items = persistentListOf(
            getStorageLocationPref(storagePreferences = storagePreferences),
            Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.pref_storage_location_info)),

            getBackupAndRestoreGroup(backupPreferences = backupPreferences),
            getDataGroup(),
            getExportGroup(),
        )
        return if (context.packageName == eu.kanade.tachiyomi.BuildConfig.PRODUCTION_APPLICATION_ID &&
            eu.kanade.tachiyomi.data.migration.MigrationState.legacyPresent(context)
        ) {
            val migrationItems = items.add(
                3,
                Preference.PreferenceItem.TextPreference(
                    title = context.getString(eu.kanade.tachiyomi.R.string.migration_start),
                    subtitle = context.getString(eu.kanade.tachiyomi.R.string.migration_retry_summary),
                    onClick = {
                        context.startActivity(
                            Intent(
                                context,
                                eu.kanade.tachiyomi.data.migration.MigrationActivity::class.java,
                            ).putExtra("retry", true),
                        )
                    },
                ),
            )
            if (removalAvailable) {
                migrationItems.add(
                    4,
                    Preference.PreferenceItem.TextPreference(
                        title = context.getString(eu.kanade.tachiyomi.R.string.migration_remove),
                        subtitle = context.getString(eu.kanade.tachiyomi.R.string.migration_remove_summary),
                        onClick = {
                            if (eu.kanade.tachiyomi.data.migration.MigrationRemovalOffer.request(context)) {
                                eu.kanade.tachiyomi.data.migration.MigrationRemovalOffer.acknowledge(context)
                            }
                        },
                    ),
                )
            } else {
                migrationItems
            }
        } else if (context.packageName == eu.kanade.tachiyomi.BuildConfig.LEGACY_APPLICATION_ID) {
            items.add(
                3,
                Preference.PreferenceItem.TextPreference(
                    title = context.getString(eu.kanade.tachiyomi.R.string.migration_install_title),
                    subtitle = context.getString(eu.kanade.tachiyomi.R.string.migration_install_open),
                    onClick = {
                        installScope.launch { eu.kanade.tachiyomi.data.migration.MigrationInstallOffer.open(context) }
                    },
                ),
            )
        } else {
            items
        }
    }

    @Composable
    fun storageLocationPicker(
        storageDirPref: tachiyomi.core.common.preference.Preference<String>,
    ): ManagedActivityResultLauncher<Uri?, Uri?> {
        val context = LocalContext.current

        return rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { uri ->
            if (uri != null) {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION

                // For some reason InkBook devices do not implement the SAF properly. Persistable URI grants do not
                // work. However, simply retrieving the URI and using it works fine for these devices. Access is not
                // revoked after the app is closed or the device is restarted.
                // This also holds for some Samsung devices. Thus, we simply execute inside of a try-catch block and
                // ignore the exception if it is thrown.
                try {
                    context.contentResolver.takePersistableUriPermission(uri, flags)
                } catch (e: SecurityException) {
                    logcat(LogPriority.ERROR, e)
                    context.toast(MR.strings.file_picker_uri_permission_unsupported)
                }

                UniFile.fromUri(context, uri)?.let {
                    storageDirPref.set(it.uri.toString())
                }
            }
        }
    }

    @Composable
    fun storageLocationText(
        storageDirPref: tachiyomi.core.common.preference.Preference<String>,
    ): String {
        val context = LocalContext.current
        val storageDir by storageDirPref.collectAsState()

        if (!storageDirPref.isSet()) {
            return stringResource(MR.strings.no_location_set)
        }

        return remember(storageDir) {
            val file = UniFile.fromUri(context, storageDir.toUri())
            file?.displayablePath
        } ?: stringResource(MR.strings.invalid_location, storageDir)
    }

    @Composable
    private fun getStorageLocationPref(
        storagePreferences: StoragePreferences,
    ): Preference.PreferenceItem.TextPreference {
        val context = LocalContext.current
        val indexing = LocalSettingsSearchIndexing.current
        val pickStorageLocation = if (indexing) {
            null
        } else {
            storageLocationPicker(storagePreferences.baseStorageDirectory())
        }

        return Preference.PreferenceItem.TextPreference(
            title = stringResource(MR.strings.pref_storage_location),
            searchId = "storage-location-picker",
            searchDescription = androidStringResource(R.string.settings_search_directory_terms),
            subtitle = if (indexing) null else storageLocationText(storagePreferences.baseStorageDirectory()),
            onClick = {
                try {
                    pickStorageLocation?.launch(null)
                } catch (e: ActivityNotFoundException) {
                    context.toast(MR.strings.file_picker_error)
                }
            },
        )
    }

    @Composable
    private fun getBackupAndRestoreGroup(backupPreferences: BackupPreferences): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow

        val indexing = LocalSettingsSearchIndexing.current
        val lastAutoBackup = if (indexing) 0L else backupPreferences.lastAutoBackupTimestamp().collectAsState().value
        val autoBackupError = if (indexing) "" else backupPreferences.autoBackupError().collectAsState().value

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_backup),
            preferenceItems = persistentListOf(
                // Manual actions
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(restorePreferenceKeyString),
                    searchId = "backup-and-restore-actions",
                    searchDescription = androidStringResource(R.string.settings_search_manual_backup_terms),
                ) {
                    QuickBackupCard(
                        onViewBackups = { navigator.push(BackupBrowserScreen()) },
                        onRestoreBackup = { navigator.push(RestoreBackupScreen(it.toString())) },
                        onCustomize = { navigator.push(CreateBackupScreen()) },
                    )
                },

                // Automatic backups
                Preference.PreferenceItem.ListPreference(
                    preference = backupPreferences.backupInterval(),
                    entries = persistentMapOf(
                        0 to stringResource(MR.strings.off),
                        6 to stringResource(MR.strings.update_6hour),
                        12 to stringResource(MR.strings.update_12hour),
                        24 to stringResource(MR.strings.update_24hour),
                        48 to stringResource(MR.strings.update_48hour),
                        168 to stringResource(MR.strings.update_weekly),
                    ),
                    title = stringResource(MR.strings.pref_backup_interval),
                    searchDescription = androidStringResource(R.string.settings_search_backup_interval_terms),
                    onValueChanged = {
                        BackupCreateJob.setupTask(context, it)
                        true
                    },
                ),
                Preference.PreferenceItem.InfoPreference(
                    stringResource(MR.strings.backup_info) +
                        "\n\n" +
                        listOfNotNull(
                            stringResource(MR.strings.last_auto_backup_info, relativeTimeSpanString(lastAutoBackup)),
                            autoBackupError.takeIf { it.isNotBlank() },
                        ).joinToString("\n"),
                ),
            ),
        )
    }

    @Composable
    private fun getDataGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val libraryPreferences = remember { Injekt.get<LibraryPreferences>() }

        val indexing = LocalSettingsSearchIndexing.current
        var cacheReadableSizeSema by remember { mutableIntStateOf(0) }
        val cacheSummary = if (indexing) {
            null
        } else {
            val size = remember(cacheReadableSizeSema) { Injekt.get<ChapterCache>().readableSize }
            stringResource(MR.strings.used_cache, size)
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_storage_usage),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(MR.strings.pref_storage_usage),
                ) {
                    BasePreferenceWidget(
                        subcomponent = {
                            StorageInfo(
                                modifier = Modifier.padding(horizontal = PrefsHorizontalPadding),
                            )
                        },
                    )
                },

                Preference.PreferenceItem.TextPreference(
                    title = stringResource(AYMR.strings.label_storage),
                    searchId = "manage-storage",
                    searchDescription = androidStringResource(R.string.settings_search_manage_storage_terms),
                    icon = Icons.Outlined.Storage,
                    onClick = {
                        navigator.push(StorageTab)
                    },
                ),

                Preference.PreferenceItem.TextPreference(
                    title = stringResource(AYMR.strings.pref_clear_chapter_cache),
                    searchId = "clear-reading-cache",
                    searchDescription = androidStringResource(R.string.settings_search_clear_cache_terms),
                    subtitle = cacheSummary,
                    onClick = {
                        scope.launchNonCancellable {
                            try {
                                val deletedFiles = Injekt.get<ChapterCache>().clear()
                                withUIContext {
                                    context.toast(context.stringResource(MR.strings.cache_deleted, deletedFiles))
                                    cacheReadableSizeSema++
                                }
                            } catch (e: Throwable) {
                                logcat(LogPriority.ERROR, e)
                                withUIContext { context.toast(MR.strings.cache_delete_error) }
                            }
                        }
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.autoClearItemCache(),
                    title = stringResource(AYMR.strings.pref_auto_clear_chapter_cache),
                ),
            ),
        )
    }

    @Composable
    private fun getExportGroup(): Preference.PreferenceGroup {
        val navigator = LocalNavigator.currentOrThrow
        var showDialog by remember { mutableStateOf(false) }
        var exportOptions by remember {
            mutableStateOf(
                ExportOptions(
                    includeTitle = true,
                    includeType = true,
                    includeAuthor = true,
                    includeArtist = true,
                ),
            )
        }

        val context = LocalContext.current
        val scope = rememberCoroutineScope()

        val saveFileLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/csv"),
        ) { uri ->
            uri?.let {
                scope.launch {
                    val favorites = kotlinx.coroutines.withContext(Dispatchers.IO) {
                        Injekt.get<GetAnimeFavorites>().await().map { it.toExportEntry() } +
                            Injekt.get<GetMangaFavorites>().await().map { it.toExportEntry() }
                    }
                    LibraryExporter.exportToCsv(
                        context = context,
                        uri = it,
                        favorites = favorites,
                        options = exportOptions,
                        onExportComplete = {
                            scope.launch(Dispatchers.Main) {
                                context.toast(MR.strings.library_exported)
                            }
                        },
                    )
                }
            }
        }

        if (showDialog) {
            ColumnSelectionDialog(
                options = exportOptions,
                onConfirm = { options ->
                    exportOptions = options
                    saveFileLauncher.launch("nyanime_library.csv")
                },
                onDismissRequest = { showDialog = false },
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.export),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.backup_complete_title),
                    searchId = "complete-library-backup",
                    searchDescription = androidStringResource(R.string.settings_search_complete_backup_terms),
                    subtitle = stringResource(MR.strings.backup_complete_description),
                    onClick = { navigator.push(CreateBackupScreen(completePreset = true)) },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.library_list),
                    searchId = "export-library-csv",
                    searchDescription = androidStringResource(R.string.settings_search_csv_terms),
                    onClick = { showDialog = true },
                ),
            ),
        )
    }

    @Composable
    private fun ColumnSelectionDialog(
        options: ExportOptions,
        onConfirm: (ExportOptions) -> Unit,
        onDismissRequest: () -> Unit,
    ) {
        var titleSelected by remember { mutableStateOf(options.includeTitle) }
        var typeSelected by remember { mutableStateOf(options.includeType) }
        var authorSelected by remember { mutableStateOf(options.includeAuthor) }
        var artistSelected by remember { mutableStateOf(options.includeArtist) }

        AlertDialog(
            onDismissRequest = onDismissRequest,
            title = {
                Text(text = stringResource(MR.strings.migration_dialog_what_to_include))
            },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = titleSelected,
                            onCheckedChange = { checked ->
                                titleSelected = checked
                                if (!checked) {
                                    authorSelected = false
                                    artistSelected = false
                                    typeSelected = false
                                }
                            },
                        )
                        Text(text = stringResource(MR.strings.title))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = typeSelected,
                            onCheckedChange = { typeSelected = it },
                            enabled = titleSelected,
                        )
                        Text(text = stringResource(AYMR.strings.type))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = authorSelected,
                            onCheckedChange = { authorSelected = it },
                            enabled = titleSelected,
                        )
                        Text(text = stringResource(MR.strings.author))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = artistSelected,
                            onCheckedChange = { artistSelected = it },
                            enabled = titleSelected,
                        )
                        Text(text = stringResource(MR.strings.artist))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onConfirm(
                            ExportOptions(
                                includeTitle = titleSelected,
                                includeType = typeSelected,
                                includeAuthor = authorSelected,
                                includeArtist = artistSelected,
                            ),
                        )
                        onDismissRequest()
                    },
                ) {
                    Text(text = stringResource(MR.strings.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRequest) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            },
        )
    }
}
