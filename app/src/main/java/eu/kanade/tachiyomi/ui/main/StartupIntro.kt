package eu.kanade.tachiyomi.ui.main

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.theme.LocalDarkTheme
import eu.kanade.tachiyomi.R
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

internal val LocalIntroVisible = compositionLocalOf { false }

/** Navigation and migration stay mounted while the curtain owns focus and accessibility. */
@Composable
internal fun StartupIntroHost(
    show: Boolean,
    splashRemoved: Boolean,
    onFinished: () -> Unit,
    content: @Composable () -> Unit,
) {
    val visible = show && appMotionEnabled()
    val frame = remember { mutableStateOf(IntroFrame(0)) }
    val modal by remember { derivedStateOf(structuralEqualityPolicy()) { frame.value.capturesInput } }
    Box(Modifier.fillMaxSize()) {
        Box(if (visible && modal) Modifier.clearAndSetSemantics {} else Modifier) {
            CompositionLocalProvider(LocalIntroVisible provides visible, content = content)
        }
        if (visible) {
            val skip = remember { CompletableDeferred<Unit>() }
            val finish by rememberUpdatedState(onFinished)
            val ready by rememberUpdatedState(splashRemoved)
            LaunchedEffect(Unit) {
                // A few OEMs omit the exit callback when Android never displayed a system splash.
                // A late callback must not restart a sequence already running via the fallback.
                if (!ready) withTimeoutOrNull(1000) { snapshotFlow { ready }.first { it } }
                // Count only an intro presented to the user, including one they tap to skip.
                Injekt.get<UiPreferences>().recordStartupIntro()
                playStartupIntro(skip) { frame.value = it }
                finish()
            }
            IntroCurtain(frame, modal) { skip.complete(Unit) }
        }
    }
}

@Composable
private fun IntroCurtain(frame: State<IntroFrame>, modal: Boolean, skip: () -> Unit) {
    val dark = LocalDarkTheme.current
    val amoled = remember { Injekt.get<UiPreferences>().themeDarkAmoled().get() }
    val paper = if (dark) Color.Black else Color(0xFFF5F5F7)
    val ink = if (!dark) {
        Color(0xFF1D1D1F)
    } else if (amoled) {
        Color.White
    } else {
        Color(0xFFF5F5F7)
    }
    val muted = if (!dark) {
        Color(0xFF6E6E73)
    } else if (amoled) {
        Color(0xFF98989D)
    } else {
        Color(0xFF86868B)
    }
    val accent = if (dark) Color(0xFFFF375F) else Color(0xFFD91F44)
    val focus = remember { FocusRequester() }
    val input = if (modal) {
        Modifier.focusRequester(focus)
            .onPreviewKeyEvent { event ->
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_DPAD_CENTER,
                    -> {
                        if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) skip()
                        true
                    }
                    else -> false
                }
            }
            .clickable(
                interactionSource = null,
                indication = null,
                onClickLabel = stringResource(R.string.startup_intro_skip),
                onClick = skip,
            )
    } else {
        Modifier.clearAndSetSemantics {}
    }
    BackHandler(enabled = modal, onBack = skip)
    LaunchedEffect(Unit) { focus.requestFocus() }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = frame.value.curtainAlpha }
            .background(paper)
            .then(input),
        contentAlignment = Alignment.Center,
    ) {
        val width = minOf(880.dp, maxWidth * .96f)
        val height = minOf(540.dp, maxHeight * .72f)
        Spacer(
            Modifier.size(width, height)
                .graphicsLayer {
                    alpha = frame.value.haloAlpha
                    scaleX = frame.value.haloScale
                    scaleY = scaleX
                }
                .introHalo(dark),
        )
        val headlineSize = (maxWidth.value * .049f).coerceIn(30f, 66f)
        val subSize = (maxWidth.value * .0145f).coerceIn(16f, 19.5f)
        val headline = TextStyle(
            fontFamily = IntroDisplay,
            fontWeight = FontWeight.Bold,
            fontSize = headlineSize.sp,
            lineHeight = (headlineSize * 1.1f).sp,
            letterSpacing = (-.044f).em,
            textAlign = TextAlign.Center,
        )
        Column(
            Modifier.safeDrawingPadding().widthIn(max = 1120.dp)
                .graphicsLayer {
                    alpha = frame.value.stageAlpha
                    translationY = -18.dp.toPx() * frame.value.rise
                }
                .verticalScroll(rememberScrollState(), enabled = modal)
                .padding(horizontal = 28.dp, vertical = if (maxHeight < 420.dp) 12.dp else 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(
                Modifier.size(50.dp).graphicsLayer {
                    val progress = frame.value.shield
                    alpha = progress
                    translationY = 12.dp.toPx() * (1f - progress)
                    scaleX = .94f + .06f * progress
                    scaleY = scaleX
                }.introShield(frame, ink, accent),
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.startup_intro_first),
                color = ink,
                style = headline,
                modifier = Modifier.graphicsLayer {
                    alpha = frame.value.firstLine
                    translationY = 22.dp.toPx() * (1f - alpha)
                },
            )
            Spacer(Modifier.height((headlineSize * .06f).dp))
            Text(
                text = stringResource(R.string.startup_intro_second),
                color = ink,
                style = headline,
                modifier = Modifier.graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    alpha = frame.value.secondLine
                    translationY = 22.dp.toPx() * (1f - alpha)
                }.introGradient(frame, dark),
            )
            Spacer(Modifier.height(24.dp))
            Spacer(
                Modifier.size(68.dp, 1.5.dp).graphicsLayer {
                    scaleX = frame.value.rule
                    alpha = scaleX * .9f
                }.background(
                    Brush.horizontalGradient(listOf(Color.Transparent, accent, Color.Transparent)),
                    androidx.compose.foundation.shape.CircleShape,
                ),
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.startup_intro_subtitle),
                color = muted,
                fontFamily = IntroBody,
                fontWeight = FontWeight.Medium,
                fontSize = subSize.sp,
                lineHeight = (subSize * 1.6f).sp,
                letterSpacing = (-.014f).em,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    alpha = frame.value.subtitle
                    translationY = 10.dp.toPx() * (1f - alpha)
                },
            )
        }
    }
}

