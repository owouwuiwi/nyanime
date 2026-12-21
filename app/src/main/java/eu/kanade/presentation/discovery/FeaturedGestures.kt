package eu.kanade.presentation.discovery

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/**
 * A drag inside a large clickable cover can end inside its bounds, even with no other page.
 * Let pagers and scrolling parents handle movement first. Cancel only an unclaimed drag,
 * before clickable checks the final pass. Taps, keyboard and accessibility keep their actions.
 */
internal fun Modifier.cancelFeaturedTapOnDrag(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
        val slop = viewConfiguration.touchSlop
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed || change.isConsumed) break
            if ((change.position - down.position).getDistanceSquared() > slop * slop) {
                change.consume()
                break
            }
        }
    }
}
