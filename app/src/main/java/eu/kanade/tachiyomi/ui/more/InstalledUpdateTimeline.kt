package eu.kanade.tachiyomi.ui.more

import eu.kanade.presentation.more.UpdateVersionNotes
import tachiyomi.domain.release.model.ReleaseVersion

internal fun installedUpdateTimeline(
    archive: List<UpdateVersionNotes>,
    publishedVersions: List<String>,
    fromVersionCode: Int?,
    installedCode: Int,
    installedVersion: String,
): List<UpdateVersionNotes> {
    val target = ReleaseVersion.installed(installedVersion)
    val notes = archive.distinctBy { it.version }.associateBy { it.version }
    val current = notes[target?.toString() ?: installedVersion]
        ?: UpdateVersionNotes(installedVersion, null, emptyList())
    if (target == null || fromVersionCode == null || fromVersionCode !in 1 until installedCode) return listOf(current)

    val intermediate = publishedVersions.mapNotNull { line ->
        val fields = line.split('\t', limit = 4)
        if (fields.size != 3) return@mapNotNull null
        val code = fields[0].toIntOrNull() ?: return@mapNotNull null
        if (code <= fromVersionCode || code >= installedCode) return@mapNotNull null
        val version = ReleaseVersion.parse(fields[1]) ?: return@mapNotNull null
        if (version >= target) return@mapNotNull null
        val preview = when (fields[2]) {
            "recommended" -> false
            "preview" -> true
            else -> return@mapNotNull null
        }
        val release = notes[version.toString()] ?: return@mapNotNull null
        code to release.copy(prerelease = preview)
    }.sortedByDescending { it.first }.distinctBy { it.second.version }.map { it.second }
    return listOf(current) + intermediate
}
