package eu.kanade.presentation.discovery

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R

/** No catalogue model or remote requests are created before an installed source is usable. */
@Composable
fun HomeEmptyContent(onDownloads: () -> Unit, onStore: () -> Unit) {
    Box(
        Modifier.fillMaxSize().padding(top = LocalHomeContentInset.current)
            .padding(bottom = eu.kanade.tachiyomi.ui.home.LocalFloatingNavigationInset.current)
            .padding(horizontal = 24.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 340.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            EmptyHomePosters()
            Text(
                stringResource(R.string.home_no_extensions_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.home_no_extensions_summary),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            val shape = RoundedCornerShape(12.dp)
            val colors = MaterialTheme.colorScheme
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onStore,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    shape = shape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.onSurface,
                        contentColor = colors.surface,
                    ),
                ) {
                    Icon(Icons.Filled.Add, null, Modifier.size(22.dp))
                    Text(stringResource(R.string.home_no_extensions_store), Modifier.padding(start = 8.dp))
                }
                Button(
                    onClick = onDownloads,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    shape = shape,
                    border = BorderStroke(1.dp, colors.onSurface.copy(alpha = .14f)),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.onSurface.copy(alpha = .09f),
                        contentColor = colors.onSurface,
                    ),
                ) {
                    Icon(Icons.Outlined.Download, null, Modifier.size(20.dp))
                    Text(stringResource(R.string.home_empty_downloads), Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

/** Three original, decorative landscapes. There are no fake titles or remote thumbnails. */
@Composable
private fun EmptyHomePosters() {
    Canvas(Modifier.width(310.dp).aspectRatio(310f / 226f)) {
        scale(size.width / 310f, pivot = Offset.Zero) {
            drawCircle(
                Brush.radialGradient(listOf(Color(0x66BF243A), Color.Transparent), Offset(155f, 115f), 110f),
                radius = 110f,
                center = Offset(155f, 115f),
            )
            rotate(-15f, Offset(94f, 175f)) {
                translate(44f, 44f) { landscapePoster(Color(0xFF372667), Color(0xFFFF8B79), 1) }
            }
            rotate(15f, Offset(216f, 175f)) {
                translate(154f, 44f) { landscapePoster(Color(0xFF11234C), Color(0xFF71D8D6), 2) }
            }
            translate(99f, 15f) { landscapePoster(Color(0xFF490A25), Color(0xFFFF4C37), 3) }
        }
    }
}

private fun DrawScope.landscapePoster(sky: Color, light: Color, layer: Int) {
    val frame = Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, 112f, 168f), CornerRadius(10f))) }
    drawPath(frame, Color.Black.copy(alpha = .2f), style = Stroke(5f))
    clipPath(frame) {
        drawRect(Brush.verticalGradient(listOf(sky, light, Color(0xFFFFC499)), endY = 138f))
        repeat(23) { i ->
            val x = ((i * 43 + layer * 11) % 111).toFloat()
            val y = ((i * i * 31 + layer * 7) % 72).toFloat()
            drawCircle(Color.White.copy(alpha = .58f), if (i % 5 == 0) .9f else .45f, Offset(x, y))
        }
        val sun = Offset(56f + (layer % 3) * 13f, 69f)
        drawCircle(Color.White.copy(alpha = .16f), 33f, sun)
        drawCircle(Color(0xFFFFE5B1), 25f, sun)
        repeat(3) { range ->
            val ridge = Path().apply {
                moveTo(0f, 168f)
                repeat(9) { x ->
                    val peak = ((x * 53 + layer * 3 + range * 11) % 34).toFloat()
                    lineTo(x * 14f, 70f + 22f * range + peak)
                }
                lineTo(112f, 168f)
                close()
            }
            drawPath(ridge, if (range == 2) Color(0xFF160F21) else sky.copy(alpha = .45f + range * .26f))
        }
    }
    drawPath(
        frame,
        Brush.linearGradient(listOf(Color(0x99FFFFFF), Color(0x22FFFFFF)), end = Offset(90f, 140f)),
        style = Stroke(1.2f),
    )
}
