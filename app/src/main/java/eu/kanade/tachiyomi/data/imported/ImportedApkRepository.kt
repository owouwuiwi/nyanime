package eu.kanade.tachiyomi.data.imported

import android.content.Context
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.extension.ExtensionPackageArchive
import eu.kanade.tachiyomi.extension.ExtensionPackageConsent
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.anime.util.AnimeExtensionInstallReceiver
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.extension.manga.util.MangaExtensionInstallReceiver
import eu.kanade.tachiyomi.extension.manga.util.MangaExtensionLoader
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.catalogueRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import logcat.LogPriority
import mihon.domain.extension.anime.repository.AnimeExtensionStoreRepository
import mihon.domain.extensionrepo.manga.repository.MangaExtensionRepoRepository
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

@Serializable
data class ApkCatalogueResources(val iconUrl: String? = null)

@Serializable
data class ApkCatalogueEntry(
    val manifest: ExtensionPackageManifest,
    val url: String,
    val sha256: String,
    val signer: String,
    val repository: String = "",
    val resources: ApkCatalogueResources = ApkCatalogueResources(),
    val format: String = "",
    val requiresAndroid: Boolean = false,
) {
    val iconUrl: String? get() = resources.iconUrl?.takeIf(ExtensionPackageMetadata::validBundleUrl)
}

object ApkRevisionPolicy {
    fun accepts(entry: ApkCatalogueEntry, installed: ImportedApkRecord): Boolean =
        matchesInstalled(entry, installed) &&
            (
                !installed.manifest.isLayer ||
                    !entry.requiresAndroid &&
                    entry.manifest.preservesMangaLayerScope(installed.manifest)
                )

    fun requiresScopeReview(entry: ApkCatalogueEntry, installed: ImportedApkRecord): Boolean =
        matchesInstalled(entry, installed) &&
            installed.manifest.validMangaLayer() &&
            !installed.isShared &&
            installed.catalogueConsent == null &&
            !entry.requiresAndroid &&
            entry.signer in installed.publisherSigners &&
            entry.manifest.validMangaLayer() &&
            !entry.manifest.preservesMangaLayerScope(installed.manifest)

    fun matchesScopeApproval(
        entry: ApkCatalogueEntry,
        installed: ImportedApkRecord,
        approved: ApkCatalogueEntry?,
    ): Boolean = approved == entry && requiresScopeReview(entry, installed)

    private fun matchesInstalled(entry: ApkCatalogueEntry, installed: ImportedApkRecord): Boolean =
        installed.format == "apk" &&
            entry.manifest.packageName == installed.manifest.packageName &&
            (entry.signer in installed.publisherSigners || entry.signer in installed.publisherHistory) &&
            entry.repository == installed.repository &&
            entry.manifest.medium == installed.manifest.medium &&
            entry.manifest.versionCode > installed.manifest.versionCode &&
            ImportedApkRepository.compatible(entry.manifest, entry.format) &&
            (
                installed.manifest.knownSourceIds.isEmpty() ||
                    entry.manifest.preservesSourceIds(installed.manifest.knownSourceIds)
                )

    /** Catalogue presence alone NEVER grants permission to install a new source. */
    fun updates(
        entries: List<ApkCatalogueEntry>,
        installed: List<ImportedApkRecord>,
    ): List<ApkCatalogueEntry> = installed.mapNotNull { old ->
        entries.filter { accepts(it, old) }.maxByOrNull { it.manifest.versionCode }
    }
}

class ImportedApkRepository private constructor(private val context: Context) {
    init {
        RetiredDocumentData.cleanRegistry(context)
    }

    val storage = ImportedApkStorage(context)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val refreshMutex = Mutex()
    private val preferences = context.getSharedPreferences(ImportedApkLegacyState.CATALOGUE_PREFS, Context.MODE_PRIVATE)
    private val mutableEntries = MutableStateFlow(cachedEntries())
    val entries = mutableEntries.asStateFlow()
    private val mutableUnavailableRepositories = MutableStateFlow<Set<String>>(emptySet())
    val unavailableRepositories = mutableUnavailableRepositories.asStateFlow()
    private val mutableInstalled = MutableStateFlow(
        runCatching(storage::retireExploreFeeds).getOrElse { error ->
            logcat(LogPriority.WARN, error) { "Could not retire imported Explore feed add-ons" }
            storage.records()
        }.filterNot { it.manifest.isRetiredExploreFeed }
            .map { it.copy(trusted = ExtensionPackageConsent.trusted(it)) },
    )
    val installed = mutableInstalled.asStateFlow()
    private val mutableActiveMangaLayers = MutableStateFlow<List<ImportedApkRecord>>(emptyList())
    val activeMangaLayers = mutableActiveMangaLayers.asStateFlow()
    private val mutableLayerInventoryReady = MutableStateFlow(false)
    internal val layerInventoryReady = mutableLayerInventoryReady.asStateFlow()
    private val mutableProgress = MutableStateFlow<Pair<String, Float?>?>(null)
    val progress = mutableProgress.asStateFlow()
    private val network get() = Injekt.get<NetworkHelper>()
    private val anime get() = Injekt.get<AnimeExtensionManager>()
    private val manga get() = Injekt.get<MangaExtensionManager>()
    private val inventoryMutex = Mutex()
    private var inventoryRetry: kotlinx.coroutines.Job? = null

