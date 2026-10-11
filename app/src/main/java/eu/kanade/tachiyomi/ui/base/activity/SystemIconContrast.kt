package eu.kanade.tachiyomi.ui.base.activity

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Compare the WCAG contrast ratios of the two icon colors available to Android. */
internal fun Color.prefersDarkSystemIcons(): Boolean {
    val background = luminance() + 0.05f
    val blackContrast = background / 0.05f
    val whiteContrast = 1.05f / background
    return blackContrast > whiteContrast
}
