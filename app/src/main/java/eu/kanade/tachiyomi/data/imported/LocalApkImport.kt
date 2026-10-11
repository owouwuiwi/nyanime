package eu.kanade.tachiyomi.data.imported

data class LocalApkImport(val record: ImportedApkRecord, val previous: ImportedApkRecord?)

enum class ApkImportFailure {
    INVALID,
    SYSTEM_REQUIRED,
    INCOMPATIBLE,
    LEGACY,
    CHANGED,
    BUSY,
}

class ApkImportException(val reason: ApkImportFailure) : Exception("APK import: $reason")

/** Manual selection never grants publisher changes, downgrades or a new media/source identity. */
object LocalApkImportPolicy {
    /** A catalogue is optional. An installed package keeps its origin even after catalogue removal. */
    fun origin(signer: String, previous: ImportedApkRecord?, catalogues: List<Pair<String, String>>): String =
        previous?.repository
            ?: catalogues.filter { it.second == signer }.map { it.first }.distinct().singleOrNull().orEmpty()

    fun accepts(record: ImportedApkRecord, previous: ImportedApkRecord?): Boolean =
        ImportedApkRepository.compatible(record.manifest, record.format) &&
            (record.manifest.validSourceIdentities() || record.format == "apk" && record.manifest.sources.isEmpty()) &&
            (
                previous == null ||
                    record.manifest.packageName == previous.manifest.packageName &&
                    eu.kanade.tachiyomi.extension.ExtensionPackageChoice.samePublisher(
                        previous.publisherSigners,
                        eu.kanade.tachiyomi.extension.ExtensionPackageChoice.Candidate(
                            record.file,
                            record.manifest.versionCode,
                            record.publisherSigners,
                            record.publisherHistory,
                        ),
                    ) &&
                    record.repository == previous.repository &&
                    record.manifest.medium == previous.manifest.medium &&
                    (
                        record.manifest.sources.isEmpty() &&
                            record.format == "apk" ||
                            record.manifest.preservesSourceIds(previous.manifest.knownSourceIds)
                        ) &&
                    (
                        record.manifest.versionCode > previous.manifest.versionCode ||
                            record.manifest.versionCode == previous.manifest.versionCode &&
                            record.sha256 == previous.sha256
                        )
                )
}