    init {
        val migration = context.getSharedPreferences(ImportedApkLegacyState.MIGRATION_PREFS, Context.MODE_PRIVATE)
        runCatching {
            val raw = migration.getString("pending", null) ?: return@runCatching
            require(raw.length <= 256 * 1024)
            val prepared = ExtensionPackageMetadata.json.parseToJsonElement(
                raw,
            ).jsonObject["prepared"]?.jsonArray.orEmpty()
            prepared.forEach { encoded ->
                val record = ExtensionPackageMetadata.json.decodeFromJsonElement<ImportedApkRecord>(encoded)
                if (record.format == "apk" &&
                    !record.manifest.isRetiredExploreFeed &&
                    storage.record(record.manifest.packageName) == null &&
                    !legacyPresent(record.manifest.packageName)
                ) {
                    storage.activate(record.copy(enabled = false, trusted = false))
                }
            }
        }
        migration.edit().remove("pending").apply()
        storage.pruneOnColdStart(emptyList())
        scope.launch(Dispatchers.IO) { reloadInstalled() }
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            object : android.content.BroadcastReceiver() {
                override fun onReceive(context: Context, intent: android.content.Intent) {
                    if (intent.action == android.content.Intent.ACTION_PACKAGE_REMOVED &&
                        intent.getBooleanExtra(android.content.Intent.EXTRA_REPLACING, false)
                    ) {
                        return
                    }
                    eu.kanade.tachiyomi.extension.ExtensionPackageDiscovery.invalidate()
                    scope.launch(Dispatchers.IO) { reloadInstalled() }
                }
            },
            android.content.IntentFilter().apply {
                addAction(android.content.Intent.ACTION_PACKAGE_ADDED)
                addAction(android.content.Intent.ACTION_PACKAGE_REPLACED)
                addAction(android.content.Intent.ACTION_PACKAGE_REMOVED)
                addDataScheme("package")
            },
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        scope.launch {
            eu.kanade.domain.extension.ExtensionCatalogueTrust(Injekt.get()).changes.drop(1).collect {
                reloadInstalled()
                eu.kanade.tachiyomi.data.addon.AddonRepository.get(context).registry.reload()
                Injekt.get<eu.kanade.tachiyomi.data.news.NewsRepository>().initialize()
                storage.records().filter { it.manifest.medium in setOf("anime", "manga") }.forEach {
                    notifyChanged(it)
                }
            }
        }
    }

    suspend fun reloadInstalled(): Unit = withContext(Dispatchers.IO) {
        inventoryMutex.withLock {
            storage.records().filter {
                it.isShared &&
                    eu.kanade.tachiyomi.extension.ExtensionPackageDiscovery.exists(context, it.manifest.packageName) ==
                    false
            }.forEach {
                storage.remove(it.manifest.packageName)
            }
            val records = eu.kanade.tachiyomi.extension.ExtensionPackageInventory.hosted(context, storage)
            mutableInstalled.value = records.map { it.copy(trusted = ExtensionPackageConsent.trusted(it)) }
            mutableActiveMangaLayers.value = mutableInstalled.value.filter(::verifiedMangaLayer)
            mutableLayerInventoryReady.value = true
            if (eu.kanade.tachiyomi.extension.ExtensionPackageDiscovery.unavailable.value &&
                inventoryRetry?.isActive != true
            ) {
                inventoryRetry = scope.launch(Dispatchers.IO) {
                    var retryDelay = 1_000L
                    while (eu.kanade.tachiyomi.extension.ExtensionPackageDiscovery.unavailable.value) {
                        kotlinx.coroutines.delay(retryDelay)
                        retryDelay = (retryDelay * 2).coerceAtMost(60_000)
                        eu.kanade.tachiyomi.extension.ExtensionPackageDiscovery.invalidate()
                        eu.kanade.tachiyomi.extension.ExtensionPackageDiscovery.retryFailed(context)
                        reloadInstalled()
                    }
                    Injekt.get<eu.kanade.tachiyomi.data.news.NewsRepository>().initialize()
                    eu.kanade.tachiyomi.data.addon.AddonRepository.get(context).registry.reload()
                    val native = eu.kanade.tachiyomi.extension.ExtensionPackageDiscovery.candidates(
                        context,
                        android.content.pm.PackageManager.GET_CONFIGURATIONS,
                        setOf("tachiyomi.animeextension", "tachiyomi.extension"),
                    )
                    native.forEach { info ->
                        if (info.reqFeatures.orEmpty().any { it.name == "tachiyomi.animeextension" }) {
                            AnimeExtensionInstallReceiver.notifyAdded(context, info.packageName)
                        } else {
                            MangaExtensionInstallReceiver.notifyAdded(context, info.packageName)
                        }
                    }
                }
            }
        }
    }

