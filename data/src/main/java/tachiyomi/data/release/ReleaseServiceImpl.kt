// Modified for Nyanime.
package tachiyomi.data.release

import android.os.Build
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.parseAs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import tachiyomi.domain.release.interactor.GetApplicationRelease
import tachiyomi.domain.release.model.Release
import tachiyomi.domain.release.model.ReleaseHistoryEntry
import tachiyomi.domain.release.model.ReleaseVersion
import tachiyomi.domain.release.model.UpdateChannel
import tachiyomi.domain.release.service.ReleaseService
import java.io.IOException

class ReleaseServiceImpl(
    private val networkService: NetworkHelper,
    private val json: Json,
    private val supportedAbis: List<String> = Build.SUPPORTED_ABIS.toList(),
) : ReleaseService {

    override suspend fun latest(arguments: GetApplicationRelease.Arguments): Release? {
        return ReleaseRepositoryFallback.latest(arguments.repository, arguments.fallbackRepositories) { repository ->
            latestFromRepository(arguments.copy(repository = repository))
        }
    }

    override suspend fun history(
        arguments: GetApplicationRelease.Arguments,
        throughVersion: String,
    ): List<ReleaseHistoryEntry> {
        if (ReleaseVersion.installed(arguments.versionName) == null) return emptyList()
        val candidates = mutableListOf<GithubRelease>()
        // Notes are optional enrichment, never a prerequisite to downloading the selected APK.
        var page = 1
        while (true) {
            val batch = with(json) {
                networkService.apiClient.newCall(
                    GET("https://api.github.com/repos/${arguments.repository}/releases?per_page=100&page=$page"),
                ).awaitSuccess().parseAs<List<GithubRelease>>()
            }
            candidates.addAll(batch)
            // GitHub sorts by publication date: an old release can be republished ahead of newer versions.
            if (batch.size < 100) break
            page++
        }
        return ApplicationReleaseHistory.select(
            candidates,
            arguments.versionName,
            throughVersion,
            arguments.assetPrefix,
        )
    }

    private suspend fun latestFromRepository(arguments: GetApplicationRelease.Arguments): Release? {
        val candidates = mutableListOf<GithubRelease>()
        var partialFailure: Exception? = null
        fun selectCandidate() = ApplicationReleasePolicy.select(
            candidates,
            arguments.channel,
            supportedAbis,
            arguments.assetPrefix,
            allowGraph = !arguments.requireCompletePackage,
        )

        if (arguments.channel == UpdateChannel.RECOMMENDED) {
            // GitHub already excludes previews here, even after thousands of preview releases.
            try {
                val recommended = with(json) {
                    networkService.apiClient.newCall(
                        GET("https://api.github.com/repos/${arguments.repository}/releases/latest"),
                    )
                        .awaitSuccess().parseAs<GithubRelease>()
                }
                candidates.add(recommended)
            } catch (e: HttpException) {
                // A temporary checkpoint outage need not prevent checking the release feed.
                // Authentication and rate limits apply to both endpoints.
                when (e.code) {
                    404 -> Unit
                    408, 500, 502, 503, 504 -> partialFailure = e
                    else -> throw e
                }
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                partialFailure = e
            }
        }
        // /latest deliberately stays on a complete checkpoint for old clients.
        // Always read the feed too, so capable clients discover newer patch-only releases.
        for (page in 1..5) {
            if (page == 1 &&
                arguments.requireCompletePackage &&
                arguments.channel == UpdateChannel.RECOMMENDED &&
                selectCandidate() != null
            ) {
                break
            }
            val batch = try {
                with(json) {
                    networkService.apiClient
                        .newCall(
                            GET(
                                "https://api.github.com/repos/${arguments.repository}/releases?per_page=100&page=$page",
                            ),
                        )
                        .awaitSuccess().parseAs<List<GithubRelease>>()
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                currentCoroutineContext().ensureActive()
                partialFailure = error
                break
            }
            candidates.addAll(batch)
            if (batch.size < 100) {
                break
            }
        }
        val release = selectCandidate()
        // A partial result can offer a newer compatible candidate. Never let a failed check
        // become a successful NoNewUpdate with its three-day cooldown.
        partialFailure?.let { error ->
            val installed = ReleaseVersion.installed(arguments.versionName)
            val available = ReleaseVersion.parse(release?.version)
            if (installed == null || available == null || available <= installed) throw error
        }
        if (release == null) return null

        val downloadLink =
            ApplicationReleaseAssets.selectUpdate(
                release.assets,
                supportedAbis,
                arguments.assetPrefix,
                release.version,
                allowGraph = !arguments.requireCompletePackage,
            )
                ?: return null

        return Release(
            version = release.version.removePrefix("v"),
            info = release.info.orEmpty().replace(gitHubUsernameMentionRegex) { mention ->
                "[${mention.value}](https://github.com/${mention.value.substring(1)})"
            },
            releaseLink = release.releaseLink,
            downloadLink = downloadLink,
        )
    }

    companion object {
        /**
         * Regular expression that matches a mention to a valid GitHub username, like it's
         * done in GitHub Flavored Markdown. It follows these constraints:
         *
         * - Alphanumeric with single hyphens (no consecutive hyphens)
         * - Cannot begin or end with a hyphen
         * - Max length of 39 characters
         *
         * Reference: https://stackoverflow.com/a/30281147
         */
        private val gitHubUsernameMentionRegex = """\B@([a-z0-9](?:-(?=[a-z0-9])|[a-z0-9]){0,38}(?<=[a-z0-9]))"""
            .toRegex(RegexOption.IGNORE_CASE)
    }
}
