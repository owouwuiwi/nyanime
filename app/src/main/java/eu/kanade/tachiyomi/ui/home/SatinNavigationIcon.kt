package eu.kanade.tachiyomi.ui.home

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.NyanimeSatinPalette

private const val GLYPH_VIEWPORT = 24f
private const val DETAIL_WIDTH = 1.45f
private const val SHEEN_WIDTH = .95f
private const val FILL_GRADIENT_START_X = .10f
private const val FILL_GRADIENT_RUN_X = .62f

internal enum class SatinNavigationGlyph(
    facePath: String,
    sheenPath: String,
    detailPath: String? = null,
    private val edgeWidth: Float = 1.42f,
) {
    Home(
        facePath = "M3 10.6 11.2 3.7a1.2 1.2 0 0 1 1.6 0l8.2 6.9-1.8 1.2-.9-.6" +
            "v7.5a1 1 0 0 1-1 1h-3.4V15h-3.8v4.7H6.7a1 1 0 0 1-1-1v-7.5l-.9.6Z",
        sheenPath = "M5.6 9.2 10.7 5",
    ),
    Library(
        facePath = "M8 4.2h10.3c.9 0 1.6.7 1.6 1.6v10.4H8.9c-.5 0-.9-.4-.9-.9Z",
        sheenPath = "M9.9 5.9h2.2",
        detailPath = "M4.6 7.3v11.1a1 1 0 0 0 1 1h11.8M13.3 4.2v6.2l1.75-1.3 1.75 1.3V4.2",
    ),
    Search(
        facePath = "M17.5 10.2a6.4 6.4 0 1 1-12.8 0 6.4 6.4 0 1 1 12.8 0Z",
        sheenPath = "M6.7 10a4.4 4.4 0 0 1 3.4-4",
        detailPath = "M15.6 14.7 20 19.1",
    ),
    Releases(
        facePath = "M6 5.3h12a1.8 1.8 0 0 1 1.8 1.8v11a1.5 1.5 0 0 1-1.5 1.5" +
            "H5.7a1.5 1.5 0 0 1-1.5-1.5v-11A1.8 1.8 0 0 1 6 5.3Z",
        sheenPath = "M6.4 11.6h4",
        detailPath = "M4.2 9.8h15.6M8 3.7v3.1m8-3.1v3.1M8 13.6h.15m3.8 0h.15m3.8 0h.15m-8.05 3h.15m3.8 0h.15",
    ),
    More(
        facePath = "M7.6 12a1.55 1.55 0 1 1-3.1 0 1.55 1.55 0 1 1 3.1 0" +
            "Zm5.95 0a1.55 1.55 0 1 1-3.1 0 1.55 1.55 0 1 1 3.1 0" +
            "Zm5.95 0a1.55 1.55 0 1 1-3.1 0 1.55 1.55 0 1 1 3.1 0Z",
        sheenPath = "M5.8 11.45h.2m5.75 0h.2m5.75 0h.2",
        edgeWidth = 1f,
    ),
    ;

    private val face: List<PathNode>
    private val sheen = PathParser().parsePathString(sheenPath).toNodes()
    private val detail = detailPath?.let { PathParser().parsePathString(it).toNodes() }
    private val fillStart: Offset
    private val fillEnd: Offset

    init {
        val parser = PathParser().parsePathString(facePath)
        face = parser.toNodes()
        val bounds = parser.toPath().getBounds()
        // Convert the mockup's bounding-box gradient into viewport coordinates.
        fillStart = Offset(bounds.left + bounds.width * FILL_GRADIENT_START_X, bounds.top)
        val normal = Offset(FILL_GRADIENT_RUN_X / bounds.width, 1f / bounds.height)
        val length = (FILL_GRADIENT_RUN_X * FILL_GRADIENT_RUN_X + 1f) /
            (normal.x * normal.x + normal.y * normal.y)
        fillEnd = fillStart + normal * length
    }

    private val lightVector by lazy { buildVector(lightSatin) }
    private val darkVector by lazy { buildVector(darkSatin) }
    private val pearlVector by lazy { buildVector(pearl) }

    fun vector(highlighted: Boolean, dark: Boolean): ImageVector = when {
        highlighted && dark -> pearlVector
        dark -> darkVector
        else -> lightVector
    }

    private fun buildVector(palette: SatinIconPalette): ImageVector {
        val fill = Brush.linearGradient(
            0f to palette.top,
            palette.middleStop to palette.middle,
            1f to palette.bottom,
            start = fillStart,
            end = fillEnd,
        )
        return ImageVector.Builder(
            "Satin $name",
            GLYPH_VIEWPORT.dp,
            GLYPH_VIEWPORT.dp,
            GLYPH_VIEWPORT,
            GLYPH_VIEWPORT,
        ).apply {
            addSatinPath(face, palette.edge, edgeWidth, fill)
            detail?.let { addSatinPath(it, palette.edge, DETAIL_WIDTH) }
            addSatinPath(sheen, Color.White.copy(alpha = palette.sheenOpacity), SHEEN_WIDTH)
        }.build()
    }
}

@Composable
internal fun SatinNavigationIcon(glyph: SatinNavigationGlyph, highlighted: Boolean) {
    val dark = MaterialTheme.colorScheme.surfaceContainerHigh.luminance() < .5f
    val vector = glyph.vector(highlighted, dark)
    Icon(imageVector = vector, contentDescription = null, tint = Color.Unspecified)
}

private fun ImageVector.Builder.addSatinPath(
    path: List<PathNode>,
    stroke: Color,
    width: Float,
    fill: Brush? = null,
) {
    addPath(
        pathData = path,
        fill = fill,
        stroke = SolidColor(stroke),
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    )
}

private class SatinIconPalette(
    val top: Color,
    val middleStop: Float,
    val middle: Color,
    val bottom: Color,
    val edge: Color,
    val sheenOpacity: Float,
)

private val darkSatin = SatinIconPalette(
    top = NyanimeSatinPalette.dark.top.copy(alpha = .56f),
    middleStop = .50f,
    middle = NyanimeSatinPalette.dark.middle.copy(alpha = .30f),
    bottom = NyanimeSatinPalette.dark.bottom.copy(alpha = .14f),
    edge = NyanimeSatinPalette.dark.edge,
    sheenOpacity = .62f,
)

private val lightSatin = SatinIconPalette(
    top = NyanimeSatinPalette.light.top.copy(alpha = .90f),
    middleStop = .60f,
    middle = NyanimeSatinPalette.light.middle.copy(alpha = .60f),
    bottom = NyanimeSatinPalette.light.bottom.copy(alpha = .47f),
    edge = NyanimeSatinPalette.light.edge,
    sheenOpacity = .76f,
)

private val pearl = SatinIconPalette(
    top = NyanimeSatinPalette.active.top.copy(alpha = .72f),
    middleStop = .57f,
    middle = NyanimeSatinPalette.active.middle.copy(alpha = .44f),
    bottom = NyanimeSatinPalette.active.bottom.copy(alpha = .22f),
    edge = NyanimeSatinPalette.active.edge,
    sheenOpacity = .62f,
)