    private fun verifiedMangaLayer(record: ImportedApkRecord): Boolean =
        record.manifest.isLayer &&
            record.enabled &&
            !record.isShared &&
            record.catalogueConsent == null &&
            ExtensionPackageConsent.trusted(record) &&
            compatible(record.manifest, record.format) &&
            runCatching {
                ExtensionPackageArchive.verify(context, storage.file(record), record)
            }.isSuccess

    fun verifiedMangaLayerFile(record: ImportedApkRecord): File? {
        val name = record.manifest.packageName
        if (storage.record(name) != record || !verifiedMangaLayer(record)) return null
        return storage.file(record).takeIf { storage.record(name) == record }
    }

    private fun notifyChanged(record: ImportedApkRecord) {
        when (record.manifest.medium) {
            "anime" -> AnimeExtensionInstallReceiver.notifyAdded(context, record.manifest.packageName)
            "manga" -> MangaExtensionInstallReceiver.notifyAdded(context, record.manifest.packageName)
        }
    }

    suspend fun restoreDormant(record: ImportedApkRecord) = withContext(Dispatchers.IO) {
        storage.activate(record)
        reloadInstalled()
        notifyChanged(record)
    }

    suspend fun trustPackage(packageName: String, reviewed: ImportedApkRecord? = null): Unit = withContext(
        Dispatchers.IO,
    ) {
        val selected = installed.value.firstOrNull { it.manifest.packageName == packageName }
        check(reviewed == null || selected == reviewed) { "Extension changed after approval review" }
        if (selected == null) return@withContext
        val stored = storage.record(packageName)
        check(selected.isShared || stored?.copy(trusted = selected.trusted) == selected) {
            "Extension changed after approval review"
        }
        activateVerified(
            selected.copy(trusted = true, catalogueConsent = null, enabled = true),
            stored,
            preserveEnabled = false,
            requireUnchanged = true,
            approveConsent = true,
        )
    }

    suspend fun setAutomaticUpdates(packageName: String, enabled: Boolean) {
        withContext(Dispatchers.IO) { storage.setAutomaticUpdates(packageName, enabled) }
        reloadInstalled()
    }

    private fun cachedEntries(): List<ApkCatalogueEntry> = runCatching {
        ExtensionPackageMetadata.json.decodeFromString<List<ApkCatalogueEntry>>(
            preferences.getString("catalogue", "[]")!!,
        )
            .filter { it.format == "apk" && !it.manifest.isRetiredExploreFeed }
    }.getOrDefault(emptyList())

