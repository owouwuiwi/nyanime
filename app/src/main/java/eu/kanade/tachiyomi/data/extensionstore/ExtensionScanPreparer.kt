package eu.kanade.tachiyomi.data.extensionstore

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.core.content.pm.PackageInfoCompat
import eu.kanade.tachiyomi.data.imported.ImportedApkRecord
import eu.kanade.tachiyomi.data.imported.ImportedApkStorage
import eu.kanade.tachiyomi.data.imported.LocalApkImport
import eu.kanade.tachiyomi.extension.ExtensionPackageArchive
import eu.kanade.tachiyomi.extension.ExtensionPackageInspector
import eu.kanade.tachiyomi.extension.anime.util.AnimeExtensionLoader
import eu.kanade.tachiyomi.extension.manga.util.MangaExtensionLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Only inspects bytes and declarations. Never stages, activates or approves an extension. */
internal class ExtensionScanPreparer(context: Context) {
    private val app = context.applicationContext
    private val cache by lazy { ExtensionScanCache(app.cacheDir) }
    private val storage by lazy { ImportedApkStorage(app) }
    private val store by lazy { ExtensionStoreRepository.get(app) }

    /** Best effort on cold start. A storage failure must never interfere with launching the app. */
    suspend fun prune() {
        withContext(Dispatchers.IO) { runCatching { cache.prune() } }
    }

    suspend fun <T> withApk(
        entry: StoreEntry,
        target: ExtensionScanTarget,
        block: suspend (ExtensionScanApk) -> T,
    ): T = withContext(Dispatchers.IO) {
        require(entry.canScanApk(target))
        val before = snapshot(entry, target)
        cache.withApk(
            copy = { file ->
                when (target) {
                    ExtensionScanTarget.INSTALLED -> requireNotNull(before.source).copyInto(file)
                    ExtensionScanTarget.CANDIDATE -> downloadScanCandidate(entry, file)
                }
            },
            verify = { apk ->
                when (target) {
                    ExtensionScanTarget.INSTALLED -> verifyInstalled(entry, apk)
                    ExtensionScanTarget.CANDIDATE -> verifyScanCandidate(app, entry, before.source?.file, apk)
                }
                check(before == snapshot(entry, target))
            },
            block = block,
        )
    }

    /** Scan the exact immutable revision from the file picker preview, including publisher migration previews. */
    suspend fun <T> withApk(candidate: LocalApkImport, block: suspend (ExtensionScanApk) -> T): T =
        withContext(Dispatchers.IO) {
            val record = candidate.record
            require(!record.isShared && !record.trusted)
            fun source(): Source {
                check(storage.record(record.manifest.packageName) == candidate.previous)
                return Source(storage.file(record))
            }
            val before = source()
            cache.withApk(
                copy = before::copyInto,
                verify = { apk ->
                    ExtensionPackageArchive.verify(app, apk.file, record)
                    check(source() == before)
                },
                block = block,
            )
        }

    private data class Source(
        val file: File,
        val size: Long = file.length(),
        val modified: Long = file.lastModified(),
    ) {
        init {
            require(file.isFile && size in 1..ExtensionPackageArchive.MAX_BYTES)
        }

        suspend fun copyInto(destination: File) {
            file.inputStream().use { destination.writeScanCopy(it, size) }
        }
    }

    private data class Snapshot(
        val source: Source?,
        val registered: ImportedApkRecord?,
        val systemPath: String?,
        val systemUpdated: Long?,
        val origin: String?,
    )

    private suspend fun snapshot(entry: StoreEntry, target: ExtensionScanTarget): Snapshot {
        val name = entry.packageName
        val origin = if (target == ExtensionScanTarget.CANDIDATE) entry.checkScanOrigin(store) else null
        check(store.steps.value[name]?.isCompleted() != false)
        val current = store.entries.value.single { it.id == entry.id }
        check(current.matchesScan(entry, target))
        val registered = storage.record(name)
        val system = try {
            app.packageManager.getPackageInfo(name, ExtensionPackageArchive.FLAGS)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
        val record = entry.importedRecord
        val source = when {
            !entry.installed -> {
                check(registered == null && system == null && !File(app.filesDir, "exts/$name.ext").exists())
                null
            }
            record != null && !record.isShared -> {
                check(registered == record)
                Source(storage.file(record))
            }
            else -> installedSource(entry, system)
        }
        return Snapshot(source, registered, system?.applicationInfo?.sourceDir, system?.lastUpdateTime, origin)
    }

    private fun installedSource(entry: StoreEntry, system: PackageInfo?): Source {
        val expected = requireNotNull(entry.scanInstalled())
        val name = entry.packageName
        // The metadata-only lookup uses the loader's tie-breaker for legacy .ext files and Android APKs.
        val info = requireNotNull(
            when {
                entry.importedRecord != null -> system
                entry.medium == StoreMedium.ANIME ->
                    AnimeExtensionLoader.getAnimeExtensionPackageInfoFromPkgName(app, name)
                entry.medium == StoreMedium.MANGA ->
                    MangaExtensionLoader.getMangaExtensionPackageInfoFromPkgName(app, name)
                else -> system
            },
        )
        val application = requireNotNull(info.applicationInfo)
        check(application.splitSourceDirs.isNullOrEmpty() && info.splitNames.isNullOrEmpty())
        val file = File(requireNotNull(application.sourceDir))
        val shared = file.path == system?.applicationInfo?.sourceDir
        check(shared || file == File(app.filesDir, "exts/$name.ext"))
        check(expected.shared == null || shared == expected.shared)
        check(info.packageName == name && PackageInfoCompat.getLongVersionCode(info) == expected.versionCode)
        check(info.versionName == expected.versionName)
        check(ExtensionPackageInspector.inspect(info) { 0 }.signers == expected.signers)
        return Source(file)
    }

    private fun verifyInstalled(entry: StoreEntry, apk: ExtensionScanApk) {
        val expected = requireNotNull(entry.scanInstalled())
        check(expected.hash == null || apk.sha256 == expected.hash)
        entry.importedRecord?.let {
            ExtensionPackageArchive.verify(app, apk.file, it)
            return
        }
        val inspected = ExtensionPackageArchive.inspect(app, apk.file)
        val manifest = inspected.manifest
        check(manifest.packageName == entry.packageName && manifest.matchesScanMedium(entry.medium))
        check(manifest.versionCode == expected.versionCode && manifest.versionName == expected.versionName)
        check(ExtensionPackageInspector.inspect(inspected.info) { 0 }.signers == expected.signers)
    }
}
