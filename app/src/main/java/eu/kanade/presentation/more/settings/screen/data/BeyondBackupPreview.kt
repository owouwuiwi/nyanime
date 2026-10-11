package eu.kanade.presentation.more.settings.screen.data

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import eu.kanade.tachiyomi.R
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource as localized

private val Night = Color(0xFF191A2B)

@Composable
internal fun BeyondBackupFrame(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.aspectRatio(1f).clipToBounds().drawWithCache {
            val light = Brush.radialGradient(
                colors = listOf(Color(0xFF313148), Night),
                radius = size.minDimension * 0.71f,
            )
            val step = 18.dp.toPx()
            val radius = 0.75.dp.toPx()
            val dot = Color(0x389E93E8)
            onDrawBehind {
                drawRect(light)
                var row = 0
                var y = step / 2
                while (y < size.height) {
                    var x = if (row % 2 == 0) step / 2 else step
                    while (x < size.width) {
                        drawCircle(dot, radius, Offset(x, y))
                        x += step
                    }
                    row++
                    y += step
                }
            }
        },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** Older exports can lack a recorded mode. Never infer photo support from a file name or size. */
internal fun backupImageAdvice(optical: Boolean?): Int = when (optical) {
    true -> R.string.backup_static_photo_ready
    false -> R.string.backup_static_digital
    null -> R.string.backup_static_original
}

@Composable
internal fun BeyondBackupPreview(uri: Uri, modifier: Modifier = Modifier, optical: Boolean? = null) {
    var open by remember(uri) { mutableStateOf(false) }
    val label = stringResource(R.string.backup_static_preview)
    BeyondBackupFrame(
        modifier = modifier.clickable(role = Role.Button, onClickLabel = label) { open = true },
    ) {
        BackupPixels(uri = uri, targetSize = 768, modifier = Modifier.fillMaxSize(0.86f))
    }
    if (open) BeyondBackupDialog(uri, optical = optical, onDismiss = { open = false })
}

@Composable
internal fun BeyondBackupDialog(uri: Uri, optical: Boolean? = null, onDismiss: () -> Unit) {
    var zoom by remember(uri) { mutableFloatStateOf(1f) }
    var pan by remember(uri) { mutableStateOf(Offset.Zero) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().background(Night).safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                BeyondBackupFrame(
                    modifier = Modifier.pointerInput(uri) {
                        detectTransformGestures { centroid, drag, scale, _ ->
                            val next = (zoom * scale).coerceIn(1f, 6f)
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val shifted = pan + drag + (pan + center - centroid) * (next / zoom - 1f)
                            val limit = size.width * (next - 1f) / 2f
                            pan = Offset(shifted.x.coerceIn(-limit, limit), shifted.y.coerceIn(-limit, limit))
                            zoom = next
                        }
                    },
                ) {
                    BackupPixels(
                        uri = uri,
                        targetSize = 2048,
                        modifier = Modifier.fillMaxSize(0.96f).graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = pan.x
                            translationY = pan.y
                        },
                    )
                }
            }
            Text(
                text = stringResource(
                    if (optical == false) R.string.backup_static_required else R.string.backup_static_original,
                ),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            Row(
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    enabled = zoom > 1f,
                    onClick = {
                        zoom = (zoom / 1.5f).coerceAtLeast(1f)
                        pan = Offset.Zero
                    },
                ) {
                    Icon(
                        Icons.Outlined.Remove,
                        contentDescription = stringResource(R.string.backup_static_zoom_out),
                        tint = if (zoom > 1f) Color.White else Color.Gray,
                    )
                }
                Text("${(zoom * 100).toInt()}%", color = Color.White)
                IconButton(enabled = zoom < 6f, onClick = { zoom = (zoom * 1.5f).coerceAtMost(6f) }) {
                    Icon(
                        Icons.Outlined.Add,
                        contentDescription = stringResource(R.string.backup_static_zoom_in),
                        tint = if (zoom < 6f) Color.White else Color.Gray,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = localized(MR.strings.action_close),
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

/** Show the exported pixels, never the source illustration. No copy of the user's backup is cached. */
@Composable
private fun BackupPixels(uri: Uri, targetSize: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var loading by remember(uri) { mutableStateOf(true) }
    var failed by remember(uri) { mutableStateOf(false) }
    val request = remember(context, uri, targetSize) {
        ImageRequest.Builder(context).data(uri).size(targetSize)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.DISABLED)
            .build()
    }
    AsyncImage(
        model = request,
        contentScale = ContentScale.Fit,
        contentDescription = stringResource(R.string.backup_static_preview),
        modifier = modifier,
        onSuccess = {
            loading = false
            failed = false
        },
        onError = {
            loading = false
            failed = true
        },
    )
    if (loading) CircularProgressIndicator(color = Color.White)
    if (failed) {
        Text(
            text = stringResource(R.string.backup_static_preview_error),
            color = Color.White,
            modifier = Modifier.padding(16.dp),
        )
    }
}
