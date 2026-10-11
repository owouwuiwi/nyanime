// Modified for Nyanime.
package eu.kanade.presentation.entries.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import coil3.Image
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import eu.kanade.presentation.privacy.nsfwPrivacy
import eu.kanade.tachiyomi.R
import kotlinx.coroutines.Dispatchers
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeCover
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.MangaCover

enum class ItemCover(val ratio: Float) {
    Square(1f / 1f),
    Book(2f / 3f),
    Thumb(16f / 9f),
    ;

    @Composable
    operator fun invoke(
        data: Any?,
        modifier: Modifier = Modifier,
        contentDescription: String = "",
        shape: Shape = MaterialTheme.shapes.extraSmall,
        onClick: (() -> Unit)? = null,
        initialPainter: Painter? = null,
        onPainterReady: (Painter) -> Unit = {},
        crossfade: Boolean = true,
        onImageReady: (Image) -> Unit = {},
    ) {
        val context = LocalContext.current
        val request = remember(context, data, crossfade) {
            val cover = (data as? ImageRequest)?.data ?: data
            val readsLocalCover = cover is AnimeCover || cover is MangaCover || cover is Anime || cover is Manga
            if (crossfade && !readsLocalCover) {
                data
            } else {
                val builder = (data as? ImageRequest)?.newBuilder() ?: ImageRequest.Builder(context).data(data)
                // The artwork cache key checks for a locally saved cover before every memory lookup.
                if (readsLocalCover) builder.interceptorCoroutineContext(Dispatchers.IO)
                if (!crossfade) builder.crossfade(false)
                builder.build()
            }
        }
        AsyncImage(
            model = request,
            placeholder = initialPainter ?: ColorPainter(CoverPlaceholderColor),
            onSuccess = {
                onPainterReady(it.painter)
                onImageReady(it.result.image)
            },
            error = initialPainter ?: painterResource(R.drawable.cover_error),
            contentDescription = contentDescription,
            modifier = modifier
                .nsfwPrivacy(data)
                .aspectRatio(ratio)
                .clip(shape)
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            role = Role.Button,
                            onClick = onClick,
                        )
                    } else {
                        Modifier
                    },
                ),
            contentScale = ContentScale.Crop,
        )
    }
}

private val CoverPlaceholderColor = Color(0x1F888888)
