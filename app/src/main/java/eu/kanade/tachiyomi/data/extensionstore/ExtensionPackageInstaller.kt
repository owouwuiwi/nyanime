package eu.kanade.tachiyomi.data.extensionstore

import android.content.Context
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.extension.ExtensionExecutionTrust
import eu.kanade.tachiyomi.data.imported.ApkCatalogueEntry
import eu.kanade.tachiyomi.data.imported.LocalApkImport
import eu.kanade.tachiyomi.data.imported.ImportedApkRepository
import eu.kanade.tachiyomi.data.imported.ApkRevisionPolicy
import eu.kanade.tachiyomi.extension.ExtensionApkValidator
import eu.kanade.tachiyomi.extension.ExtensionPackageArchive
import eu.kanade.tachiyomi.extension.ExtensionPackageInspector
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.util.storage.getUriCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import mihon.domain.extension.anime.repository.AnimeExtensionStoreRepository
import mihon.domain.extensionrepo.manga.repository.MangaExtensionRepoRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

enum class StoreInstallMode { SYSTEM, PRIVATE }

internal class AndroidInstallRequired : Exception()

/** One verified artifact, two backends. Download/verification cannot execute unapproved code. */
internal class ExtensionPackageInstaller(private val context: Context, private val imported: ImportedApkRepository) {
    suspend fun install(
        entry: StoreEntry,
        mode: StoreInstallMode,
        progress: (Float?) -> Unit,
        catalogueConsent: String? = null,
        reviewedBridgeUpdate: ApkCatalogueEntry? = null,
        beforeActivation: () -> Unit = {},
        androidAttemptId: String? = null,
        beforeAndroidHandoff: () -> Unit = {},
        automatic: Boolean = false,
    ): Boolean = withContext(Dispatchers.IO) {
        check(!Injekt.get<BasePreferences>().downloadedOnly().get())
        require(mode == StoreInstallMode.SYSTEM || entry.canImport)
        require(!entry.privateOnly || mode == StoreInstallMode.PRIVATE && catalogueConsent == null)
        val url = requireNotNull(entry.candidateUrl)
        require(eu.kanade.tachiyomi.data.imported.ExtensionPackageMetadata.validBundleUrl(url))
        val previous = imported.storage.record(entry.packageName)
        require(entry.importedRecord == null || previous?.sha256 == entry.importedRecord.sha256)
        if (reviewedBridgeUpdate != null) {
            require(entry.privateOnly && previous != null && entry.importedRecord == previous)
            require(ApkRevisionPolicy.matchesScopeApproval(requireNotNull(entry.packageCandidate), previous, reviewedBridgeUpdate))
        }
        if (automatic) {
            require(mode == StoreInstallMode.PRIVATE)
            requireNotNull(previous)
            require(ImportedExtensionUpdates.matchesInstalled(entry, previous))
            require(eu.kanade.tachiyomi.extension.ExtensionPackageConsent.trusted(previous))
        }
        val originalSystem = systemIdentity(entry.packageName)
        val file = File.createTempFile("extension-", ".apk", context.cacheDir)
        var handedToAndroid = false
        try {
            Injekt.get<NetworkHelper>().client.newCall(GET(url)).awaitSuccess().use { response ->
                val total = response.body.contentLength()
                require(total <= ExtensionPackageArchive.MAX_BYTES)
                response.body.byteStream().use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(32 * 1024)
                        var count = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            count += read
                            require(count <= ExtensionPackageArchive.MAX_BYTES)
                            output.write(buffer, 0, read)
                            progress(if (total > 0) (count.toFloat() / total).coerceIn(0f, 1f) else null)
                        }
                    }
                }
            }
            entry.candidateHash?.let { require(ExtensionPackageArchive.sha256(file) == it) }
            val inspected = ExtensionPackageArchive.inspect(context, file)
            val unchanged = imported.storage.record(entry.packageName) == previous &&
                systemIdentity(entry.packageName) == originalSystem
            require(unchanged) {
                "The extension changed while downloading"
            }
            val installed = previous?.let {
                val path = imported.storage.file(it).absolutePath
                val contracts = ExtensionPackageInspector.inspectContracts(path) { home -> home.sections.size }
                contracts.copy(signers = it.publisherSigners, signerHistory = it.publisherHistory)
            } ?: entry.installedMetadata
            val metadata = ExtensionPackageInspector.inspect(inspected.info) { 0 }
            if (automatic) require(metadata.signers == requireNotNull(previous).publisherSigners)
            val equivalent = if (entry.candidateVersion == entry.installedVersion) {
                if (previous?.format == "apk") {
                    previous.sha256
                } else {
                    runCatching {
                        val info = context.packageManager.getPackageInfo(
                            entry.packageName,
                            ExtensionPackageArchive.FLAGS,
                        )
                        ExtensionPackageArchive.sha256(File(requireNotNull(info.applicationInfo?.sourceDir)))
                    }.getOrNull()
                }
            } else {
                null
            }
            val expected = ExtensionApkValidator.Expected(
                packageName = entry.packageName,
                versionCode = requireNotNull(entry.candidateVersion),
                signer = entry.candidateSigner,
                distributionId = entry.candidateDistribution ?: metadata.distribution?.id,
                repository = entry.repository,
                installedVersion = entry.installedVersion,
                libVersion = requireNotNull(entry.candidateApi),
                installed = installed,
                approvedManualRepository = entry.repository,
                kind = ExtensionApkValidator.Kind.valueOf(entry.medium.name),
                equivalentApkHash = equivalent,
                associatedOrigin = previous?.repository == entry.repository && entry.imported,
            )
            require(ExtensionApkValidator.validate(context, file, expected))
            val keys = (
                Injekt.get<AnimeExtensionStoreRepository>()
                    .getAll().filter { it.indexUrl == entry.repository }.map { it.signingKey.lowercase() } +
                    Injekt.get<MangaExtensionRepoRepository>()
                        .getAll().filter { it.baseUrl == entry.repository }
                        .map { it.signingKeyFingerprint.lowercase() }
                )
                .distinct()
            require(keys.size == 1 && (catalogueConsent == null || keys.single() == catalogueConsent))
            if (entry.privateOnly) {
                val candidate = requireNotNull(entry.packageCandidate)
                require(inspected.manifest == candidate.manifest)
                if (previous != null && reviewedBridgeUpdate == null) require(ApkRevisionPolicy.accepts(candidate, previous))
                val staged = imported.storage.stage(
                    file,
                    candidate.signer,
                    candidate.sha256,
                    candidate.repository,
                )
                if (reviewedBridgeUpdate != null) {
                    requireNotNull(previous)
                    require(staged.publisherSigners == previous.publisherSigners)
                    require(imported.trusted(candidate) && candidate in imported.entries.value)
                }
                beforeActivation()
                if (reviewedBridgeUpdate != null || previous == null) {
                    imported.activateLocal(LocalApkImport(staged, previous))
                } else {
                    imported.activate(staged, previous, requireUnchanged = true)
                }
                return@withContext true
            }
            if (mode == StoreInstallMode.PRIVATE && inspected.requiresAndroid) throw AndroidInstallRequired()
            if (!automatic) {
                ExtensionExecutionTrust(Injekt.get()).approve(
                    entry.packageName,
                    metadata,
                    entry.repository,
                    catalogueConsent,
                )
            }
            if (mode == StoreInstallMode.SYSTEM && !inspected.requiresAndroid) {
                val staged = imported.storage.stage(
                    file,
                    metadata.signers.first(),
                    ExtensionPackageArchive.sha256(file),
                    entry.repository.orEmpty(),
                ).copy(trusted = true, catalogueConsent = catalogueConsent)
                val sources = eu.kanade.tachiyomi.data.imported.ImportedApkLoader.instantiate(context, staged)
                val actualIds = sources.mapNotNull {
                    when (it) {
                        is eu.kanade.tachiyomi.animesource.AnimeSource -> it.id
                        is eu.kanade.tachiyomi.source.MangaSource -> it.id
                        is it.lorelore.nyanime.source.novel.NovelSource -> it.id
                        else -> null
                    }
                }.toSet()
                val previousIds = previous?.manifest?.knownSourceIds ?: (
                    (entry.anime as? eu.kanade.tachiyomi.extension.anime.model.AnimeExtension.Installed)
                        ?.sources.orEmpty().map { it.id } +
                        (entry.manga as? eu.kanade.tachiyomi.extension.manga.model.MangaExtension.Installed)
                            ?.sources.orEmpty().map { it.id }
                    ).toSet()
                if (staged.manifest.medium in
                    setOf("anime", "manga", "novel")
                ) {
                    require(actualIds.containsAll(previousIds))
                }
                if (staged.manifest.medium == "tv") {
                    Injekt.get<eu.kanade.tachiyomi.data.tv.TvServices>().validatePackage(context, staged)
                }
                if (staged.manifest.medium == "news") {
                    Injekt.get<eu.kanade.tachiyomi.data.news.NewsRepository>().registry.preflight(inspected.info)
                }
            }
            if (mode == StoreInstallMode.PRIVATE) {
                val signer = ExtensionPackageInspector.inspect(inspected.info) { 0 }.signers.first()
                val catalogueKey = catalogueConsent
                val staged = imported.storage.stage(
                    file,
                    signer,
                    ExtensionPackageArchive.sha256(file),
                    entry.repository.orEmpty(),
                )
                    .copy(catalogueConsent = if (previous == null) catalogueKey else previous.catalogueConsent)
                beforeActivation()
                imported.activate(staged, previous, requireUnchanged = true)
                true
            } else {
                check(file.setReadOnly())
                beforeActivation()
                withContext(Dispatchers.Main.immediate) {
                    beforeAndroidHandoff()
                    context.startActivity(
                        StoreAndroidInstallActivity.createIntent(
                            context,
                            file.getUriCompat(context),
                            entry.packageName,
                            requireNotNull(androidAttemptId),
                        ),
                    )
                }
                handedToAndroid = true
                false
            }
        } finally {
            // Android may open the granted URI later. Retain only artifacts handed to its installer.
            if (!handedToAndroid) file.delete()
        }
    }

    private fun systemIdentity(packageName: String): Pair<Long, Set<String>>? = runCatching {
        val info = context.packageManager.getPackageInfo(packageName, ExtensionPackageArchive.FLAGS)
        androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info) to
            ExtensionPackageInspector.inspect(info) { 0 }.signers
    }.getOrNull()
}
