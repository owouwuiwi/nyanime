// Modified for Nyanime.
package eu.kanade.tachiyomi.ui.player.loader

import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Hoster.Companion.toHosterList
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.animesource.online.ParsedAnimeHttpSource
import eu.kanade.tachiyomi.source.sourceValueOrNull
import nyanime.extension.internal.layerHosterVideos
import nyanime.extension.internal.layerReplacementHosters
import nyanime.extension.internal.layerSortVideos
import nyanime.extension.internal.layerVideoWithUrl
import tachiyomi.core.common.util.lang.awaitSingle
import java.io.IOException
import java.lang.reflect.Modifier
import kotlin.coroutines.Continuation

/**
 * Select one source API before issuing a request. An empty response or an extension error
 * belongs to that request and must never trigger a second request through the legacy API.
 */
@Suppress("DEPRECATION")
internal suspend fun AnimeSource.playbackHosters(episode: SEpisode): List<Hoster> = try {
    layerReplacementHosters(episode) ?: when {
        this is AnimeHttpSource -> {
            if (hasHosterParser()) {
                getHosterList(episode).sortHosters()
            } else {
                getVideoList(episode).sortVideos().toHosterList()
            }
        }
        implementsPlayback("getHosterList", SEpisode::class.java, Continuation::class.java) -> getHosterList(episode)
        implementsPlayback("getVideoList", SEpisode::class.java, Continuation::class.java) ->
            getVideoList(episode).toHosterList()
        implementsPlayback(
            "fetchVideoList",
            SEpisode::class.java,
        ) -> fetchVideoList(episode).awaitSingle().toHosterList()
        else -> emptyList()
    }
} catch (error: LinkageError) {
    throw IOException("Incompatible source playback API", error)
} catch (error: NotImplementedError) {
    throw IOException("Missing source playback implementation", error)
}

internal suspend fun AnimeSource.playbackVideos(hoster: Hoster): List<Video> {
    val videos = hoster.videoList ?: run {
        // A partial layer can defer to the catalogue default, which calls itself.
        // Require an actual resolver even when a player layer is registered.
        if (this is AnimeCatalogueSource &&
            this !is AnimeHttpSource &&
            !implementsPlayback("getVideoList", Hoster::class.java, Continuation::class.java)
        ) {
            return emptyList()
        }
        layerHosterVideos(hoster)
    }
    if (this !is AnimeHttpSource) return videos.filter { it.hasPlaybackUrl() && !it.usesHttpServer() }
    // Ext lib < 1.6 uses the literal "null" to request URL extraction. A broken entry
    // must not discard the other qualities returned by the same hoster.
    return layerSortVideos(
        videos.mapNotNull { video ->
            if (video.videoUrl != "null") video else sourceValueOrNull { layerVideoWithUrl(video) }
        },
    )
}

internal fun Video.hasPlaybackUrl(): Boolean = videoUrl.isNotBlank() && videoUrl != "null"

private fun AnimeSource.implementsPlayback(name: String, vararg parameters: Class<*>): Boolean {
    val method = try {
        javaClass.getMethod(name, *parameters)
    } catch (_: NoSuchMethodException) {
        return false
    }
    // Kotlin's compatibility bridges are declared on the concrete class too.
    // A bridge into the catalogue default is not an implemented playback operation.
    return !method.isBridge &&
        method.declaringClass != AnimeSource::class.java &&
        method.declaringClass != AnimeCatalogueSource::class.java &&
        !Modifier.isAbstract(method.modifiers)
}

private fun AnimeHttpSource.hasHosterParser(): Boolean {
    var current: Class<*> = javaClass
    while (current != AnimeHttpSource::class.java && current != ParsedAnimeHttpSource::class.java) {
        if (current.declaredMethods.any {
                !it.isBridge &&
                    when (it.name) {
                        "getHosterList" -> it.parameterTypes.contentEquals(
                            arrayOf(SEpisode::class.java, Continuation::class.java),
                        )
                        "hosterListRequest", "hosterListParse", "hosterListSelector" -> true
                        else -> false
                    }
            }
        ) {
            return true
        }
        current = current.superclass ?: break
    }
    return false
}
