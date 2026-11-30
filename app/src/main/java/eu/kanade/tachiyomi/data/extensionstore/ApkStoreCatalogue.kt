package eu.kanade.tachiyomi.data.extensionstore

import eu.kanade.tachiyomi.data.imported.ApkCatalogueEntry
import eu.kanade.tachiyomi.data.imported.ExtensionPackageManifest
import eu.kanade.tachiyomi.data.imported.ImportedApkRecord
import eu.kanade.tachiyomi.data.imported.ApkRevisionPolicy
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension

internal object ApkStoreCatalogue {
    fun entries(
        candidates: List<ApkCatalogueEntry>,
        installed: List<ImportedApkRecord>,
        anime: List<AnimeExtension.Installed>,
        manga: List<MangaExtension.Installed>,
    ): List<StoreEntry> {
        val a = anime.associateBy { it.pkgName }
        val m = manga.associateBy { it.pkgName }
        val records = installed.filter { it.format == "apk" }.associateBy { it.manifest.packageName }
        val available = candidates.filter { it.format == "apk" }.groupBy { it.manifest.packageName }
        val owned = records.values.map { record ->
            val candidate = available[record.manifest.packageName].orEmpty().filter {
                if (record.manifest.isLayer) {
                    ApkRevisionPolicy.accepts(it, record) || ApkRevisionPolicy.requiresScopeReview(it, record)
                } else {
                    it.repository == record.repository && it.signer == record.signer
                }
            }.maxByOrNull { it.manifest.versionCode }
            entry(candidate, record, a[record.manifest.packageName], m[record.manifest.packageName])
        }
        val discover = available.filterKeys { it !in records }.values.flatMap { versions ->
            versions.groupBy { it.repository to it.signer }.values.map {
                entry(it.maxBy { candidate -> candidate.manifest.versionCode }, null, null, null)
            }
        }
        return owned + discover
    }

    private fun entry(
        candidate: ApkCatalogueEntry?,
        record: ImportedApkRecord?,
        anime: AnimeExtension.Installed?,
        manga: MangaExtension.Installed?,
    ): StoreEntry {
        val manifest = requireNotNull(record?.manifest ?: candidate?.manifest)
        val repository = record?.repository ?: requireNotNull(candidate).repository
        return StoreEntry(
            id = if (record != null) {
                "${manifest.medium.uppercase()}:${manifest.packageName}"
            } else {
                "${manifest.medium.uppercase()}:${manifest.packageName}:$repository:${requireNotNull(candidate).signer}"
            },
            packageName = manifest.packageName,
            name = manifest.name,
            medium = when (manifest.medium) {
                "tv" -> StoreMedium.TV
                "guide" -> StoreMedium.GUIDE
                "addon" -> StoreMedium.ADDON
                "anime" -> StoreMedium.ANIME
                "manga" -> StoreMedium.MANGA
                ExtensionPackageManifest.MANGA_LAYER, ExtensionPackageManifest.LAYER -> StoreMedium.MANGA_LAYER
                "news" -> StoreMedium.NEWS
                "novel" -> StoreMedium.NOVEL
                else -> error("Unknown extension medium")
            },
            ready = eu.kanade.tachiyomi.data.imported.ImportedApkRepository.compatible(
                manifest,
                record?.format ?: requireNotNull(candidate).format,
            ),
            languages = manifest.sources.map { it.language }.toSet(),
            version = manifest.versionName,
            repository = repository,
            repositoryName = null,
            action = if (record ==
                null
            ) {
                StoreAction.INSTALL
            } else if (!record.trusted) {
                StoreAction.TRUST
            } else if (candidate != null &&
                (ApkRevisionPolicy.accepts(candidate, record) || ApkRevisionPolicy.requiresScopeReview(candidate, record))
            ) {
                StoreAction.UPDATE
            } else if (manifest.medium in setOf("addon", "guide", "tv", "novel") &&
                !eu.kanade.tachiyomi.data.imported.ImportedApkRepository.compatible(manifest)
            ) {
                StoreAction.MANAGE
            } else {
                StoreAction.OPEN
            },
            installed = record != null,
            nsfw = manifest.nsfw,
            packageCandidate = candidate,
            importedRecord = record,
            anime = anime,
            manga = manga,
            automaticUpdatePending =
            record != null &&
                candidate != null &&
                record.automaticUpdates &&
                ApkRevisionPolicy.accepts(candidate, record),
        )
    }
}
