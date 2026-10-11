package eu.kanade.presentation.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.tachiyomi.R
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
internal fun ChooseVisualStyleOnce() {
    val preferences = remember { Injekt.get<UiPreferences>() }
    val confirmed by preferences.visualStyleConfirmed().collectAsState()
    if (confirmed) return
    var glass by rememberSaveable { mutableStateOf(preferences.liquidGlass().get()) }
    VisualStyleChoice(glass, onChoose = { glass = it }, onConfirm = { preferences.confirmVisualStyle(glass) })
}

@Composable
private fun VisualStyleChoice(glass: Boolean, onChoose: (Boolean) -> Unit, onConfirm: () -> Unit) {
    val chosenLabel = stringResource(if (glass) R.string.liquid_glass_style else R.string.visual_style_flat)
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val colors = MaterialTheme.colorScheme
        Surface(Modifier.fillMaxSize(), color = colors.background) {
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        Modifier.widthIn(max = 552.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        NyanimeWordmark(Modifier.widthIn(max = 142.dp))
                        Text(
                            stringResource(R.string.visual_style_title),
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            VisualStyleOption(
                                glass = false,
                                selected = !glass,
                                label = stringResource(R.string.visual_style_flat),
                                detail = stringResource(R.string.visual_style_flat_description),
                                onClick = { onChoose(false) },
                            )
                            VisualStyleOption(
                                glass = true,
                                selected = glass,
                                label = stringResource(R.string.liquid_glass_style),
                                detail = stringResource(R.string.visual_style_glass_description),
                                onClick = { onChoose(true) },
                            )
                        }
                        Text(
                            stringResource(R.string.visual_style_settings_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                Button(
                    onClick = onConfirm,
                    modifier = Modifier.widthIn(max = 552.dp).fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 12.dp).heightIn(min = 52.dp),
                ) {
                    Text(stringResource(R.string.visual_style_confirm, chosenLabel))
                }
            }
        }
    }
}

@Composable
private fun VisualStyleOption(glass: Boolean, selected: Boolean, label: String, detail: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    val motion = appMotionEnabled()
    val border by animateColorAsState(
        if (selected) colors.primary else colors.outlineVariant,
        animationSpec = tween(if (motion) 180 else 0),
        label = "visualStyleBorder",
    )
    Surface(
        modifier = Modifier.fillMaxWidth().clip(shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick),
        color = if (selected) colors.surfaceContainerHigh else colors.surfaceContainerLow,
        shape = shape,
        border = BorderStroke(if (selected) 2.dp else 1.dp, border),
    ) {
        Column(
            Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StylePreview(glass, Modifier.fillMaxWidth().height(80.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                RadioButton(selected = selected, onClick = null)
            }
        }
    }
}

@Composable
private fun StylePreview(glass: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val optics = nyanimeGlassColors
    Canvas(modifier.clip(RoundedCornerShape(12.dp))) {
        val w = size.width
        val h = size.height
        drawRect(colors.background)
        drawRoundRect(
            colors.surfaceContainerHighest, Offset(w * .07f, h * .12f), Size(w * .40f, h * .56f), CornerRadius(8.dp.toPx()),
        )
        drawRoundRect(
            colors.surfaceContainerHigh, Offset(w * .5f, h * .12f), Size(w * .42f, h * .56f), CornerRadius(8.dp.toPx()),
        )
        val trackTop = Offset(w * .13f, h * .52f)
        val trackSize = Size(w * .74f, h * .38f)
        val lensTop = Offset(w * .15f, h * .56f)
        val lensSize = Size(w * .23f, h * .30f)
        val trackCorner = CornerRadius(trackSize.height * .45f)
        val lensCorner = CornerRadius(lensSize.height * .43f)
        if (glass) {
            drawRoundRect(
                colors.surfaceContainerHighest.copy(alpha = .62f), trackTop, trackSize, trackCorner,
            )
            drawRoundRect(Color.White.copy(alpha = .70f), trackTop, trackSize, trackCorner, style = Stroke(1.dp.toPx()))
            drawRoundRect(
                Brush.verticalGradient(
                    listOf(optics.lensTop.copy(alpha = .72f), optics.lensBottom),
                    startY = lensTop.y,
                    endY = lensTop.y + lensSize.height,
                ),
                lensTop, lensSize, lensCorner,
            )
            drawRoundRect(
                Color.White.copy(alpha = .50f), lensTop, lensSize, lensCorner, style = Stroke(1.dp.toPx()),
            )
        } else {
            drawRoundRect(colors.surfaceContainerHigh, trackTop, trackSize, trackCorner)
            drawRoundRect(colors.outlineVariant, trackTop, trackSize, trackCorner, style = Stroke(1.dp.toPx()))
            drawRoundRect(colors.primaryContainer, lensTop, lensSize, lensCorner)
        }
        val dotRadius = h * .056f
        drawCircle(if (glass) optics.lensContent else colors.onPrimaryContainer, dotRadius, Offset(w * .265f, h * .71f))
        drawCircle(colors.onSurfaceVariant, dotRadius, Offset(w * .50f, h * .71f))
        drawCircle(colors.onSurfaceVariant, dotRadius, Offset(w * .735f, h * .71f))
    }
}
