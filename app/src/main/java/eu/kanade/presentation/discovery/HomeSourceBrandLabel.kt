package eu.kanade.presentation.discovery

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
    compactFallback: HomeSourceBrandMark? = null,
) {
    val dark = LocalDarkTheme.current
    val marks = remember(brand, dark) { brand?.forTheme(dark).orEmpty() }
    val icons = remember(compactFallback, dark) { compactFallback?.forTheme(dark).orEmpty() }
    var attempt by remember(marks, icons) { mutableIntStateOf(0) }
    val index = attempt
    val showCompact = index >= marks.size
    val asset = if (showCompact) icons.getOrNull(index - marks.size) else marks[index]
    val compactSlot = if (icons.isEmpty()) 0.dp else imageHeight + 6.dp
    Box(
        modifier.heightIn(min = if (marks.isEmpty() && icons.isEmpty()) 0.dp else imageHeight)
            .clearAndSetSemantics { text = AnnotatedString(label) },
        contentAlignment = Alignment.Center,
    ) {
        key(asset, showCompact) {
            var displayed by remember { mutableStateOf(false) }
            val onUnavailable = {
                displayed = false
                if (attempt == index) attempt++
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (compactSlot > 0.dp) {
                    Box(Modifier.width(compactSlot)) {
                        if (showCompact && asset != null) {
                            HomeSourceLogoImage(
                                asset, imageHeight, imageHeight, Modifier.size(imageHeight),
                                onDisplayed = { displayed = true },
                                onUnavailable = onUnavailable,
                            )
                        }
                    }
                }
                Text(
                    label,
                    Modifier.offset(x = if (showCompact && displayed) 0.dp else -(compactSlot / 2))
                        .alpha(if (!showCompact && displayed) 0f else 1f),
                    color = color,
                    style = style,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!showCompact && asset != null) {
                HomeSourceLogoImage(
                    asset, logoDecodeWidth, imageHeight, Modifier.matchParentSize(),
                    onDisplayed = { displayed = true },
                    onUnavailable = onUnavailable,
                )
            }
        }
    }
}

@Composable
private fun HomeSourceLogoImage(
    asset: HomeSourceLogoAsset,
    decodeWidth: Dp,
    decodeHeight: Dp,
    modifier: Modifier,
    onDisplayed: () -> Unit,
    onUnavailable: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val width = with(density) { decodeWidth.roundToPx() }
    val height = with(density) { decodeHeight.roundToPx() }
    val iconSize = with(density) { extensionIconDecodeSize.roundToPx() }
    val model by produceState<Any?>(null, asset, context, iconSize) {
        if (asset is HomeSourceLogoAsset.Remote) {
            value = asset.url
        } else {
            value = withContext(Dispatchers.IO) { context.loadSourceLogo(asset, iconSize) }
            if (value == null) onUnavailable()
        }
    }
    val data = model ?: return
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
        modifier = modifier,
        contentScale = ContentScale.Fit,
        onSuccess = { onDisplayed() },
        onError = { onUnavailable() },
    )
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
