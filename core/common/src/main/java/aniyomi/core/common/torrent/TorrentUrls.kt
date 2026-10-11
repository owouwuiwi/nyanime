package aniyomi.core.common.torrent

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

fun isTorrentDownloadUrl(url: String, serverUrl: String): Boolean =
    isTorrentUrl(url, serverUrl, acceptLegacyPlaybackPath = false)

fun isTorrentPlaybackUrl(url: String, serverUrl: String): Boolean =
    isTorrentUrl(url, serverUrl, acceptLegacyPlaybackPath = true)

fun isTorrentServerUrl(url: String, serverUrl: String): Boolean {
    val candidate = url.toHttpUrlOrNull() ?: return false
    return candidate.isSameOrigin(serverUrl)
}

private fun isTorrentUrl(url: String, serverUrl: String, acceptLegacyPlaybackPath: Boolean): Boolean {
    if (url.startsWith("magnet:", ignoreCase = true)) return true
    val parsed = url.toHttpUrlOrNull()
    val filename = parsed?.pathSegments?.lastOrNull() ?: url
    return filename.endsWith(".torrent", ignoreCase = true) ||
        (acceptLegacyPlaybackPath && filename.endsWith("torrent")) ||
        parsed?.isSameOrigin(serverUrl) == true
}

private fun HttpUrl.isSameOrigin(serverUrl: String): Boolean {
    val server = serverUrl.toHttpUrlOrNull() ?: return false
    return scheme == server.scheme && host == server.host && port == server.port
}
