package eu.kanade.presentation.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val CinemaWhite = Color(0xFFFAFAFC)

val ColorScheme.cinemaPanel: Color
    get() = if (background == CinemaWhite) surfaceContainerLowest else surfaceContainerLow

val ColorScheme.cinemaHairline: BorderStroke
    get() = BorderStroke(1.dp, onSurface.copy(alpha = .085f))
