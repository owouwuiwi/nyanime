package eu.kanade.tachiyomi.data.extensionstore

import eu.kanade.domain.extension.ExtensionCatalogueTrust
import eu.kanade.tachiyomi.data.imported.ExtensionPackageManifest
import eu.kanade.tachiyomi.data.imported.ExtensionPackageMetadata
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension

internal enum class ExtensionScanTarget { INSTALLED, CANDIDATE }

private val packagePattern = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
private val digestPattern = Regex("[a-f0-9]{64}")

internal fun ExtensionPackageManifest.matchesScanMedium(kind: StoreMedium): Boolean =
    if (kind == StoreMedium.MANGA_LAYER) isLayer else medium == kind.name.lowercase()

/** Untrusted legacy extensions have a publisher pin but no installedMetadata or installation mode. */
internal data class ExtensionScanInstalled(
    val versionCode: Long,
    val versionName: String,
    val signers: Set<String>,
    val hash: String?,
    val shared: Boolean?,
)

internal fun StoreEntry.scanInstalled(): ExtensionScanInstalled? {
    if (!installed) return null
    val record = importedRecord
    val installedAnime = anime as? AnimeExtension.Installed
    val installedManga = manga as? MangaExtension.Installed
    val untrustedAnime = anime as? AnimeExtension.Untrusted
    val untrustedManga = manga as? MangaExtension.Untrusted
    val pin = untrustedAnime?.signatureHash ?: untrustedManga?.signatureHash
    val signers = record?.publisherSigners ?: installedMetadata?.signers ?: setOfNotNull(pin)
    val versionCode = installedVersion ?: untrustedAnime?.versionCode ?: untrustedManga?.versionCode ?: return null
    val hash = record?.sha256 ?: installedAnime?.contentRevision ?: installedManga?.contentRevision
    if (record != null) {
        if (record.format != "apk" || record.manifest.packageName != packageName) return null
        if (!record.manifest.matchesScanMedium(medium) || record.manifest.versionName != version) return null
    }
    if (versionCode <= 0L || signers.isEmpty() || signers.any { !it.matches(digestPattern) }) return null
    if (hash != null && !hash.matches(digestPattern)) return null
    val shared = record?.isShared ?: installedAnime?.isShared ?: installedManga?.isShared ?: true.takeIf { pin == null }
    return ExtensionScanInstalled(versionCode, version, signers, hash, shared)
}

/** A visibility hint only. The live catalogue, approved origin and actual archive are checked again on IO. */
internal fun StoreEntry.canScanApk(target: ExtensionScanTarget): Boolean {
    if (!packageName.matches(packagePattern)) return false
    val current = scanInstalled()
    if (installed && current == null) return false
    if (target == ExtensionScanTarget.INSTALLED) return current != null
    if (action != (if (installed) StoreAction.UPDATE else StoreAction.INSTALL)) return false
    val url = candidateUrl ?: return false
    val origin = repository ?: return false
    val signer = candidateSigner?.lowercase() ?: return false
    if ((candidateVersion ?: 0L) <= (current?.versionCode ?: 0L)) return false
    if (candidateApi == null || candidateVersionName.isNullOrBlank()) return false
    if (!signer.matches(digestPattern) || candidateHash?.matches(digestPattern) == false) return false
    if (!ExtensionCatalogueTrust.validRepository(origin) || !ExtensionPackageMetadata.validBundleUrl(url)) return false
    return when {
        packageCandidate != null ->
            packageCandidate.format == "apk" &&
                packageCandidate.repository == origin &&
                packageCandidate.manifest.packageName == packageName &&
                packageCandidate.manifest.matchesScanMedium(medium)
        animeCandidate != null -> animeCandidate.pkgName == packageName && animeCandidate.store.indexUrl == origin
        mangaCandidate != null -> mangaCandidate.pkgName == packageName && mangaCandidate.repoUrl == origin
        newsCandidate != null -> newsCandidate.packageName == packageName && newsCandidate.repository == origin
        addonCandidate != null -> addonCandidate.packageName == packageName && addonCandidate.repository == origin
        else -> false
    }
}

internal fun StoreEntry.matchesScan(reviewed: StoreEntry, target: ExtensionScanTarget): Boolean =
    id == reviewed.id &&
        packageName == reviewed.packageName &&
        medium == reviewed.medium &&
        installed == reviewed.installed &&
        importedRecord == reviewed.importedRecord &&
        scanInstalled() == reviewed.scanInstalled() &&
        canScanApk(target) &&
        (
            target == ExtensionScanTarget.INSTALLED ||
                matchesReviewedCandidate(reviewed) &&
                candidateVersionName == reviewed.candidateVersionName
            )

internal fun StoreEntry.scanOriginKey(keys: List<String>): String {
    val key = requireNotNull(keys.map { it.lowercase() }.distinct().singleOrNull())
    require(key.matches(digestPattern))
    // A package-v1 catalogue pins each publisher separately. Its signing key identifies the index.
    require(packageCandidate != null || candidateSigner.equals(key, ignoreCase = true))
    return key
}
