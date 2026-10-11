package eu.kanade.tachiyomi.data.extensionstore

import android.content.Context
import android.content.pm.PackageInfo
import androidx.core.content.pm.PackageInfoCompat
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.extension.ExtensionExecutionTrust
import eu.kanade.tachiyomi.data.addon.ImportedAddonRuntime
import eu.kanade.tachiyomi.data.news.NewsRepository
import eu.kanade.tachiyomi.data.imported.ApkCatalogueEntry
import eu.kanade.tachiyomi.data.imported.ExtensionUsageSessions
import eu.kanade.tachiyomi.data.imported.ApkRevisionPolicy
import eu.kanade.tachiyomi.data.imported.ImportedApkUpdateSchedule
import eu.kanade.tachiyomi.extension.ExtensionPackageArchive
import eu.kanade.tachiyomi.extension.ExtensionPackageConsent
import eu.kanade.tachiyomi.extension.ExtensionPackageInspector
import eu.kanade.tachiyomi.extension.InstallStep
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.util.UUID

/** Application lifetime: changing screens cannot cancel extension downloads. */
class ExtensionStoreRepository private constructor(private val context: Context) {
    val imported = eu.kanade.tachiyomi.data.imported.ImportedApkRepository.get(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val anime = Injekt.get<AnimeExtensionManager>()
    private val manga = Injekt.get<MangaExtensionManager>()
    val news = Injekt.get<NewsRepository>()
    val addons = eu.kanade.tachiyomi.data.addon.AddonRepository.get(context)
    private val operations = StoreInstallCoordinator(scope)
    private val status = ExtensionInstallStatusStore(context)
    internal val androidRequired = status.androidRequired
    internal val installOutcomes = status.outcomes
    private val mutableSteps = MutableStateFlow(status.read())
    val steps = mutableSteps.asStateFlow()
    private val mutableProgress = MutableStateFlow<Map<String, Float?>>(emptyMap())
    val progress = mutableProgress.asStateFlow()
    private val packageInstaller = ExtensionPackageInstaller(context, imported)
    // Captured at process startup. Live attempts are reconciled only by their installer result.
    private val interruptedInstalls = status.pendingInstalls().associateBy { it.packageName }.toMutableMap()
    private val activeAndroidAttempts = mutableSetOf<String>()

    fun preferredMode(entry: StoreEntry): StoreInstallMode = preferredStoreInstallMode(
        entry,
        androidRequired.value[entry.packageName]?.matches(entry) == true,
    )
    suspend fun automaticUpdates(
        entry: StoreEntry,
        enabled: Boolean,
    ) {
        imported.setAutomaticUpdates(entry.packageName, enabled)
        if (enabled) scheduleImportedUpdates()
    }
    data class UpdateOrigin(val url: String, val label: String, val signer: String)
    fun updateOrigins(entry: StoreEntry): List<UpdateOrigin> {
        val signers = entry.importedRecord?.publisherHistory ?: entry.installedMetadata?.signerHistory.orEmpty()
        if (signers.isEmpty()) return emptyList()
        val candidates = StoreCatalogue.anime(emptyList(), emptyList(), anime.availableExtensionsFlow.value) +
            StoreCatalogue.manga(emptyList(), emptyList(), manga.availableExtensionsFlow.value) +
            StoreCatalogue.news(emptyList(), news.catalogue.state.value.entries, emptyList()) +
            StoreCatalogue.addons(emptyList(), addons.catalogue.state.value.entries, emptyList()) +
            ApkStoreCatalogue.entries(imported.entries.value, emptyList(), emptyList(), emptyList())
        return candidates.filter {
            it.packageName == entry.packageName &&
                it.medium == entry.medium &&
                it.candidateSigner in signers &&
                (it.candidateVersion ?: 0) >= (entry.installedVersion ?: 0) &&
                it.candidateUrl != null &&
                it.addonHostCompatible
        }
            .mapNotNull { candidate ->
                candidate.repository?.let {
                    UpdateOrigin(it, candidate.repositoryName ?: it, requireNotNull(candidate.candidateSigner))
                }
            }.distinctBy { it.url to it.signer }
    }

    suspend fun associateOrigin(entry: StoreEntry, choice: UpdateOrigin) = kotlinx.coroutines.withContext(
        Dispatchers.IO,
    ) {
        require(choice in updateOrigins(entry))
        val previous = requireNotNull(imported.storage.record(entry.packageName))
        require(
            previous.sha256 == entry.importedRecord?.sha256 &&
                eu.kanade.tachiyomi.extension.ExtensionPackageConsent.trusted(previous),
        )
        require(choice.signer in previous.publisherHistory)
        // Explicit association changes only the update route; verified publisher identity stays pinned.
        imported.storage.activate(
            previous.copy(repository = choice.url, catalogueConsent = null),
            expected = previous,
            requireUnchanged = true,
        )
        imported.reloadInstalled()
        withContext(Dispatchers.Main.immediate) { refresh(force = true) }
    }

    private val mutableRefreshing = MutableStateFlow(true)
    val refreshing = mutableRefreshing.asStateFlow()
    private val mutableFailed = MutableStateFlow(false)
    val failed = mutableFailed.asStateFlow()
    private var refreshJob: Job? = null
    private var lastRefresh = 0L
    private var bulkJob: Job? = null

    private val importedRepositories = imported.installed.map { installed ->
        installed.filter { !it.isShared && it.repository.isNotBlank() }.associate { it.manifest.packageName to it.repository }
    }.distinctUntilChanged()
    private val animeEntries =
        combine(
            anime.installedExtensionsFlow,
            anime.untrustedExtensionsFlow,
            anime.availableExtensionsFlow,
            importedRepositories,
            StoreCatalogue::anime,
        )
    private val mangaEntries =
        combine(
            manga.installedExtensionsFlow,
            manga.untrustedExtensionsFlow,
            manga.availableExtensionsFlow,
            importedRepositories,
            StoreCatalogue::manga,
        )
    private val newsEntries =
        combine(news.registry.state, news.catalogue.state) { installed, catalogue ->
            StoreCatalogue.news(
                installed,
                catalogue.entries.filter {
                    it.repository !in catalogue.unavailable
                },
                news.catalogue.availableFor(installed, catalogue),
            )
        }
    private val addonEntries = combine(addons.registry.state, addons.catalogue.state) { installed, catalogue ->
        StoreCatalogue.addons(
            installed,
            catalogue.entries.filter { it.repository !in catalogue.unavailable },
            addons.catalogue.availableFor(installed, catalogue),
        )
    }
    private val apkEntries = combine(
        imported.entries,
        imported.installed,
        anime.installedExtensionsFlow,
        manga.installedExtensionsFlow,
        ApkStoreCatalogue::entries,
    )
    private val inventory = combine(animeEntries, mangaEntries, newsEntries, addonEntries, apkEntries) {
            a,
            m,
            n,
            d,
            r,
        ->
        val local = (a + m + n + d).groupBy { it.packageName }
        val hosted = r.mapNotNull { record ->
            val other = local[record.packageName].orEmpty().firstOrNull()
            if (record.privateOnly) return@mapNotNull record.takeIf { other == null || record.installed }
            if (other != null &&
                (other.installedVersion ?: 0) > (record.installedVersion ?: 0) &&
                other.installedMetadata?.let { metadata ->
                    record.importedRecord?.let { old ->
                        eu.kanade.tachiyomi.extension.ExtensionPackageChoice.samePublisher(
                            old.publisherSigners,
                            eu.kanade.tachiyomi.extension.ExtensionPackageChoice.Candidate(
                                other.id,
                                other.installedVersion ?: 0,
                                metadata.signers,
                                metadata.signerHistory,
                            ),
                        )
                    }
                } == true
            ) {
                other
            } else if (other != null &&
                other.candidateVersion != null &&
                record.importedRecord?.trusted == true &&
                other.candidateSigner in record.importedRecord.publisherHistory &&
                other.repository == record.repository &&
                other.candidateVersion!! > maxOf(record.installedVersion ?: 0, record.candidateVersion ?: 0)
            ) {
                other.copy(
                    id = record.id,
                    installed = record.installed,
                    importedRecord = record.importedRecord,
                    anime = record.anime,
                    manga = record.manga,
                    action = StoreAction.UPDATE,
                )
            } else {
                record
            }
        }
        val hostedSources = hosted.filterNot { it.privateOnly }.map { it.packageName }.toSet()
        ((a + m + n + d).filterNot { it.packageName in hostedSources } + hosted)
            .sortedWith(compareBy<StoreEntry> { !it.ready }.thenBy { it.name.lowercase() }.thenBy { it.id })
    }.flowOn(Dispatchers.Default)
    val entries = inventory.stateIn(scope, SharingStarted.Eagerly, emptyList())

    init {
        scope.launch {
            eu.kanade.domain.extension.ExtensionCatalogueTrust(Injekt.get()).changes.collect {
                if (it.isNotEmpty()) scheduleImportedUpdates()
            }
        }
        scope.launch(Dispatchers.IO) {
            listOf(
                java.io.File(context.filesDir, "extension-store/prepared.apk"),
                java.io.File(context.filesDir, "extension-store/prepared.part"),
                java.io.File(context.noBackupFilesDir, "extension-store-replacement.json"),
                java.io.File(context.noBackupFilesDir, "extension-store-replacement.json.bak"),
            ).forEach { it.delete() }
        }
        scope.launch {
            combine(entries, status.bridgeInstalls) { current, approvals -> current to approvals.values }
                .collect { (current, approvals) ->
                    for (plan in approvals) {
                        if (System.currentTimeMillis() - plan.createdAt > BRIDGE_APPROVAL_LIFETIME) {
                            kotlinx.coroutines.withContext(Dispatchers.IO) { status.clearBridgeApproval(plan) }
                            continue
                        }
                        val base = current.firstOrNull(plan::matches) ?: continue
                        installApprovedBridges(base, plan, current)
                    }
                }
        }
    }

    private suspend fun installApprovedBridges(base: StoreEntry, plan: ApprovedBridgeInstall, current: List<StoreEntry>) {
        val compatible = plan.compatibleBridges(base, current).associateBy { it.packageName }
        for (candidate in plan.bridges) {
            if (status.bridgeInstalls.value[plan.basePackage] != plan) break
            val name = candidate.manifest.packageName
            val job = compatible[name]?.let { install(it, StoreInstallMode.PRIVATE, individualConsent = true) }
            if (job != null) {
                job.join()
            } else if (entries.value.none { it.packageName == name && it.installed } &&
                steps.value[name] !in setOf(InstallStep.Pending, InstallStep.Downloading, InstallStep.Installing)
            ) {
                setInstallState(name, InstallStep.Error, outcome = StoreInstallOutcome.FAILED)
            }
        }
        kotlinx.coroutines.withContext(Dispatchers.IO) { status.clearBridgeApproval(plan) }
    }

    private val automaticLock = kotlinx.coroutines.sync.Mutex()
    suspend fun checkImportedUpdates(force: Boolean = false, catalogueRefreshed: Boolean? = null): Boolean =
        withContext(Dispatchers.Main.immediate) { runImportedUpdateCheck(force, catalogueRefreshed) }

    private suspend fun runImportedUpdateCheck(force: Boolean, catalogueRefreshed: Boolean?): Boolean = automaticLock.withLock {
        if (Injekt.get<BasePreferences>().downloadedOnly().get()) return@withLock true
        val preferences = context.getSharedPreferences("extension_package_updates_v1", Context.MODE_PRIVATE)
        val checked = preferences.getLong("checked", 0)
        val now = System.currentTimeMillis()
        val cached = inventory.first()
        val plan = ImportedApkUpdateSchedule.plan(now, checked, cached.any(::canAutomaticallyUpdate), force, catalogueRefreshed)
        if (plan == ImportedApkUpdateSchedule.Plan.IDLE) return@withLock true
        if (updatesDeferred()) return@withLock false

        val refreshed = plan == ImportedApkUpdateSchedule.Plan.REFRESH
        val snapshot = if (refreshed) {
            refresh(force = true, scheduleAutomatic = false)
            refreshJob?.join()
            inventory.first()
        } else {
            cached
        }
        var complete = snapshot.none { ImportedExtensionUpdates.updatesEnabled(it) && allCataloguesUnavailable(it) }
        for (entry in snapshot.filter(::canAutomaticallyUpdate).sortedBy { it.privateOnly }) {
            if (updatesDeferred()) return@withLock false
            if (catalogueUnavailable(entry)) {
                complete = false
                continue
            }
            val operation = install(entry, StoreInstallMode.PRIVATE, automatic = true)
            if (operation == null) {
                complete = false
                continue
            }
            operation.join()
            if (steps.value[entry.packageName] != InstallStep.Installed) complete = false
        }
        if (complete && (refreshed || catalogueRefreshed == true)) preferences.edit().putLong("checked", now).apply()
        complete
    }

    private fun canAutomaticallyUpdate(entry: StoreEntry): Boolean =
        ImportedExtensionUpdates.eligible(entry) && androidRequired.value[entry.packageName]?.matches(entry) != true

    private fun updatesDeferred() = ExtensionUsageSessions.busy.value || ImportedAddonRuntime.busy.value

    private fun catalogueUnavailable(entry: StoreEntry): Boolean = entry.repository in when {
        entry.packageCandidate != null -> imported.unavailableRepositories.value
        else -> standardUnavailableRepositories(entry)
    }

    private fun allCataloguesUnavailable(entry: StoreEntry): Boolean =
        entry.repository in imported.unavailableRepositories.value &&
            (entry.privateOnly || entry.repository in standardUnavailableRepositories(entry))

    private fun standardUnavailableRepositories(entry: StoreEntry): Set<String> = when (entry.medium) {
        StoreMedium.ANIME -> anime.unavailableRepositories
        StoreMedium.MANGA -> manga.unavailableRepositories
        StoreMedium.NEWS -> news.catalogue.state.value.unavailable
        StoreMedium.ADDON -> addons.catalogue.state.value.unavailable
        else -> imported.unavailableRepositories.value
    }

    internal fun scheduleImportedUpdates(catalogueRefreshed: Boolean? = null) {
        scope.launch {
            val complete = try {
                checkImportedUpdates(catalogueRefreshed = catalogueRefreshed)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                false
            }
            if (!complete) ExtensionUsageSessions.retry(context)
        }
    }

    fun resume() {
        scope.launch {
            val interrupted = interruptedInstalls.values.filterNot(::hasAttachedAndroidInstaller)
            interrupted.forEach { pending ->
                interruptedInstalls.remove(pending.packageName)
                if (pending.mode == StoreInstallMode.SYSTEM) {
                    finishAndroidInstallation(pending, AndroidStoreInstallResult.UNKNOWN, recovering = true)
                } else {
                    val installed = withContext(Dispatchers.IO) {
                        imported.storage.record(pending.packageName)?.let { record ->
                            record.manifest.versionCode >= pending.version && ExtensionPackageConsent.trusted(record)
                        } == true
                    }
                    completePendingInstall(pending, installed)
                }
            }
            reloadInventory()
        }
        refresh()
    }

    internal fun attachAndroidInstaller(packageName: String, attemptId: String): Boolean {
        val pending = status.pendingInstall(packageName) ?: return false
        if (pending.androidAttempt != attemptId || pending.mode != StoreInstallMode.SYSTEM) return false
        activeAndroidAttempts.add(attemptId)
        interruptedInstalls.remove(packageName)
        return true
    }

    internal fun androidInstallationFinished(packageName: String, attemptId: String, result: AndroidStoreInstallResult) {
        scope.launch {
            try {
                val pending = status.pendingInstall(packageName)?.takeIf { it.androidAttempt == attemptId } ?: return@launch
                finishAndroidInstallation(pending, result)
                reloadInventory()
            } finally {
                activeAndroidAttempts.remove(attemptId)
            }
        }
    }

    private suspend fun finishAndroidInstallation(
        pending: PendingStoreInstall,
        result: AndroidStoreInstallResult,
        recovering: Boolean = false,
    ) {
        val installed = when (result) {
            AndroidStoreInstallResult.ACCEPTED, AndroidStoreInstallResult.UNKNOWN -> withTimeoutOrNull(ANDROID_REGISTRATION_TIMEOUT_MS) {
                var info = verifiedSystemPackage(pending)
                while (info == null) {
                    delay(ANDROID_REGISTRATION_POLL_MS)
                    info = verifiedSystemPackage(pending)
                }
                info
            }
            AndroidStoreInstallResult.CANCELLED, AndroidStoreInstallResult.FAILED -> null
        }
        if (status.pendingInstall(pending.packageName) != pending ||
            recovering && hasAttachedAndroidInstaller(pending)
        ) return
        if (installed != null) {
            withContext(Dispatchers.IO) {
                // A same-file conversion keeps private preferences and its catalogue association.
                val old = imported.storage.record(pending.packageName)?.takeIf { !it.isShared && it.format == "apk" }
                val source = installed.applicationInfo?.sourceDir
                if (old != null && source != null &&
                    runCatching { ExtensionPackageArchive.sha256(File(source)) == old.sha256 }.getOrDefault(false)
                ) {
                    runCatching {
                        imported.storage.activate(old.copy(isShared = true), expected = old, requireUnchanged = true)
                    }
                }
            }
        }
        val cancelled = result == AndroidStoreInstallResult.CANCELLED || result == AndroidStoreInstallResult.UNKNOWN
        completePendingInstall(pending, installed != null, cancelled)
    }

    private fun hasAttachedAndroidInstaller(pending: PendingStoreInstall): Boolean =
        pending.androidAttempt?.let(activeAndroidAttempts::contains) == true

    private suspend fun verifiedSystemPackage(pending: PendingStoreInstall): PackageInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val info = context.packageManager.getPackageInfo(pending.packageName, ExtensionPackageArchive.FLAGS)
            info.takeIf {
                PackageInfoCompat.getLongVersionCode(it) >= pending.version &&
                    ExtensionExecutionTrust(Injekt.get()).permits(
                        pending.packageName,
                        ExtensionPackageInspector.inspect(it) { 0 },
                    )
            }
        }.getOrNull()
    }

    private suspend fun completePendingInstall(pending: PendingStoreInstall, installed: Boolean, cancelled: Boolean = false) {
        if (status.pendingInstall(pending.packageName) != pending) return
        val bridgeApproval = status.bridgeInstalls.value[pending.packageName]
        if (!installed && bridgeApproval != null) {
            withContext(Dispatchers.IO) { status.clearBridgeApproval(bridgeApproval) }
        }
        if (status.pendingInstall(pending.packageName) != pending) return
        val packageName = pending.packageName
        when {
            installed -> setInstallState(packageName, InstallStep.Installed)
            cancelled -> setInstallState(packageName, InstallStep.Idle, outcome = StoreInstallOutcome.ANDROID_CANCELLED)
            else -> setInstallState(packageName, InstallStep.Error, outcome = StoreInstallOutcome.FAILED)
        }
    }

    private suspend fun reloadInventory() = withContext(Dispatchers.IO) {
        try {
            imported.reloadInstalled()
            news.initialize()
            addons.registry.reload()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            mutableFailed.value = true
        }
    }

    private fun setInstallState(
        packageName: String,
        step: InstallStep,
        version: Long? = null,
        mode: StoreInstallMode? = null,
        outcome: StoreInstallOutcome? = null,
        androidAttempt: String? = null,
    ) {
        status.set(packageName, step, version, mode, outcome, androidAttempt)
        mutableSteps.update { it + (packageName to step) }
    }

    fun onCataloguesChanged() {
        scope.launch {
            // A refresh that started before import may be using the old catalogue list.
            refreshJob?.join()
            refresh(force = true)
        }
    }

    fun refresh(force: Boolean = false, scheduleAutomatic: Boolean = true) {
        if (refreshJob?.isActive == true) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (!force && lastRefresh > 0 && now - lastRefresh < 5_000) return
        if (Injekt.get<BasePreferences>().downloadedOnly().get()) {
            mutableRefreshing.value = false
            return
        }
        lastRefresh = now
        refreshJob = scope.launch {
            mutableRefreshing.value = true
            mutableFailed.value = false
            try {
                supervisorScope {
                    listOf<suspend () -> Unit>(
                        { anime.findAvailableExtensions() },
                        { manga.findAvailableExtensions() },
                        { news.catalogue.refresh() },
                        { addons.catalogue.refresh() },
                        { imported.refresh(scheduleUpdates = false) },
                    ).map { operation ->
                        async(Dispatchers.IO) {
                            try {
                                operation()
                            } catch (
                                cancel: CancellationException,
                            ) {
                                throw cancel
                            } catch (_: Exception) {
                                mutableFailed.value = true
                            }
                        }
                    }.awaitAll()
                }
                if (news.catalogue.state.value.unavailable.isNotEmpty() ||
                    addons.catalogue.state.value.unavailable.isNotEmpty()
                ) {
                    mutableFailed.value = true
                }
            } finally {
                mutableRefreshing.value = false
            }
            if (scheduleAutomatic) scheduleImportedUpdates(catalogueRefreshed = true)
        }
    }

    fun catalogueConsent(entry: StoreEntry): String? = if (entry.privateOnly) {
        null
    } else {
        eu.kanade.domain.extension.ExtensionCatalogueTrust(Injekt.get()).get().firstOrNull {
            it.url == entry.repository
        }?.signer
    }

    fun install(
        entry: StoreEntry,
        mode: StoreInstallMode = preferredMode(
            entry,
        ),
        individualConsent: Boolean = false,
        approvedBridges: List<StoreEntry> = emptyList(),
        reviewedBridgeUpdate: ApkCatalogueEntry? = null,
        automatic: Boolean = false,
    ): Job? {
        val packageName = entry.packageName
        if (steps.value[packageName] == InstallStep.Installing) return null
        // Resolve again from live state; a stale card cannot bypass update/repository policy.
        val current = entries.value.firstOrNull { it.id == entry.id } ?: return null
        if (current.candidateUrl == null) return null
        if (mode == StoreInstallMode.PRIVATE && androidRequired.value[packageName]?.matches(current) == true) {
            return null
        }
        if (current.requiresBridgeScopeReview || reviewedBridgeUpdate != null) {
            val candidate = current.packageCandidate ?: return null
            val installed = current.importedRecord ?: return null
            if (!current.requiresBridgeScopeReview || installed != entry.importedRecord ||
                !ApkRevisionPolicy.matchesScopeApproval(candidate, installed, reviewedBridgeUpdate)
            ) return null
        }
        if (automatic && (mode != StoreInstallMode.PRIVATE || !canAutomaticallyUpdate(current))) return null
        if (current.privateOnly && (mode != StoreInstallMode.PRIVATE || !current.installed && !individualConsent)) {
            return null
        }
        if ((individualConsent || approvedBridges.isNotEmpty()) && !current.matchesReviewedCandidate(entry)) return null
        val modeChange = current.installed &&
            current.candidateVersion == current.installedVersion &&
            mode != preferredMode(current)
        if ((!modeChange && current.action !in setOf(StoreAction.INSTALL, StoreAction.UPDATE)) ||
            !current.addonHostCompatible
        ) {
            return null
        }
        val consent = if (individualConsent) null else current.importedRecord?.catalogueConsent ?: catalogueConsent(current)
        if (!individualConsent &&
            (!current.installed || current.action == StoreAction.TRUST) &&
            consent == null
        ) {
            return null
        }
        val version = current.candidateVersion
        val signer = current.candidateSigner?.lowercase()
        val plan = if (!current.installed && approvedBridges.isNotEmpty() && version != null && signer != null) {
            val pins = approvedBridges.mapNotNull { it.packageCandidate }.toSet()
            val available = entries.value.filter { it.packageCandidate in pins && !it.installed }
            val related = StoreBridges.bySource(listOf(current) + available, emptyList(), adult = true)
            val confirmed = StoreBridges.forInstallation(related[current.id].orEmpty())
            if (confirmed.isEmpty()) {
                null
            } else {
                ApprovedBridgeInstall(
                    packageName, current.medium, version, signer, mode,
                    confirmed.map { requireNotNull(it.packageCandidate) },
                    System.currentTimeMillis(),
                )
            }
        } else {
            null
        }
        return operations.submit(packageName) {
            val operation = currentCoroutineContext()[Job]!!
            val androidAttempt = if (mode == StoreInstallMode.SYSTEM) UUID.randomUUID().toString() else null
            fun emit(step: InstallStep, outcome: StoreInstallOutcome? = null, attempt: String? = null) {
                if (operations.isCurrent(packageName, operation)) {
                    setInstallState(packageName, step, current.candidateVersion, mode, outcome, attempt)
                }
            }
            emit(InstallStep.Pending)
            try {
                emit(InstallStep.Downloading)
                val done = packageInstaller.install(
                    current,
                    mode,
                    { value -> mutableProgress.update { it + (packageName to value) } },
                    consent,
                    reviewedBridgeUpdate = reviewedBridgeUpdate,
                    beforeActivation = {
                        operation.ensureActive()
                        plan?.let(status::approveBridges)
                        if (mode == StoreInstallMode.PRIVATE) emit(InstallStep.Installing)
                    },
                    androidAttemptId = androidAttempt,
                    beforeAndroidHandoff = {
                        check(operations.isCurrent(packageName, operation))
                        emit(InstallStep.Installing, StoreInstallOutcome.AWAITING_ANDROID, androidAttempt)
                    },
                    automatic = automatic,
                )
                if (done) {
                    news.initialize()
                    emit(InstallStep.Installed)
                }
            } catch (cancel: CancellationException) {
                if (operations.isCurrent(packageName, operation)) mutableSteps.update { it - packageName }
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                    plan?.let(status::clearBridgeApproval)
                }
                throw cancel
            } catch (error: Exception) {
                if (operations.isCurrent(packageName, operation) && error is AndroidInstallRequired) {
                    status.rememberAndroidRequirement(current)
                }
                kotlinx.coroutines.withContext(Dispatchers.IO) { plan?.let(status::clearBridgeApproval) }
                val outcome = StoreInstallOutcome.FAILED.takeUnless { error is AndroidInstallRequired }
                emit(InstallStep.Error, outcome)
            } finally {
                mutableProgress.update { it - packageName }
            }
        }
    }

    /** Shares the Store coordinator; leaving the import screen does not interrupt activation. */
    fun installLocal(
        candidate: eu.kanade.tachiyomi.data.imported.LocalApkImport,
        migratePublisher: Boolean = false,
    ): Job =
        operations.submit(candidate.record.manifest.packageName) {
            val name = candidate.record.manifest.packageName
            val operation = currentCoroutineContext()[Job]!!
            fun emit(step: InstallStep) {
                if (operations.isCurrent(name, operation)) {
                    val outcome = StoreInstallOutcome.FAILED.takeIf { step == InstallStep.Error }
                    setInstallState(name, step, candidate.record.manifest.versionCode, StoreInstallMode.PRIVATE, outcome)
                }
            }
            emit(InstallStep.Installing)
            try {
                if (migratePublisher) imported.activateMangaPublisherMigration(candidate) else imported.activateLocal(candidate)
                emit(InstallStep.Installed)
                scheduleImportedUpdates()
            } catch (cancel: CancellationException) {
                emit(InstallStep.Idle)
                throw cancel
            } catch (_: Exception) {
                emit(InstallStep.Error)
            } finally {
                mutableProgress.update { it - name }
            }
        }

    fun cancel(entry: StoreEntry) {
        operations.cancel(entry.packageName)
        entry.anime?.let(anime::cancelInstallUpdateExtension)
        entry.manga?.let(manga::cancelInstallUpdateExtension)
        mutableSteps.update { it - entry.packageName }
        status.forget(entry.packageName)
    }

    fun trust(entry: StoreEntry, onFailure: () -> Unit = {}) {
        scope.launch {
            try {
                val current = checkNotNull(entries.value.firstOrNull { it.id == entry.id && it.action == StoreAction.TRUST })
                check(entry.packageName == current.packageName && entry.medium == current.medium)
                val reviewedAnime = entry.anime as? AnimeExtension.Untrusted
                val reviewedManga = entry.manga as? MangaExtension.Untrusted
                when {
                    entry.importedRecord != null -> {
                        check(entry.importedRecord == current.importedRecord)
                        imported.trustPackage(entry.packageName, reviewed = entry.importedRecord)
                    }
                    reviewedAnime != null -> {
                        check(reviewedAnime == current.anime && reviewedAnime in anime.untrustedExtensionsFlow.value)
                        anime.trust(reviewedAnime)
                    }
                    reviewedManga != null -> {
                        check(reviewedManga == current.manga && reviewedManga in manga.untrustedExtensionsFlow.value)
                        manga.trust(reviewedManga)
                    }
                    entry.addon != null -> addons.registry.trust(entry.packageName, reviewed = entry.addon)
                    else -> error("Extension has no approval identity")
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                onFailure()
            }
        }
    }

    fun updateAll(medium: StoreMedium? = null) {
        if (bulkJob?.isActive == true) return
        val queue = entries.value.filter {
            (medium == null || it.medium == medium) && it.action == StoreAction.UPDATE && !it.requiresBridgeScopeReview
        }
        bulkJob = scope.launch {
            for (entry in queue) {
                val operation = install(entry) ?: break
                operation.join()
                if (entry.medium in setOf(StoreMedium.NEWS, StoreMedium.ADDON) &&
                    installOutcomes.value[entry.packageName] == StoreInstallOutcome.AWAITING_ANDROID
                ) {
                    val result = withTimeoutOrNull(120_000) {
                        steps.first { it[entry.packageName] != InstallStep.Installing }
                    }
                    if (result == null || result[entry.packageName] != InstallStep.Installed) break
                }
                if (mutableSteps.value[entry.packageName] != InstallStep.Installed) break
            }
        }
    }

    companion object {
        private const val BRIDGE_APPROVAL_LIFETIME = 24 * 60 * 60 * 1000L
        private const val ANDROID_REGISTRATION_TIMEOUT_MS = 3_000L
        private const val ANDROID_REGISTRATION_POLL_MS = 150L
        @Volatile private var instance: ExtensionStoreRepository? = null
        fun get(context: Context): ExtensionStoreRepository = instance ?: synchronized(this) {
            instance ?: ExtensionStoreRepository(context.applicationContext).also { instance = it }
        }
    }
}
