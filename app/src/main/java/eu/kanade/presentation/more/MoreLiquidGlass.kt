package eu.kanade.presentation.more

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import eu.kanade.presentation.discovery.LocalHomeContentActive
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.theme.LocalDarkTheme
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.presentation.util.formatEpisodeNumber
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.history.HistoriesTab
import eu.kanade.tachiyomi.ui.more.MoreRecentActivity
import eu.kanade.tachiyomi.util.system.DeviceUtil
import kotlin.math.abs
import kotlin.math.roundToInt
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import androidx.compose.ui.res.stringResource as androidStringResource

private val ActivityCorner = 30.dp
private val ActivityInset = 16.dp
private val ActivityShape = RoundedCornerShape(ActivityCorner)
private val GlassShape = RoundedCornerShape(22.dp)
private val BackdropDark = Color(0xFF1F1119)
private val BackdropRose = Color(0xFF663047)
private val BackdropWarmShade = Color(0xFF311A10)
private val BackdropWarmGlow = Color(0xFFB32D18)
private val ActivityForeground = Color(0xFFFFF8FA)
private val ActivityMuted = Color(0xFFEACBD5)
private val ActivityAccent = Color(0xFFFFA9B9)
private val WarmActivityMuted = Color(0xFFFFE0C1)
private val WarmActivityAccent = Color(0xFFFFBA70)
private val GlassTint = Color(0xFF211520)
private val WarmGlassTint = Color(0xFF371C11)
private val glassLensDepth = 13.dp
private val glassRestRefraction = 22.dp
private const val GLASS_REST_LIGHT_ANGLE = 49f
private const val GLASS_LIGHT_SWEEP = 19f
private const val ARTWORK_WIDTH = .56f
private val GlassHighlight = Highlight(width = 1.15.dp, style = HighlightStyle.Default(angle = GLASS_REST_LIGHT_ANGLE))
private val LightGlassAtmosphere = Color(0xFFFFB970)
private val LightGlassReflection = Color(0xFFFF8B43)
private val DarkGlassAtmosphere = Color(0xFF7C332E)
private val DarkGlassReflection = Color(0xFF8F422E)