internal val IntroDisplay = FontFamily(Font(R.font.intro_manrope, FontWeight.Bold))
internal val IntroBody = FontFamily(Font(R.font.intro_dm_sans, FontWeight.Medium))

internal fun Modifier.introHalo(dark: Boolean) = drawWithCache {
    val center = if (dark) Color(0xFFFF375F).copy(alpha = .15f) else Color(0xFFD91F44).copy(alpha = .1f)
    val edge = if (dark) Color(0xFFFF8A65).copy(alpha = .055f) else Color(0xFFE05A2B).copy(alpha = .04f)
    val radius = size.width / 2f
    val halo = Brush.radialGradient(0f to center, .52f to edge, 1f to Color.Transparent, radius = radius)
    onDrawBehind {
        if (size.width > 0f) {
            scale(1f, size.height / size.width) { drawCircle(halo, radius) }
        }
    }
}

/** Reproduce the 48-unit SVG with the site's dash lengths, independent of screen density. */
private fun Modifier.introShield(frame: State<IntroFrame>, ink: Color, accent: Color) = drawWithCache {
    val outline = Path().apply {
        moveTo(24f, 5f)
        lineTo(9f, 11.5f)
        lineTo(9f, 22.7f)
        cubicTo(9f, 33.1f, 15.4f, 41.4f, 24f, 44f)
        cubicTo(32.6f, 41.4f, 39f, 33.1f, 39f, 22.7f)
        lineTo(39f, 11.5f)
        close()
    }
    val tick = Path().apply {
        moveTo(18.5f, 24.2f)
        lineTo(22.3f, 28f)
        lineTo(29.8f, 20.2f)
    }
    val border = PathMeasure().apply { setPath(outline, false) }
    val check = PathMeasure().apply { setPath(tick, false) }
    val segment = Path()
    val thin = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val thick = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    onDrawBehind {
        scale(size.width / 48f, pivot = Offset.Zero) {
            segment.reset()
            if (border.getSegment(0f, 132f * frame.value.outline, segment, true)) {
                drawPath(segment, ink, style = thin)
            }
            segment.reset()
            if (check.getSegment(0f, 24f * frame.value.check, segment, true)) {
                drawPath(segment, accent, style = thick)
            }
        }
    }
}

/** A 100-degree, 220%-wide gradient translated through a cached text mask. */
internal fun Modifier.introGradient(frame: State<IntroFrame>, dark: Boolean) = drawWithCache {
    val image = Size(size.width * 2.2f, size.height)
    val center = Offset(image.width / 2, image.height / 2)
    val direction = Offset(.98480775f, .17364818f)
    val half = direction * (direction.x * center.x + direction.y * center.y)
    val gradient = Brush.linearGradient(
        0f to if (dark) Color(0xFFFF708C) else Color(0xFFB81436),
        (if (dark) .28f else .30f) to if (dark) Color(0xFFFF375F) else Color(0xFFD91F44),
        .5f to if (dark) Color(0xFFFFE0D6) else Color(0xFFFF8066),
        .72f to if (dark) Color(0xFFFF8A65) else Color(0xFFDF5C2A),
        1f to if (dark) Color(0xFFFF375F) else Color(0xFFC9183B),
        start = center - half,
        end = center + half,
    )
    onDrawWithContent {
        drawContent()
        translate(left = (size.width - image.width) * (1f - frame.value.gradient)) {
            drawRect(gradient, size = image, blendMode = BlendMode.SrcIn)
        }
    }
}
