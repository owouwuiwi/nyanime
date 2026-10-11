package eu.kanade.tachiyomi.ui.more

import android.animation.ValueAnimator
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.more.settings.screen.data.BeyondBackupFrame
import eu.kanade.presentation.more.settings.screen.data.BeyondBackupPreview
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.main.IntroBody
import eu.kanade.tachiyomi.ui.main.IntroDisplay
import eu.kanade.tachiyomi.ui.main.IntroFrame
import eu.kanade.tachiyomi.ui.main.LocalIntroVisible
import eu.kanade.tachiyomi.ui.main.introGradient
import eu.kanade.tachiyomi.ui.main.introHalo

@Composable
internal fun FirstBackupPresentation(
    step: Int,
    presented: Boolean,
    preview: Uri?,
    optical: Boolean,
    restored: Boolean?,
    onPresented: () -> Unit,
    writing: Boolean,
    restoring: Boolean,
    verified: Boolean,
    busy: Boolean,
    selectedFile: Boolean,
    incoming: Boolean,
    failure: Int?,
    onContinue: () -> Unit,
    onChooseFile: () -> Unit,
    onRestore: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val covered = LocalIntroVisible.current
    val motion = appMotionEnabled() && ValueAnimator.areAnimatorsEnabled()
    val animateEntry = remember { !presented && step == 0 }
    val frame = remember { mutableStateOf(IntroFrame(if (animateEntry && motion) 0L else 1970L)) }
    val revealed = remember { derivedStateOf { frame.value.subtitle >= .9f } }.value && !covered
    val enabled = revealed && !busy
    LaunchedEffect(covered, motion, step) {
        if (covered) return@LaunchedEffect
        if (!presented) onPresented()
        if (animateEntry && !presented && motion && step == 0) {
            animate(0f, 1970f, animationSpec = tween(1970, easing = LinearEasing)) { time, _ ->
                frame.value = IntroFrame(time.toLong())
            }
        }
        frame.value = IntroFrame(1970L)
    }

    Box(
        Modifier.fillMaxSize().background(colors.background).safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Spacer(
            Modifier.size(600.dp, 440.dp).graphicsLayer {
                alpha = frame.value.haloAlpha
                scaleX = frame.value.haloScale
                scaleY = scaleX
            }.introHalo(dark),
        )
        key(step, writing, restoring, verified) {
            Column(
                modifier = Modifier.widthIn(max = 510.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val intro = step == 0 && !verified
                if (verified && preview != null) {
                    BeyondBackupPreview(
                        preview,
                        Modifier.widthIn(max = 302.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)),
                        optical = optical,
                    )
                } else if (step != 1 && !verified) {
                    BeyondBackupFrame(
                        Modifier.size(if (intro) 180.dp else 108.dp).graphicsLayer {
                            alpha = frame.value.shield
                            scaleX = .94f + .06f * alpha
                            scaleY = scaleX
                            translationY = 12.dp.toPx() * (1f - alpha)
                        }.clip(RoundedCornerShape(22.dp)),
                    ) {
                        Image(
                            painterResource(it.noire342.beyondcode.R.drawable.beyond_tree),
                            contentDescription = stringResource(R.string.tree_backup_art),
                            modifier = Modifier.fillMaxSize(.86f),
                        )
                    }
                }
                if (!verified) {
                    Text(
                        stringResource(R.string.tree_backup_step, step + 1),
                        color = colors.primary,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.graphicsLayer { alpha = frame.value.firstLine },
                    )
                }
                val title = when {
                    verified -> R.string.tree_backup_verified
                    step == 0 -> R.string.tree_backup_intro
                    step == 1 -> R.string.tree_backup_details
                    else -> R.string.tree_backup_save_title
                }
                Text(
                    text = stringResource(title),
                    textAlign = TextAlign.Center,
                    fontFamily = IntroDisplay,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (intro) 38.sp else 30.sp,
                    lineHeight = if (intro) 44.sp else 36.sp,
                    letterSpacing = (-.044f).em,
                    color = colors.onBackground,
                    modifier = Modifier.semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    }.graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        alpha = frame.value.secondLine
                        translationY = 22.dp.toPx() * (1f - alpha)
                    }.introGradient(frame, dark),
                )
                Column(
                    Modifier.fillMaxWidth().graphicsLayer {
                        alpha = frame.value.subtitle
                        translationY = 10.dp.toPx() * (1f - alpha)
                    }.then(if (revealed) Modifier else Modifier.clearAndSetSemantics {}),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!verified && !writing && !restoring && restored != null) {
                        GuideText(if (restored) R.string.tree_backup_restored else R.string.tree_backup_restore_problem)
                    }
                    when {
                        verified -> {
                            if (preview == null) {
                                GuideText(R.string.tree_backup_success_resumed)
                            } else {
                                val location = if (selectedFile) {
                                    R.string.tree_backup_success_file
                                } else {
                                    R.string.tree_backup_success
                                }
                                GuideText(location)
                                GuideText(if (optical) R.string.tree_backup_optical else R.string.tree_backup_digital)
                                GuideText(R.string.tree_backup_preview)
                            }
                        }
                        writing || restoring -> {
                            CircularProgressIndicator()
                            GuideText(if (writing) R.string.tree_backup_writing else R.string.welcome_restore_running)
                        }
                        step == 0 -> {
                            GuideText(R.string.tree_backup_intro_body, R.string.tree_backup_slogan)
                            GuideText(R.string.tree_backup_start_body)
                        }
                        step == 1 -> {
                            GuideText(R.string.tree_backup_includes)
                            GuideText(R.string.tree_backup_original_body, R.string.tree_backup_original)
                            GuideText(R.string.tree_backup_restore_body, R.string.tree_backup_restore_title)
                        }
                        else -> {
                            GuideText(R.string.tree_backup_location)
                            GuideText(R.string.tree_backup_auto_body, R.string.tree_backup_automatic)
                            GuideText(R.string.tree_backup_privacy_body, R.string.tree_backup_privacy)
                            if (failure != null) {
                                Text(
                                    text = stringResource(failure),
                                    color = colors.error,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                                )
                            }
                        }
                    }
                    if (!writing && !restoring) {
                        val action = when {
                            verified -> R.string.tree_backup_enter
                            step == 0 -> R.string.tree_backup_how
                            step == 1 -> R.string.tree_backup_next
                            failure != null -> R.string.tree_backup_retry
                            else -> R.string.tree_backup_create
                        }
                        val button = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        val shape = RoundedCornerShape(16.dp)
                        Button(onContinue, enabled = enabled, modifier = button, shape = shape) {
                            Text(stringResource(action), textAlign = TextAlign.Center)
                        }
                        if (!verified && step == 2) {
                            OutlinedButton(onChooseFile, enabled = enabled, modifier = button, shape = shape) {
                                Text(stringResource(R.string.tree_backup_choose), textAlign = TextAlign.Center)
                            }
                        }
                        if (!verified && (step != 1 || incoming || restored == false)) {
                            TextButton(onRestore, enabled = enabled, modifier = button) {
                                val label = if (incoming) {
                                    R.string.tree_backup_incoming
                                } else {
                                    R.string.tree_backup_restore
                                }
                                Text(stringResource(label), textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FirstBackupConfirmation(
    automaticHours: Int,
    chooseLocation: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (disableAutomatic: Boolean) -> Unit,
) {
    val turnOff = remember(automaticHours) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.tree_backup_confirm_title),
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.tree_backup_confirm_private))
                val location = if (chooseLocation) {
                    R.string.tree_backup_confirm_picker
                } else {
                    R.string.tree_backup_confirm_downloads
                }
                Text(stringResource(location))
                if (automaticHours > 0) {
                    Text(stringResource(R.string.tree_backup_confirm_auto, automaticHours))
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                            value = turnOff.value,
                            role = Role.Checkbox,
                            onValueChange = { turnOff.value = it },
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Checkbox(checked = turnOff.value, onCheckedChange = null)
                        Text(stringResource(R.string.tree_backup_disable_auto))
                    }
                } else {
                    Text(stringResource(R.string.tree_backup_confirm_off))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.tree_backup_confirm_cancel)) }
        },
        confirmButton = {
            Button(onClick = { onConfirm(automaticHours > 0 && turnOff.value) }) {
                Text(stringResource(R.string.tree_backup_confirm_save), textAlign = TextAlign.Center)
            }
        },
    )
}

@Composable
private fun GuideText(text: Int, title: Int? = null) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (title != null) {
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontFamily = IntroDisplay,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
        }
        Text(
            text = stringResource(text),
            textAlign = TextAlign.Center,
            fontFamily = IntroBody,
            fontWeight = FontWeight.Medium,
            fontSize = 16.sp,
            lineHeight = 23.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}
