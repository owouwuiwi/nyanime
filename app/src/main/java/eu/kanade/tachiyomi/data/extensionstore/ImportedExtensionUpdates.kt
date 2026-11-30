package eu.kanade.tachiyomi.data.extensionstore

import eu.kanade.tachiyomi.data.imported.ImportedApkRecord
import eu.kanade.tachiyomi.data.imported.ApkRevisionPolicy
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension

/** Only an installed, opted-in APK can authorize unattended replacement. */
internal object ImportedExtensionUpdates {
    fun eligible(entry: StoreEntry): Boolean {
        val installed = entry.importedRecord ?: return false
        if (!updatesEnabled(entry) || entry.action != StoreAction.UPDATE || !entry.canImport || !entry.addonHostCompatible) {
            return false
        }
        if (!matchesInstalled(entry, installed)) return false
        val candidate = entry.packageCandidate
        return if (candidate != null) {
            !candidate.requiresAndroid && ApkRevisionPolicy.accepts(candidate, installed)
        } else {
            !installed.manifest.isLayer && entry.candidateUrl != null
        }
    }

    fun updatesEnabled(entry: StoreEntry): Boolean = entry.installed && entry.importedRecord?.let { installed ->
        installed.format == "apk" && !installed.isShared && installed.trusted && installed.automaticUpdates &&
            installed.repository.isNotBlank() && entry.repository == installed.repository
    } == true && (entry.anime as? AnimeExtension.Installed)?.keepVersion != true &&
        (entry.manga as? MangaExtension.Installed)?.keepVersion != true

    fun matchesInstalled(entry: StoreEntry, installed: ImportedApkRecord): Boolean =
        installed.format == "apk" && !installed.isShared && installed.trusted && installed.automaticUpdates &&
            entry.packageName == installed.manifest.packageName &&
            entry.importedRecord?.sha256 == installed.sha256 &&
            installed.repository.isNotBlank() && entry.repository == installed.repository &&
            entry.candidateSigner?.lowercase() in installed.publisherSigners &&
            (entry.candidateVersion ?: 0L) > installed.manifest.versionCode
}
