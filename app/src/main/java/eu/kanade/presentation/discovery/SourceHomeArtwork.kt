package eu.kanade.presentation.discovery

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.tachiyomi.data.coil.ArtworkHttpException
import eu.kanade.tachiyomi.data.coil.ArtworkRequestPolicy
import eu.kanade.tachiyomi.data.coil.artworkTimeout
import eu.kanade.tachiyomi.data.coil.useBackground
import eu.kanade.tachiyomi.data.discovery.SourceHomeArtworkResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.asAnimeCover
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.asMangaCover
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

internal val LocalSourceHomeArtworkMotion = staticCompositionLocalOf { true }

@Composable
internal fun rememberHomeThumbnailRequest(data: Any?): ImageRequest {
    val context = LocalContext.current
    return remember(context, data) {
        (if (data is ImageRequest) data.newBuilder() else ImageRequest.Builder(context).data(data))
            .crossfade(false).build()
    }
}

/** Retries only a failed image. Refresh and retry reuse healthy caches and never alter library data. */
@Composable
fun SourceHomeArtwork(
    data: Any,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    background: Boolean = false,
    refreshKey: Int = 0,
    imageLoader: ImageLoader = SingletonImageLoader.get(LocalContext.current),
    initialPainter: Painter? = null,
    animateAppearance: Boolean = LocalSourceHomeArtworkMotion.current,
    allowDetailLookup: Boolean = true,
    onPainterReady: (Painter) -> Unit = {},
) {
    val reduceMotion = !animateAppearance || !appMotionEnabled()
    val latestData by rememberUpdatedState(data)
    key(sourceHomeArtworkIdentity(data)) {
        var previousPainter by remember { mutableStateOf(initialPainter) }
        key(background, allowDetailLookup, sourceHomeArtworkRevision(data, background)) {
            var attempt by remember { mutableIntStateOf(0) }
            var failure by remember { mutableStateOf<Throwable?>(null) }
            var artwork by remember { mutableStateOf(data) }
            var useBackground by remember { mutableStateOf(background) }
            var detailsAttempted by remember { mutableStateOf(false) }
            var recovering by remember { mutableStateOf(false) }
            var manualRetry by remember { mutableStateOf(false) }
            var lastRefreshKey by remember { mutableIntStateOf(refreshKey) }
            val context = LocalContext.current
            val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
            val active = lifecycle.isAtLeast(Lifecycle.State.STARTED)
            val request = remember(artwork, useBackground, attempt, context) {
                val model = when (val image = artwork) {
                    is Anime -> if (useBackground) image else image.asAnimeCover()
                    is Manga -> image.asMangaCover()
                    else -> image
                }
                ImageRequest.Builder(context).data(model).useBackground(useBackground)
                    .interceptorCoroutineContext(Dispatchers.IO)
                    .artworkTimeout(ArtworkRequestPolicy.HOME_TIMEOUT_MILLIS)
                    .crossfade(false)
                    // A failed decode must not keep rereading an unusable disk entry on retry.
                    .diskCachePolicy(if (attempt == 0) CachePolicy.ENABLED else CachePolicy.WRITE_ONLY)
                    .build()
            }
            LaunchedEffect(refreshKey) {
                if (lastRefreshKey == refreshKey) return@LaunchedEffect
                lastRefreshKey = refreshKey
                // Refresh recovers failures; healthy and resolved artwork keeps its painter
                // and request instead of restarting every visible cell in the same frame.
                if (failure != null) {
                    failure = null
                    detailsAttempted = false
                    manualRetry = true
                    attempt++
                }
            }
            LaunchedEffect(failure, active) {
                if (!active) return@LaunchedEffect
                val error = failure ?: return@LaunchedEffect
                val anime = latestData as? Anime
                if (anime != null && useBackground && !anime.thumbnailUrl.isNullOrBlank()) {
                    useBackground = false
                    failure = null
                    return@LaunchedEffect
                }
                if (anime != null &&
                    allowDetailLookup &&
                    !detailsAttempted &&
                    (error is IllegalStateException || error is ArtworkHttpException && error.code in listOf(404, 410))
                ) {
                    recovering = true
                    try {
                        val resolved = Injekt.get<SourceHomeArtworkResolver>().resolve(anime, refresh = manualRetry)
                        detailsAttempted = true
                        val cover = resolved.cover ?: anime.thumbnailUrl
                        val backdrop = resolved.background ?: anime.backgroundUrl
                        check(!cover.isNullOrBlank() || useBackground && !backdrop.isNullOrBlank()) {
                            "No cover available"
                        }
                        artwork = anime.copy(thumbnailUrl = cover, backgroundUrl = backdrop)
                        failure = null
                        attempt++
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (cause: Exception) {
                        detailsAttempted = true
                        failure = cause
                    } finally {
                        recovering = false
                    }
                    return@LaunchedEffect
                }
                if (ArtworkRequestPolicy.shouldRetry(error, attempt)) {
                    delay(ArtworkRequestPolicy.RETRY_DELAY_MILLIS)
                    failure = null
                    attempt++
                }
            }
            Box(modifier, contentAlignment = Alignment.Center) {
                ArtworkPlaceholder(Modifier.fillMaxSize())
                if (!active && previousPainter != null) {
                    Image(
                        painter = previousPainter!!,
                        contentDescription = contentDescription,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                if (active) {
                    key(attempt) {
                        val success: (Painter) -> Unit = { painter ->
                            previousPainter = painter
                            onPainterReady(painter)
                            failure = null
                        }
                        if (reduceMotion) {
                            AsyncImage(
                                model = request,
                                contentDescription = contentDescription,
                                imageLoader = imageLoader,
                                modifier = Modifier.fillMaxSize(),
                                placeholder = previousPainter,
                                error = previousPainter,
                                contentScale = ContentScale.Crop,
                                onSuccess = { success(it.painter) },
                                onError = { failure = it.result.throwable },
                            )
                        } else {
                            FadingAsyncImage(
                                model = request,
                                imageLoader = imageLoader,
                                contentDescription = contentDescription,
                                modifier = Modifier.fillMaxSize(),
                                previousPainter = previousPainter,
                                onSuccess = { success(it.painter) },
                                onError = { failure = it.result.throwable },
                            )
                        }
                    }
                }
                if (failure != null && !recovering) {
                    IconButton(
                        modifier = Modifier.align(Alignment.BottomEnd),
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.55f),
                            contentColor = Color.White,
                        ),
                        onClick = {
                            failure = null
                            detailsAttempted = false
                            manualRetry = true
                            attempt++
                        },
                    ) {
                        Icon(Icons.Outlined.Refresh, stringResource(AYMR.strings.home_artwork_retry))
                    }
                }
            }
        }
    }
}

/** A still, low-contrast placeholder avoids continuous animation work for off-screen rows. */
@Composable
fun ArtworkPlaceholder(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.background(
            Brush.linearGradient(listOf(colors.surfaceContainerHigh, colors.surfaceContainerLowest)),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Outlined.Image,
            contentDescription = null,
            tint = colors.onSurface.copy(alpha = 0.12f),
            modifier = Modifier.size(32.dp),
        )
    }
}
