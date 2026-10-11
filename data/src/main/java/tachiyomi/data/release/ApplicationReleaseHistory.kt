package tachiyomi.data.release

import tachiyomi.domain.release.model.ReleaseHistoryEntry
import tachiyomi.domain.release.model.ReleaseVersion

/** Includes published app changes between the installed and offered versions, across both channels. */
object ApplicationReleaseHistory {
    fun select(
        releases: List<GithubRelease>,
        installedVersion: String,
        throughVersion: String,
        assetPrefix: String,
    ): List<ReleaseHistoryEntry> {
        val installed = ReleaseVersion.installed(installedVersion) ?: return emptyList()
        val through = ReleaseVersion.parse(throughVersion) ?: return emptyList()
        return releases.asSequence()
            .filter { !it.draft }
            .mapNotNull { release -> ReleaseVersion.parse(release.version)?.let { it to release } }
            .filter { (version, release) ->
                version > installed &&
                    version <= through &&
                    ApplicationReleaseAssets.containsAppUpdate(
                        release.assets,
                        assetPrefix,
                        release.version,
                    )
            }
            .distinctBy { it.first }
            .sortedByDescending { it.first }
            .map { (version, release) ->
                ReleaseHistoryEntry(version.toString(), release.info.orEmpty(), release.prerelease, release.publishedAt)
            }.toList()
    }
}
