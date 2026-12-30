package it.lorelore.nyanime.presentation.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.theme.cinemaHairline
import eu.kanade.presentation.theme.cinemaPanel
import it.lorelore.nyanime.navigation.FlatNavigationItems
import it.lorelore.nyanime.navigation.FloatingNavigationItem
import it.lorelore.nyanime.navigation.FloatingNavigationItems
import it.lorelore.nyanime.navigation.FloatingNavigationLayout
import it.lorelore.nyanime.navigation.navigationGlassTrack

object MediaSelectorPalette {
    val all = Color(0xFF6735A3)
    val anime = Color(0xFF993904)
    val manga = Color(0xFF164F9C)
    val novel = Color(0xFF9E203A)
}

@Composable
fun FlatMediaSelector(
    items: List<FloatingNavigationItem>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    motionEnabled: Boolean,
) {
    val cinema = LocalCinemaGlass.current
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = if (cinema) colors.cinemaPanel else colors.surfaceContainerHigh,
        border = if (cinema) colors.cinemaHairline else null,
    ) {
        Box(Modifier.fillMaxWidth().padding(FloatingNavigationLayout.contentPadding)) {
            FlatNavigationItems(
                items = items,
                selectedIndex = selectedIndex,
                compact = false,
                motionEnabled = motionEnabled,
                draggable = true,
            )
        }
    }
}

@Composable
fun GlassMediaSelector(
    items: List<FloatingNavigationItem>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    motionEnabled: Boolean,
    refractionEnabled: Boolean,
) {
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().navigationGlassTrack(refractionEnabled))
        Box(Modifier.fillMaxWidth().padding(FloatingNavigationLayout.contentPadding)) {
            FloatingNavigationItems(
                items = items,
                selectedIndex = selectedIndex,
                compact = false,
                elasticMotion = motionEnabled,
                refractionEnabled = refractionEnabled,
            )
        }
    }
}