@Composable
internal fun MoreActivityCard(
    activity: MoreRecentActivity?,
    actions: MoreActions,
    inlineActions: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val canRefract = moreRefractionAvailable()
    val dark = LocalDarkTheme.current
    val activityAccent = if (dark) ActivityAccent else WarmActivityAccent
    val activityMuted = if (dark) ActivityMuted else WarmActivityMuted
    val showArtwork = activity != null && LocalDensity.current.fontScale <= 1.5f
    val motion = appMotionEnabled()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var heroSize by remember { mutableStateOf(IntSize.Zero) }
    val artwork = if (showArtwork) activity.cover else null
    val request = remember(artwork, heroSize, context) {
        if (artwork == null || heroSize.width <= 0 || heroSize.height <= 0) {
            null
        } else {
            ImageRequest.Builder(context).data(artwork)
                .size((heroSize.width * ARTWORK_WIDTH).roundToInt().coerceAtLeast(1), heroSize.height)
                .crossfade(false)
                .build()
        }
    }
    val painter = if (request == null) {
        null
    } else {
        val image = rememberAsyncImagePainter(request, contentScale = ContentScale.Crop)
        val state by image.state.collectAsState()
        (state as? AsyncImagePainter.State.Success)?.painter
    }
    val scene = remember(rtl, heroSize, dark) { MoreArtworkScene(rtl, heroSize, dark) }
    val sceneLayer = rememberGraphicsLayer()
    val backdrop = if (canRefract && (!showArtwork || painter != null)) {
        // Backdrop records this canvas. A newly decoded image must invalidate the recorded
        // optics even if there is no interaction or layout change.
        key(scene, painter) {
            rememberCanvasBackdrop {
                if (heroSize.width <= 0 || heroSize.height <= 0) {
                    drawRect(scene.shade)
                } else {
                    val insetPx = ActivityInset.roundToPx().toFloat()
                    val offsetY = heroSize.height - insetPx - size.height
                    translate(-insetPx, -offsetY) { drawLayer(sceneLayer) }
                }
            }
        }
    } else {
        null
    }

    Box(
        modifier.fillMaxWidth().onSizeChanged { heroSize = it }.drawWithCache {
            sceneLayer.record { with(scene) { draw(size, painter) } }
            onDrawWithContent { drawContent() }
        },
    ) {
        Box(Modifier.matchParentSize().clip(ActivityShape).drawBehind { drawLayer(sceneLayer) })
        Column(Modifier.fillMaxWidth().padding(ActivityInset), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                androidStringResource(R.string.more_activity_title),
                color = activityAccent,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.semantics { heading() },
            )
            if (activity != null) {
                val titleInteraction = remember { MutableInteractionSource() }
                val held by titleInteraction.collectIsPressedAsState()
                val focused by titleInteraction.collectIsFocusedAsState()
                val titleTone by animateColorAsState(
                    targetValue = if (held || focused) activityAccent else ActivityForeground,
                    animationSpec = if (motion) spring(dampingRatio = .9f) else snap(),
                    label = "moreActivityTouch",
                )
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(
                        interactionSource = titleInteraction,
                        indication = null,
                        onClickLabel = androidStringResource(R.string.more_open_title),
                        role = Role.Button,
                        onClick = { actions.openEntry(activity) },
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            activity.title,
                            color = titleTone,
                            style = MaterialTheme.typography.headlineMedium,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(activity.label(), color = activityMuted, style = MaterialTheme.typography.bodyMedium)
                            Icon(
                                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                tint = titleTone,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (showArtwork) Spacer(Modifier.size(width = 94.dp, height = 94.dp))
                }
            } else {
                Text(
                    androidStringResource(R.string.more_activity_empty),
                    color = ActivityForeground,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            MoreGlassActions(
                backdrop = backdrop,
                inline = inlineActions,
                motionEnabled = motion,
                onHistory = { actions.openTab(HistoriesTab) },
                onStats = actions.openStats,
            )
        }
    }
}

private class MoreArtworkScene(private val rtl: Boolean, dimensions: IntSize, dark: Boolean) {
    val shade = if (dark) BackdropDark else BackdropWarmShade
    private val glow = if (dark) BackdropRose else BackdropWarmGlow
    private val width = dimensions.width.toFloat().coerceAtLeast(1f)
    private val artWidth = (width * ARTWORK_WIDTH).roundToInt().toFloat().coerceAtLeast(1f)
    private val wash = if (rtl) {
        Brush.horizontalGradient(0f to shade, .60f to shade, 1f to glow, endX = width)
    } else {
        Brush.horizontalGradient(0f to glow, .40f to shade, 1f to shade, endX = width)
    }
    private val near = shade.copy(alpha = .8f)
    private val far = shade.copy(alpha = .23f)
    private val clear = shade.copy(alpha = .12f)
    private val contrast = if (rtl) {
        Brush.horizontalGradient(0f to far, .31f to clear, .72f to near, 1f to shade, endX = artWidth)
    } else {
        Brush.horizontalGradient(0f to shade, .28f to near, .69f to clear, 1f to far, endX = artWidth)
    }
    private val legibility = Brush.verticalGradient(
        .50f to Color.Transparent,
        .64f to shade.copy(alpha = .14f),
        .80f to shade.copy(alpha = .39f),
        1f to shade.copy(alpha = .22f),
        endY = dimensions.height.toFloat().coerceAtLeast(1f),
    )

    fun DrawScope.draw(sceneSize: Size, painter: Painter?) {
        drawRect(wash, size = sceneSize)
        if (painter == null) return
        val intrinsic = painter.intrinsicSize
        if (intrinsic == Size.Unspecified || intrinsic.width <= 0f || intrinsic.height <= 0f) return
        val width = (sceneSize.width * ARTWORK_WIDTH).roundToInt().toFloat()
        if (width <= 0f || sceneSize.height <= 0f) return
        val artworkSize = Size(width, sceneSize.height)
        val start = if (rtl) 0f else sceneSize.width - width
        val scale = ContentScale.Crop.computeScaleFactor(intrinsic, artworkSize)
        val scaled = Size(intrinsic.width * scale.scaleX, intrinsic.height * scale.scaleY)
        clipRect(left = start, top = 0f, right = start + width, bottom = sceneSize.height) {
            translate(start, 0f) {
                val x = (width - scaled.width) / 2f
                val y = (sceneSize.height - scaled.height) / 2f
                translate(x, y) { with(painter) { draw(size = scaled) } }
                drawRect(contrast, size = artworkSize)
                drawRect(legibility, size = artworkSize)
            }
        }
    }
}

@Composable
private fun moreRefractionAvailable(): Boolean {
    val context = LocalContext.current
    val support = remember(context) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !DeviceUtil.isLowRamDevice(context)
    }
    return support && LocalView.current.isHardwareAccelerated && LocalHomeContentActive.current
}

@Composable
internal fun MoreGlassAtmosphere(modifier: Modifier, content: @Composable (Backdrop?) -> Unit) {
    val dark = LocalDarkTheme.current
    val base = MaterialTheme.colorScheme.background
    val wash = if (dark) DarkGlassAtmosphere else LightGlassAtmosphere
    val reflection = if (dark) DarkGlassReflection else LightGlassReflection
    val backdrop = if (moreRefractionAvailable()) rememberLayerBackdrop() else null
    val layer = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        // The visible page and its lenses share one stationary scene. Rows and text never
        // enter this recording, so scrolling moves the glass without distorting its labels.
        Spacer(
            Modifier.matchParentSize().then(layer).drawWithCache {
                val atmosphere = Brush.radialGradient(
                    0f to wash.copy(alpha = if (dark) .55f else .52f),
                    1f to Color.Transparent,
                    center = Offset(size.width * .87f, 0f),
                    radius = size.width.coerceAtLeast(1f),
                )
                val streak = Brush.linearGradient(
                    0f to Color.Transparent,
                    .41f to Color.Transparent,
                    .55f to reflection.copy(alpha = if (dark) .48f else .43f),
                    .61f to wash.copy(alpha = if (dark) .31f else .32f),
                    .82f to Color.Transparent,
                    1f to Color.Transparent,
                    start = Offset(0f, size.height * .22f),
                    end = Offset(size.width, size.height * .62f),
                )
                onDrawBehind {
                    drawRect(base)
                    drawRect(atmosphere)
                    drawRect(streak)
                }
            },
        )
        content(backdrop)
    }
}

