package eu.kanade.tachiyomi.ui.main

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.withFrameMillis
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.withTimeoutOrNull

// Timings and easing from owouwuiwi.github.io, showcase.css v18 and the opening curtain script.
private const val SWEEP_END = 1970L
private const val EXIT_START = 3500L
private const val DISSOLVE_START = 280L
private const val DISSOLVE_DURATION = 780L
private const val CLEANUP = 1160L
private val reveal = CubicBezierEasing(.25f, .85f, .35f, 1f)
private val bloom = CubicBezierEasing(.16f, 1f, .3f, 1f)
private val sweep = CubicBezierEasing(.25f, .8f, .35f, 1f)
private val stageExit = CubicBezierEasing(.35f, 0f, .2f, 1f)
private val haloExit = CubicBezierEasing(.32f, 0f, .2f, 1f)
private val dissolve = CubicBezierEasing(.22f, 1f, .36f, 1f)

internal class IntroFrame(private val time: Long, exitAt: Long = EXIT_START) {
    private val exit = time - exitAt

    val shield get() = time.progress(40, 620)
    val outline get() = time.progress(80, 680)
    val check get() = time.progress(480, 380)
    val firstLine get() = time.progress(180, 680)
    val secondLine get() = time.progress(420, 680)
    val gradient get() = time.progress(620, 1350, sweep)
    val rule get() = time.progress(720, 640)
    val subtitle get() = time.progress(840, 620)
    val haloAlpha get() = time.progress(120, 1350, bloom) * (1f - exit.progress(0, 560, haloExit))
    val haloScale get() = .84f + .16f * time.progress(120, 1350, bloom) + .08f * exit.progress(0, 680, haloExit)
    val stageAlpha get() = 1f - exit.progress(0, 500, stageExit)
    val rise get() = exit.progress(0, 560, stageExit)
    val curtainAlpha get() = 1f - exit.progress(DISSOLVE_START, DISSOLVE_DURATION, dissolve)
    val capturesInput get() = exit < DISSOLVE_START
    val finished get() = exit >= CLEANUP

    private fun Long.progress(delay: Long, duration: Long, easing: Easing = reveal) =
        easing.transform(((this - delay) / duration.toFloat()).coerceIn(0f, 1f))
}

/** Skip starts the same exit choreography. Suspend between the sweep and exit instead of drawing a static frame. */
internal suspend fun playStartupIntro(skip: Deferred<Unit>, draw: (IntroFrame) -> Unit) {
    val start = withFrameMillis { it }
    var exitAt = EXIT_START
    while (true) {
        val elapsed = withFrameMillis { it } - start
        if (skip.isCompleted) exitAt = minOf(exitAt, elapsed)
        val frame = IntroFrame(elapsed, exitAt)
        if (frame.finished) return
        draw(frame)
        if (elapsed in SWEEP_END until exitAt) {
            withTimeoutOrNull(exitAt - elapsed) { skip.await() }
        }
    }
}
