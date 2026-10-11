// SPDX-License-Identifier: GPL-3.0-only
// Derived from FLOW 14afdf9e9426fb8b67e5fcbc76bf4e81af492d16.
// Modified for Nyanime: UI-only, host-owned playback, no service/runtime access.
// Original source identities and changes: presentation-player/third-party/flow-ui/PROVENANCE.json.

package it.lorelore.nyanime.presentation.player.flow.ui.components.videoplayer.controls

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How the transport row fits itself to the player it is drawn over. */
internal data class TransportRowLayout(
    val spacing: Dp,
    val scale: Float,
)

/** How far apart the buttons sit on a player with room to spare. */
private val MaxSpacing = 48.dp

private val TransportEdgeInset = 8.dp

/**
 * Spacing and scale that keep every transport button on screen.
 *
 * Spend the gaps and then the edge insets before shrinking the 48dp touch targets. Only scale
 * when even the buttons alone are wider than the viewport, e.g. a narrow multi-window player.
 */
internal fun transportRowLayout(
    availableWidth: Dp,
    contentWidth: Dp,
    gaps: Int,
): TransportRowLayout {
    if (availableWidth <= 0.dp || contentWidth <= 0.dp) return TransportRowLayout(MaxSpacing, 1f)
    val freeSpace = availableWidth - contentWidth - TransportEdgeInset * 2
    val spacing = if (gaps > 0) (freeSpace / gaps).coerceIn(0.dp, MaxSpacing) else 0.dp
    val scale = if (contentWidth > availableWidth) availableWidth / contentWidth else 1f
    return TransportRowLayout(spacing = spacing, scale = scale)
}