    suspend fun refresh(scheduleUpdates: Boolean = true): Boolean {
        val complete = refreshMutex.withLock {
            withContext(Dispatchers.IO) {
                if (Injekt.get<BasePreferences>().downloadedOnly().get()) return@withContext false
                val repositories = (
                    Injekt.get<AnimeExtensionStoreRepository>().getAll().map { it.indexUrl } +
                        Injekt.get<MangaExtensionRepoRepository>().getAll().map { it.baseUrl }
                    ).distinct()
                val all = mutableListOf<ApkCatalogueEntry>()
                val unavailable = mutableSetOf<String>()
                repositories.forEach { repository ->
                    try {
                        val url = if (repository.endsWith(".json")) {
                            repository
                        } else {
                            "${repository.trimEnd('/')}/index.json"
                        }
                        network.catalogueClient.newCall(catalogueRequest(url)).awaitSuccess().use { response ->
                            val bytes = response.body.byteStream().use { boundedRead(it, 4 * 1024 * 1024) }
                            val root = ExtensionPackageMetadata.json.parseToJsonElement(
                                bytes.decodeToString(),
                            ).jsonObject
                            ImportedApkLegacyState.cataloguePackages(root).forEach extensions@{ value ->
                                if (!value.isApkRecord()) return@extensions
                                val decoded = ExtensionPackageMetadata.json.decodeFromJsonElement<ApkCatalogueEntry>(
                                    value,
                                )
                                if (decoded.manifest.isRetiredExploreFeed) return@extensions
                                val entry = decoded.copy(repository = repository)
                                val digestPattern = Regex("[a-f0-9]{64}")
                                val validArtifact = entry.signer.matches(digestPattern) &&
                                    entry.sha256.matches(digestPattern)
                                if (entry.manifest.isLayer) {
                                    if (validArtifact &&
                                        !entry.requiresAndroid &&
                                        compatible(entry.manifest, entry.format) &&
                                        ExtensionPackageMetadata.validBundleUrl(entry.url)
                                    ) {
                                        all += entry
                                    }
                                    return@extensions
                                }
                                require(validArtifact)
                                require(ExtensionPackageMetadata.validBundleUrl(entry.url))
                                require(
                                    entry.manifest.schema ==
                                        if (entry.manifest.medium in
                                            setOf("addon", "guide", "tv", "news", "novel")
                                        ) {
                                            2
                                        } else {
                                            1
                                        },
                                )
                                if (!compatible(entry.manifest, entry.format) &&
                                    entry.manifest.medium !in setOf("addon", "guide", "tv", "novel")
                                ) {
                                    return@extensions
                                }
                                require(
                                    entry.manifest.medium != "addon" ||
                                        entry.manifest.addon?.valid() == true &&
                                        entry.manifest.hostVersions.valid,
                                )
                                require(entry.manifest.medium != "guide" || entry.manifest.guide?.valid() == true)
                                all += entry
                            }
                        }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (error: Exception) {
                        logcat(LogPriority.WARN, error) { "Extension catalogue refresh failed" }
                        unavailable += repository
                        // Retain only previously authenticated entries from this still-configured publisher.
                        all += entries.value.filter { it.repository == repository }
                    }
                }
                mutableUnavailableRepositories.value = unavailable.toSet()
                mutableEntries.value =
                    all.distinctBy { it.repository to Triple(it.manifest.packageName, it.sha256, it.signer) }
                val encoded = ExtensionPackageMetadata.json.encodeToString(mutableEntries.value)
                check(preferences.edit().putString("catalogue", encoded).commit())
                unavailable.isEmpty()
            }
        }
        // A Store refresh can discover a new version inside the periodic check window.
        // Apply those authenticated entries without downloading the catalogue a second time.
        if (scheduleUpdates && ApkRevisionPolicy.updates(entries.value, installed.value).isNotEmpty()) {
            scope.launch { runAutomaticUpdate(catalogueRefreshed = complete) }
        }
        return complete
    }

    suspend fun trusted(entry: ApkCatalogueEntry): Boolean {
        val configured = Injekt.get<AnimeExtensionStoreRepository>().getAll().any { it.indexUrl == entry.repository } ||
            Injekt.get<MangaExtensionRepoRepository>().getAll().any { it.baseUrl == entry.repository }
        return configured && compatible(entry.manifest, entry.format)
    }

    fun legacyPresent(packageName: String): Boolean =
        runCatching { context.packageManager.getPackageInfo(packageName, 0) }.isSuccess ||
            File(context.filesDir, "exts/$packageName.ext").exists()

    suspend fun prepare(entry: ApkCatalogueEntry): ImportedApkRecord = withContext(Dispatchers.IO) {
        check(trusted(entry) && !entry.requiresAndroid)
        require(ExtensionPackageMetadata.validBundleUrl(entry.url))
        val file = File.createTempFile("apk-download-", ".tmp", context.cacheDir)
        mutableProgress.value = entry.manifest.packageName to null
        try {
            network.catalogueClient.newCall(GET(entry.url)).awaitSuccess().use { response ->
                val total = response.body.contentLength()
                require(total <= eu.kanade.tachiyomi.extension.ExtensionPackageArchive.MAX_BYTES)
                response.body.byteStream().use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(32 * 1024)
                        var count = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            count += read
                            require(count <= eu.kanade.tachiyomi.extension.ExtensionPackageArchive.MAX_BYTES)
                            output.write(buffer, 0, read)
                            mutableProgress.value =
                                entry.manifest.packageName to if (total > 0) count.toFloat() / total else null
                        }
                    }
                }
            }
            val record = storage.stage(file, entry.signer, entry.sha256, entry.repository)
                .copy(catalogueConsent = storage.record(entry.manifest.packageName)?.catalogueConsent)
            require(record.manifest == entry.manifest) { "APK does not match the catalogue" }
            // Instantiate while the old package is still recoverable; IDs must match real source instances.
            record
        } finally {
            mutableProgress.value = null
            file.delete()
        }
    }

    /** Stage/authenticate a selected file without executing its code before confirmation. */
    suspend fun prepareLocal(uri: android.net.Uri): LocalApkImport = prepareLocal(uri, null)

    suspend fun prepareMangaPublisherMigration(packageName: String, uri: android.net.Uri): LocalApkImport =
        prepareLocal(uri, packageName)

    private suspend fun prepareLocal(
        uri: android.net.Uri,
        migrationPackage: String?,
    ): LocalApkImport = withContext(Dispatchers.IO) {
        val file = File.createTempFile("extension-import-", ".apk", context.cacheDir)
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw ApkImportException(ApkImportFailure.INVALID)
            input.use { source ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var bytes = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = source.read(buffer)
                        if (count < 0) break
                        bytes += count
                        require(bytes <= eu.kanade.tachiyomi.extension.ExtensionPackageArchive.MAX_BYTES)
                        output.write(buffer, 0, count)
                    }
                }
            }
            val apk = ExtensionPackageArchive.inspect(context, file)
            if (apk.requiresAndroid) throw ApkImportException(ApkImportFailure.SYSTEM_REQUIRED)
            val signer = eu.kanade.tachiyomi.extension.ExtensionPackageInspector.inspect(apk.info) { 0 }.signers.first()
            val manifest = apk.manifest
            if (!compatible(manifest)) throw ApkImportException(ApkImportFailure.INCOMPATIBLE)
            val previous = storage.record(manifest.packageName)
            val origin = if (migrationPackage != null) {
                Injekt.get<MangaExtensionRepoRepository>().getAll().filter {
                    it.signingKeyFingerprint.equals(signer, ignoreCase = true)
                }.map { it.baseUrl }.distinct().singleOrNull().orEmpty()
            } else {
                previous?.repository.orEmpty()
            }
            val record = storage.stage(
                file,
                signer,
                eu.kanade.tachiyomi.extension.ExtensionPackageArchive.sha256(file),
                origin,
            )
            if (migrationPackage != null) {
                if (migrationPackage != manifest.packageName ||
                    previous == null ||
                    !migrationMatches(previous, record)
                ) {
                    throw ApkImportException(ApkImportFailure.CHANGED)
                }
            } else if (!LocalApkImportPolicy.accepts(record, previous)) {
                throw ApkImportException(ApkImportFailure.CHANGED)
            }
            LocalApkImport(record, previous)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: ApkImportException) {
            throw error
        } catch (_: Exception) {
            throw ApkImportException(ApkImportFailure.INVALID)
        } finally {
            file.delete()
        }
    }

    fun canMigrateMangaPublisher(previous: ImportedApkRecord): Boolean =
        eligibleForPublisherMigration(previous) &&
            activeMangaLayers.value.any { layer ->
                layer.manifest.mangaLayer?.targets.orEmpty().any {
                    it.medium == "manga" &&
                        it.packageName == previous.manifest.packageName &&
                        it.sourceId in previous.manifest.knownSourceIds &&
                        it.signer !in previous.publisherHistory
                }
            }

    private fun eligibleForPublisherMigration(previous: ImportedApkRecord): Boolean =
        previous.format == "apk" &&
            previous.manifest.medium == "manga" &&
            previous.manifest.validSourceIdentities() &&
            !previous.isShared &&
            previous.publisherRollback == null &&
            ExtensionPackageConsent.trusted(previous)

    private fun migrationMatches(previous: ImportedApkRecord, next: ImportedApkRecord): Boolean =
        eligibleForPublisherMigration(previous) &&
            !legacyPresent(previous.manifest.packageName) &&
            next.format == "apk" &&
            next.manifest.medium == "manga" &&
            next.manifest.packageName == previous.manifest.packageName &&
            next.publisherSigners.size == 1 &&
            next.publisherSigners.none { it in previous.publisherHistory } &&
            (next.manifest.sources.isEmpty() || next.manifest.knownSourceIds == previous.manifest.knownSourceIds) &&
            activeMangaLayers.value.any { layer ->
                verifiedMangaLayerFile(layer) != null &&
                    layer.manifest.mangaLayer?.targets.orEmpty().any {
                        it.medium == "manga" &&
                            it.packageName == next.manifest.packageName &&
                            it.sourceId in previous.manifest.knownSourceIds &&
                            it.signer in next.publisherSigners &&
                            it.supports(next.manifest.versionCode)
                    }
            }

    /** Called only after confirmation. Preflight the source identities before changing the active pointer. */
    suspend fun activateMangaPublisherMigration(candidate: LocalApkImport) = withContext(Dispatchers.IO) {
        val previous = requireNotNull(candidate.previous)
        val next = candidate.record
        require(!ExtensionUsageSessions.busy.value && !eu.kanade.tachiyomi.data.addon.ImportedAddonRuntime.busy.value)
        require(storage.record(previous.manifest.packageName) == previous && migrationMatches(previous, next))
        val approved = next.copy(
            trusted = true,
            enabled = previous.enabled,
            automaticUpdates = previous.automaticUpdates,
        )
        val oldSources = ImportedApkLoader.instantiate(context, previous).map {
            it as eu.kanade.tachiyomi.source.CatalogueSource
        }
        val newSources = ImportedApkLoader.instantiate(context, approved).map {
            it as eu.kanade.tachiyomi.source.CatalogueSource
        }
        eu.kanade.tachiyomi.data.extensionstore.MangaMigrationRoutes.verify(
            oldSources,
            newSources,
            previous.manifest.knownSourceIds,
        )
        val actual = newSources.map { source ->
            ExtensionPackageSource(source.id, source.name, source.lang)
        }
        require(actual.map { it.id }.toSet() == previous.manifest.knownSourceIds)
        require(actual.size == previous.manifest.knownSourceIds.size)
        val replacement = if (approved.manifest.sources.isEmpty()) {
            approved.copy(manifest = approved.manifest.copy(sources = actual))
        } else {
            approved
        }
        require(!ExtensionUsageSessions.busy.value && !eu.kanade.tachiyomi.data.addon.ImportedAddonRuntime.busy.value)
        require(migrationMatches(previous, next))
        storage.switchMangaPublisher(previous, replacement)
        approveExecution(replacement)
        reloadInstalled()
        notifyChanged(replacement)
    }

    suspend fun rollbackMangaPublisher(packageName: String) = withContext(Dispatchers.IO) {
        require(!ExtensionUsageSessions.busy.value && !eu.kanade.tachiyomi.data.addon.ImportedAddonRuntime.busy.value)
        require(!legacyPresent(packageName))
        val current = requireNotNull(storage.record(packageName))
        val saved = requireNotNull(current.publisherRollback)
        val restored = saved.copy(trusted = true, catalogueConsent = null, enabled = current.enabled)
        storage.rollbackMangaPublisher(current, restored)
        approveExecution(restored)
        reloadInstalled()
        notifyChanged(restored)
    }

    suspend fun activateLocal(candidate: LocalApkImport) {
        if (ExtensionUsageSessions.busy.value || eu.kanade.tachiyomi.data.addon.ImportedAddonRuntime.busy.value) {
            throw ApkImportException(ApkImportFailure.BUSY)
        }
        if (!LocalApkImportPolicy.accepts(candidate.record, candidate.previous)) {
            throw ApkImportException(ApkImportFailure.CHANGED)
        }
        // This path follows explicit user confirmation for an exact verified package.
        // Approval applies only to this package; updates remain pinned to its signer and identity.
        activateVerified(candidate.record, candidate.previous, requireUnchanged = true, approveConsent = true)
    }

    private fun approveExecution(record: ImportedApkRecord) {
        eu.kanade.domain.extension.ExtensionExecutionTrust(Injekt.get()).approve(
            record.manifest.packageName,
            eu.kanade.domain.extension.ExtensionPackageMetadata(
                signers = record.publisherSigners,
                signerHistory = record.publisherHistory,
            ),
            record.repository,
            record.catalogueConsent,
        )
    }

    suspend fun activate(
        record: ImportedApkRecord,
        expected: ImportedApkRecord? = null,
        preserveEnabled: Boolean = true,
        requireUnchanged: Boolean = false,
    ) {
        check(
            trusted(
                ApkCatalogueEntry(
                    record.manifest,
                    "",
                    record.sha256,
                    record.signer,
                    record.repository,
                    format = record.format,
                ),
            ),
        )
        val previous = expected ?: storage.record(record.manifest.packageName)
        val metadata = eu.kanade.domain.extension.ExtensionPackageMetadata(
            signers = record.publisherSigners,
            signerHistory = record.publisherHistory,
        )
        val previouslyApproved = previous != null &&
            eu.kanade.tachiyomi.extension.ExtensionPackageConsent.trusted(previous) &&
            eu.kanade.tachiyomi.extension.ExtensionPackageChoice.samePublisher(
                previous.publisherSigners,
                eu.kanade.tachiyomi.extension.ExtensionPackageChoice.Candidate(
                    record.file,
                    record.manifest.versionCode,
                    record.publisherSigners,
                    record.publisherHistory,
                ),
            )
        check(
            previouslyApproved ||
                eu.kanade.domain.extension.ExtensionExecutionTrust(Injekt.get())
                    .permits(record.manifest.packageName, metadata),
        ) { "Execution consent required" }
        activateVerified(record, expected, preserveEnabled, requireUnchanged)
    }

    private suspend fun activateVerified(
        record: ImportedApkRecord,
        expected: ImportedApkRecord?,
        preserveEnabled: Boolean = true,
        requireUnchanged: Boolean = false,
        approveConsent: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        check(!requireUnchanged && expected == null || storage.record(record.manifest.packageName) == expected) {
            "Extension was removed or changed before activation"
        }
        val system = runCatching {
            context.packageManager.getPackageInfo(
                record.manifest.packageName,
                eu.kanade.tachiyomi.extension.ExtensionPackageArchive.FLAGS,
            )
        }.getOrNull()
        if (approveConsent && record.isShared) {
            val source = checkNotNull(system?.applicationInfo?.sourceDir)
            check(eu.kanade.tachiyomi.extension.ExtensionPackageArchive.sha256(File(source)) == record.sha256) {
                "Android extension changed after approval review"
            }
        }
        system?.let { info ->
            val metadata = eu.kanade.tachiyomi.extension.ExtensionPackageInspector.inspect(info) { 0 }
            require(
                eu.kanade.tachiyomi.extension.ExtensionPackageChoice.samePublisher(
                    metadata.signers,
                    eu.kanade.tachiyomi.extension.ExtensionPackageChoice.Candidate(
                        record.file,
                        record.manifest.versionCode,
                        record.publisherSigners,
                        record.publisherHistory,
                    ),
                ),
            )
            require(record.manifest.versionCode >= androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info))
        }
        val approved = record.copy(trusted = true)
        if (record.manifest.isLayer) {
            require(!record.isShared && record.catalogueConsent == null)
            require(!legacyPresent(record.manifest.packageName))
            if (!approveConsent) {
                require(
                    expected != null &&
                        record.repository == expected.repository &&
                        record.manifest.preservesMangaLayerScope(expected.manifest),
                ) { "Layer scope requires direct approval" }
            }
        }
        val sources = ImportedApkLoader.instantiate(context, approved)
        if (record.manifest.medium == "tv") {
            Injekt.get<eu.kanade.tachiyomi.data.tv.TvServices>().validatePackage(context, approved)
        }
        if (record.manifest.medium == "news") {
            val info = eu.kanade.tachiyomi.extension.ExtensionPackageArchive.inspect(
                context,
                storage.file(approved),
            ).info
            Injekt.get<eu.kanade.tachiyomi.data.news.NewsRepository>().registry.preflight(info)
        }
        val discovered = sources.mapNotNull {
            when (it) {
                is eu.kanade.tachiyomi.animesource.AnimeSource -> ExtensionPackageSource(it.id, it.name, it.lang)
                is eu.kanade.tachiyomi.source.CatalogueSource -> ExtensionPackageSource(it.id, it.name, it.lang)
                else -> null
            }
        }
        val verified = if (record.format == "apk" && record.manifest.sources.isEmpty() && discovered.isNotEmpty()) {
            approved.copy(manifest = approved.manifest.copy(sources = discovered))
        } else {
            approved
        }
        // Immutable files and pointer verification remain on IO. A session opening during
        // preflight defers activation; already created sources keep their immutable version.
        run {
            check(
                !ExtensionUsageSessions.busy.value && !eu.kanade.tachiyomi.data.addon.ImportedAddonRuntime.busy.value,
            ) {
                "Update deferred during playback or reading"
            }
            check(!requireUnchanged && expected == null || storage.record(record.manifest.packageName) == expected) {
                "Extension was removed or changed while preparing the update"
            }
            storage.activate(
                verified.copy(
                    automaticUpdates = expected?.automaticUpdates ?: record.automaticUpdates,
                    catalogueConsent = record.catalogueConsent,
                    enabled = if (preserveEnabled) {
                        storage.record(record.manifest.packageName)?.enabled ?: record.enabled
                    } else {
                        record.enabled
                    },
                ),
                approveLayerScope = approveConsent,
                expected = expected,
                requireUnchanged = requireUnchanged || expected != null,
            )
            if (approveConsent) approveExecution(verified)
            reloadInstalled()
            if (record.manifest.medium in setOf("addon", "guide", "tv")) {
                // The generic addon runtime observes this registry; no source manager is notified.
            } else if (record.manifest.medium == "anime") {
                AnimeExtensionInstallReceiver.notifyAdded(context, record.manifest.packageName)
            } else if (record.manifest.medium == "manga") {
                MangaExtensionInstallReceiver.notifyAdded(context, record.manifest.packageName)
            }
        }
    }

    fun remove(packageName: String) {
        if (ExtensionUsageSessions.busy.value || eu.kanade.tachiyomi.data.addon.ImportedAddonRuntime.busy.value) return
        if (storage.record(packageName)?.manifest?.medium ==
            "addon"
        ) {
            eu.kanade.tachiyomi.data.addon.ImportedAddonRuntime.stop(context, packageName)
        }
        val medium = storage.record(packageName)?.manifest?.medium
        storage.remove(packageName)
        mutableActiveMangaLayers.value = mutableActiveMangaLayers.value.filterNot {
            it.manifest.packageName == packageName
        }
        mutableInstalled.value = storage.records().filterNot { it.manifest.isRetiredExploreFeed }
            .map { it.copy(trusted = ExtensionPackageConsent.trusted(it)) }
        scope.launch { reloadInstalled() }
        if (medium == "anime") AnimeExtensionInstallReceiver.notifyRemoved(context, packageName)
        if (medium == "manga") MangaExtensionInstallReceiver.notifyRemoved(context, packageName)
    }

    suspend fun setEnabled(
        packageName: String,
        enabled: Boolean,
        expected: ImportedApkRecord? = null,
        stillRequested: () -> Boolean = { true },
    ) = withContext(Dispatchers.IO) {
        check(!ExtensionUsageSessions.busy.value && !eu.kanade.tachiyomi.data.addon.ImportedAddonRuntime.busy.value) {
            "Close playback or reading before changing extensions"
        }
        val previous = requireNotNull(storage.record(packageName))
        check(stillRequested() && (expected == null || previous == expected.copy(trusted = previous.trusted))) {
            "Source activation changed or was cancelled"
        }
        if (previous.enabled == enabled) return@withContext
        // Validate before enabling; failed factories leave the disabled package intact.
        if (enabled) ImportedApkLoader.instantiate(context, previous)
        withContext(Dispatchers.Main.immediate) {
            check(
                !ExtensionUsageSessions.busy.value &&
                    !eu.kanade.tachiyomi.data.addon.ImportedAddonRuntime.busy.value &&
                    storage.record(packageName) == previous &&
                    stillRequested(),
            )
            val changed = storage.setEnabled(packageName, enabled, expected = previous)
            reloadInstalled()
            if (changed.manifest.medium == "addon") {
                if (!enabled) eu.kanade.tachiyomi.data.addon.ImportedAddonRuntime.stop(context, packageName)
            } else if (changed.manifest.isLayer || changed.manifest.medium in setOf("guide", "tv")) {
                // No source registrations belong to guide providers.
            } else if (changed.manifest.medium == "anime") {
                AnimeExtensionInstallReceiver.notifyAdded(context, packageName)
            } else if (changed.manifest.medium == "manga") {
                MangaExtensionInstallReceiver.notifyAdded(context, packageName)
            }
        }
    }

    internal suspend fun runAutomaticUpdate(catalogueRefreshed: Boolean? = null) {
        val complete = try {
            updateInstalled(catalogueRefreshed = catalogueRefreshed)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            logcat(LogPriority.WARN, error) { "Automatic update for imported extensions deferred" }
            false
        }
        if (!complete) ExtensionUsageSessions.retry(context)
    }

    // Compatibility entry point. All imported formats share the Store coordinator.
    suspend fun updateInstalled(force: Boolean = false, catalogueRefreshed: Boolean? = null): Boolean =
        eu.kanade.tachiyomi.data.extensionstore.ExtensionStoreRepository.get(context)
            .checkImportedUpdates(force, catalogueRefreshed)

    companion object {
        @Volatile private var instance: ImportedApkRepository? = null
        fun get(context: Context): ImportedApkRepository = instance ?: synchronized(this) {
            instance ?: ImportedApkRepository(context.applicationContext).also { instance = it }
        }

        fun compatible(m: ExtensionPackageManifest, format: String = "apk"): Boolean =
            format == "apk" &&
                m.hostVersions.supports(eu.kanade.tachiyomi.BuildConfig.VERSION_CODE.toLong()) &&
                when (m.medium) {
                    ExtensionPackageManifest.MANGA_LAYER, ExtensionPackageManifest.LAYER -> m.validMangaLayer()
                    "novel" -> it.lorelore.nyanime.novel.source.NovelSourcePackages.compatible(m)
                    "news" -> m.schema == 2 && m.extensionLib == 1.0 && m.entryPoints.size == 1
                    "tv" ->
                        m.schema == 2 &&
                            m.extensionLib == 1.0 &&
                            m.entryPoints.size == 1 &&
                            m.validSourceIdentities()
                    "guide" -> m.schema == 2 && m.extensionLib == 1.0 && m.guide?.valid() == true
                    "addon" ->
                        m.schema == 2 &&
                            m.extensionLib in listOf(1.0, 2.0) &&
                            m.addon?.valid() == true &&
                            m.addon.api.toDouble() == m.extensionLib
                    "anime" -> m.extensionLib in listOf(14.0, 16.0, 17.0)
                    "manga" -> m.extensionLib in MangaExtensionLoader.SUPPORTED_LIB_VERSIONS
                    else -> false
                }

        fun boundedRead(input: java.io.InputStream, limit: Int): ByteArray {
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                require(output.size() + read <= limit)
                output.write(buffer, 0, read)
            }
            return output.toByteArray()
        }
    }
}