@Composable
internal fun MoreGlassPanel(
    backdrop: Backdrop?,
    shape: Shape,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val dark = LocalDarkTheme.current
    val tint = MaterialTheme.colorScheme.surface
    val onGlass = MaterialTheme.colorScheme.onSurface
    val highlight = remember(dark) { GlassHighlight.copy(alpha = if (dark) .54f else .62f) }
    val surface = if (backdrop == null) {
        Modifier.background(tint.copy(alpha = .76f), shape)
    } else {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = { lens(glassLensDepth.toPx(), glassRestRefraction.toPx(), depthEffect = true) },
            highlight = { highlight },
            shadow = null,
            onDrawSurface = { drawRect(tint.copy(alpha = if (dark) .32f else .22f)) },
        )
    }
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().then(surface))
        CompositionLocalProvider(LocalContentColor provides onGlass) {
            content()
        }
    }
}

@Composable
private fun MoreGlassActions(
    backdrop: Backdrop?,
    inline: Boolean,
    motionEnabled: Boolean,
    onHistory: () -> Unit,
    onStats: () -> Unit,
) {
    val historyInteractions = remember { MutableInteractionSource() }
    val statsInteractions = remember { MutableInteractionSource() }
    val historyPressed by historyInteractions.collectIsPressedAsState()
    val statsPressed by statsInteractions.collectIsPressedAsState()
    val surfaceTint = if (LocalDarkTheme.current) GlassTint else WarmGlassTint
    val leading = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
    val lift = animateFloatAsState(
        targetValue = when {
            historyPressed -> leading
            statsPressed -> -leading
            else -> 0f
        },
        animationSpec = if (motionEnabled) spring(dampingRatio = .8f, stiffness = Spring.StiffnessMediumLow) else snap(),
        label = "moreGlassPress",
    )
    val glass = if (backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { GlassShape },
            effects = {
                lens(
                    refractionHeight = glassLensDepth.toPx(),
                    refractionAmount = glassRestRefraction.toPx(),
                    depthEffect = true,
                )
            },
            highlight = {
                GlassHighlight.copy(
                    alpha = .63f + .27f * abs(lift.value),
                    style = HighlightStyle.Default(
                        angle = GLASS_REST_LIGHT_ANGLE + if (motionEnabled) GLASS_LIGHT_SWEEP * lift.value else 0f,
                    ),
                )
            },
            shadow = null,
            onDrawSurface = { drawRect(surfaceTint.copy(alpha = .32f - .07f * abs(lift.value))) },
        )
    } else {
        Modifier.background(surfaceTint.copy(alpha = if (historyPressed || statsPressed) .57f else .78f), GlassShape)
    }
    val history = @Composable {
        MoreGlassAction(stringResource(MR.strings.history), Icons.Outlined.History, historyInteractions, onHistory)
    }
    val stats = @Composable {
        MoreGlassAction(stringResource(MR.strings.label_stats), Icons.Outlined.QueryStats, statsInteractions, onStats)
    }
    Box(Modifier.fillMaxWidth()) {
        // Keep touch targets apart from the render node. When the image arrives, recreate just
        // the optical layer with its ready backdrop, preserving buttons, focus and geometry.
        key(backdrop) {
            Box(Modifier.matchParentSize().graphicsLayer().then(glass))
        }
        val contentPadding = Modifier.padding(horizontal = 3.dp, vertical = 2.dp)
        if (inline) {
            Row(contentPadding) {
                Box(Modifier.weight(1f)) { history() }
                Box(Modifier.weight(1f)) { stats() }
            }
        } else {
            Column(contentPadding) {
                history()
                stats()
            }
        }
    }
}

@Composable
private fun MoreGlassAction(
    title: String,
    icon: ImageVector,
    interactions: MutableInteractionSource,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MoreSatinIcon(icon, Modifier.size(18.dp), dark = true, fallbackTint = ActivityForeground)
        Text(title, color = ActivityForeground, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun MoreRecentActivity.label(): String = when (this) {
    is MoreRecentActivity.Anime -> history.episodeNumber.takeIf { it.isFinite() && it >= 0 }
        ?.let { androidStringResource(R.string.more_activity_episode, formatEpisodeNumber(it)) }
        ?: androidStringResource(R.string.more_activity_anime)
    is MoreRecentActivity.Manga -> history.chapterNumber.takeIf { it.isFinite() && it >= 0 }
        ?.let { androidStringResource(R.string.more_activity_chapter, formatChapterNumber(it)) }
        ?: androidStringResource(R.string.more_activity_manga)
}
