// Copyright (c) 2026 owouwuiwi and Nyanime contributors.
// SPDX-License-Identifier: Apache-2.0

package it.lorelore.nyanime.presentation.player.flow.ui.components.videoplayer.controls

import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TransportRowLayoutTest {
    @Test
    fun narrowWindowsKeepFullSizeButtonsWheneverPossible() {
        val buttons = 62.dp + 48.dp * 4
        for (width in 100..500) {
            val row = transportRowLayout(width.dp, buttons, gaps = 4)
            val renderedWidth = (buttons + row.spacing * 4) * row.scale
            assertTrue(renderedWidth.value <= width + .001f)
            assertTrue(row.spacing >= 0.dp && row.spacing <= 48.dp)
            if (width.dp >= buttons) assertEquals(1f, row.scale)
        }
    }

    @Test
    fun regularPortraitAndLandscapeKeepTheirOriginalSpacing() {
        assertEquals(12.5.dp, transportRowLayout(320.dp, 254.dp, 4).spacing)
        assertEquals(48.dp, transportRowLayout(800.dp, 158.dp, 2).spacing)
        assertEquals(0.dp, transportRowLayout(320.dp, 62.dp, 0).spacing)
    }
}
