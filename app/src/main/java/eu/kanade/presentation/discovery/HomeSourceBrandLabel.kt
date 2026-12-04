package eu.kanade.presentation.discovery

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import eu.kanade.presentation.theme.LocalDarkTheme
import eu.kanade.tachiyomi.data.coil.ArtworkRequestPolicy
import eu.kanade.tachiyomi.data.coil.artworkTimeout
import eu.kanade.tachiyomi.data.imported.ImportedApkLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.discovery.HomeSourceBrandMark
import tachiyomi.domain.discovery.HomeSourceLogoAsset
import java.io.DataInputStream
import java.util.zip.ZipFile

private const val MAX_ARCHIVED_LOGO_BYTES = 512 * 1_024
private val logoDecodeWidth = 240.dp
private val extensionIconDecodeSize = 96.dp

/** Text owns the slot and its accessible name even when an image draws over it. */
@Composable
internal fun HomeSourceBrandLabel(
    brand: HomeSourceBrandMark?,
    label: String,
    color: Color,
    style: TextStyle,
    imageHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val dark = LocalDarkTheme.current
    val assets = remember(brand, dark) { brand?.forTheme(dark).orEmpty() }
    var attempt by remember(assets) { mutableIntStateOf(0) }
    val index = attempt
    val asset = assets.getOrNull(index)
    Box(
        modifier.heightIn(min = if (brand == null) 0.dp else imageHeight)
            .clearAndSetSemantics { text = AnnotatedString(label) },
        contentAlignment = Alignment.Center,
    ) {
        key(asset) {
            var displayed by remember { mutableStateOf(false) }
            Text(
                label,
                Modifier.alpha(if (displayed) 0f else 1f),
                color = color,
                style = style,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (asset != null) {
                val context = LocalContext.current
                val density = LocalDensity.current
                val width = with(density) { logoDecodeWidth.roundToPx() }
                val height = with(density) { imageHeight.roundToPx() }
                val iconSize = with(density) { extensionIconDecodeSize.roundToPx() }
                val model by produceState<Any?>(null, asset, context, iconSize) {
                    when (asset) {
                        is HomeSourceLogoAsset.Remote -> value = asset.url
                        else -> {
                            value = withContext(Dispatchers.IO) { context.loadSourceLogo(asset, iconSize) }
                            if (value == null && attempt == index) attempt++
                        }
                    }
                }
                val data = model
                if (data != null) {
                    val request = remember(context, asset, data, width, height) {
                        ImageRequest.Builder(context)
                            .data(data)
                            .size(width, height)
                            .memoryCacheKey("home-provider-logo:$asset:$width:$height")
                            .artworkTimeout(ArtworkRequestPolicy.HOME_TIMEOUT_MILLIS)
                            .build()
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Fit,
                        onSuccess = { displayed = true },
                        onError = {
                            displayed = false
                            if (attempt == index) attempt++
                        },
                    )
                }
            }
        }
    }
}

private fun Context.loadSourceLogo(asset: HomeSourceLogoAsset, iconSize: Int): Any? = runCatching {
    when (asset) {
        is HomeSourceLogoAsset.Archive -> ZipFile(asset.apk).use { archive ->
            val entry = archive.getEntry(asset.path) ?: return null
            if (entry.isDirectory || entry.size !in 1..MAX_ARCHIVED_LOGO_BYTES.toLong()) return null
            archive.getInputStream(entry).use { input ->
                val bytes = ByteArray(entry.size.toInt())
                DataInputStream(input).readFully(bytes)
                bytes.takeIf { input.read() == -1 }
            }
        }
        is HomeSourceLogoAsset.ExtensionIcon -> loadExplicitExtensionIcon(asset.packageName, iconSize)
        is HomeSourceLogoAsset.Remote -> asset.url
    }
}.getOrNull()

@Suppress("DEPRECATION")
private fun Context.loadExplicitExtensionIcon(packageName: String, size: Int): Bitmap? {
    val apk = ImportedApkLoader.path(this, packageName)
    val info = if (apk != null) {
        packageManager.getPackageArchiveInfo(apk, 0)?.applicationInfo?.apply {
            sourceDir = apk
            publicSourceDir = apk
        }
    } else {
        packageManager.getApplicationInfo(packageName, 0)
    }
    return info?.takeIf { it.icon != 0 }?.loadIcon(packageManager)?.toBitmap(size, size)
}
