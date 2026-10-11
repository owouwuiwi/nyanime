package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.models.BackupExtension
import eu.kanade.tachiyomi.extension.ExtensionPackageArchive
import java.io.File
import java.io.IOException

internal val backupPackageName = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

private fun BackupExtension.canContainRetiredFeed() = privatelyInstalled && format == "apk" &&
    apk.size.toLong() in 1..ExtensionPackageArchive.MAX_BYTES && pkgName.matches(backupPackageName)

internal fun BackupExtension.isRetiredExploreFeed(file: File): Boolean {
    if (!canContainRetiredFeed()) return false
    return try {
        val declaration = ExtensionPackageArchive.declaration(file) ?: return false
        declaration.isRetiredExploreFeed && declaration.packageName == pkgName &&
            declaration.schema == 2 && declaration.addon?.api == 2 &&
            declaration.sources.isEmpty() && declaration.dormantSources.isEmpty() &&
            ExtensionPackageArchive.isApk(file)
    } catch (_: IOException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }
}

internal fun BackupExtension.isRetiredExploreFeedIn(cacheDir: File): Boolean {
    if (!canContainRetiredFeed()) return false
    // Use the ZIP directory to read only the bounded declaration asset.
    val staged = File.createTempFile("extension-retirement-", ".apk", cacheDir)
    try {
        staged.writeBytes(apk)
        return isRetiredExploreFeed(staged)
    } finally {
        staged.delete()
    }
}
