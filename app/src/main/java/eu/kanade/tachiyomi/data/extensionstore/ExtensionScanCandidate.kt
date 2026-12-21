package eu.kanade.tachiyomi.data.extensionstore

import android.content.Context
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.data.imported.ExtensionPackageMetadata
import eu.kanade.tachiyomi.extension.ExtensionApkValidator
import eu.kanade.tachiyomi.extension.ExtensionPackageArchive
import eu.kanade.tachiyomi.extension.ExtensionPackageInspector
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import mihon.domain.extension.anime.repository.AnimeExtensionStoreRepository
import mihon.domain.extensionrepo.manga.repository.MangaExtensionRepoRepository
import okhttp3.CookieJar
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

/** A configured catalogue may supply bytes for inspection without being authorized to execute code. */
internal suspend fun StoreEntry.checkScanOrigin(store: ExtensionStoreRepository): String {
    check(!Injekt.get<BasePreferences>().downloadedOnly().get())
    val url = requireNotNull(repository)
    val animeKeys = Injekt.get<AnimeExtensionStoreRepository>().getAll().filter { it.indexUrl == url }
    val mangaKeys = Injekt.get<MangaExtensionRepoRepository>().getAll().filter { it.baseUrl == url }
    val key = scanOriginKey(animeKeys.map { it.signingKey } + mangaKeys.map { it.signingKeyFingerprint })
    check(
        when {
            packageCandidate != null ->
                url !in store.imported.unavailableRepositories.value &&
                    packageCandidate in store.imported.entries.value
            animeCandidate != null -> Injekt.get<AnimeExtensionManager>().let {
                url !in it.unavailableRepositories && animeCandidate in it.availableExtensionsFlow.value
            }
            mangaCandidate != null -> Injekt.get<MangaExtensionManager>().let {
                url !in it.unavailableRepositories && mangaCandidate in it.availableExtensionsFlow.value
            }
            newsCandidate != null -> store.news.catalogue.state.value.let {
                url !in it.unavailable && newsCandidate in it.entries
            }
            addonCandidate != null -> store.addons.catalogue.state.value.let {
                url !in it.unavailable && addonCandidate in it.entries
            }
            else -> false
        },
    )
    return key
}

internal suspend fun downloadScanCandidate(entry: StoreEntry, destination: File) {
    val url = requireNotNull(entry.candidateUrl)
    require(ExtensionPackageMetadata.validBundleUrl(url))
    val client = Injekt.get<NetworkHelper>().catalogueClient.newBuilder()
        .cookieJar(CookieJar.NO_COOKIES)
        .cache(null)
        .followSslRedirects(false)
        .apply { networkInterceptors().clear() }
        .addNetworkInterceptor { chain ->
            val request = chain.request()
            if (!ExtensionPackageMetadata.validBundleUrl(request.url.toString())) throw java.io.IOException()
            chain.proceed(request)
        }
        .build()
    client.newCall(GET(url)).awaitSuccess().use { response ->
        check(response.code == 200)
        response.body.byteStream().use { input ->
            destination.writeScanCopy(input, response.body.contentLength())
        }
    }
}

internal fun verifyScanCandidate(context: Context, entry: StoreEntry, installedFile: File?, apk: ExtensionScanApk) {
    entry.candidateHash?.let { check(apk.sha256 == it) }
    val inspected = ExtensionPackageArchive.inspect(context, apk.file)
    val manifest = inspected.manifest
    check(manifest.matchesScanMedium(entry.medium) && manifest.versionName == entry.candidateVersionName)
    entry.packageCandidate?.let { check(manifest == it.manifest) }
    val installed = entry.scanInstalled()
    val previous = installed?.let {
        val file = requireNotNull(installedFile)
        it.hash?.let { hash -> check(ExtensionPackageArchive.sha256(file) == hash) }
        ExtensionPackageInspector.inspectContracts(file.absolutePath) { home -> home.sections.size }
            .copy(signers = it.signers, signerHistory = entry.installedMetadata?.signerHistory ?: it.signers)
    }
    val metadata = ExtensionPackageInspector.inspect(inspected.info) { 0 }
    val expected = ExtensionApkValidator.Expected(
        packageName = entry.packageName,
        versionCode = requireNotNull(entry.candidateVersion),
        signer = requireNotNull(entry.candidateSigner),
        distributionId = entry.candidateDistribution ?: metadata.distribution?.id,
        repository = entry.repository,
        installedVersion = installed?.versionCode,
        libVersion = requireNotNull(entry.candidateApi),
        installed = previous,
        approvedManualRepository = entry.repository,
        kind = ExtensionApkValidator.Kind.valueOf(entry.medium.name),
        associatedOrigin = entry.importedRecord?.repository == entry.repository && entry.imported,
    )
    check(ExtensionApkValidator.validate(context, apk.file, expected))
}
