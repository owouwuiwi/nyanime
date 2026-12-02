// SPDX-License-Identifier: Apache-2.0
package it.lorelore.nyanime.presentation.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/** Optional host renderer for indeterminate playback progress. */
val LocalPlayerLoadingIndicator = staticCompositionLocalOf<(@Composable () -> Unit)?> { null }
