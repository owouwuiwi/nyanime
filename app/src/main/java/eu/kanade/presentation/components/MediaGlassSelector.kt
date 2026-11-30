package eu.kanade.presentation.components

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.tachiyomi.util.system.DeviceUtil
import it.lorelore.nyanime.navigation.FloatingNavigationItem
import it.lorelore.nyanime.navigation.FloatingNavigationItems
import it.lorelore.nyanime.navigation.FloatingNavigationLayout
import it.lorelore.nyanime.navigation.navigationGlassTrack

internal object MediaSelectorPalette {
    val all = Color(0xFF6735A3)
    val anime = Color(0xFF993904)
    val manga = Color(0xFF164F9C)
    val novel = Color(0xFF9E203A)
}

@Composable
internal fun MediaGlassSelector(
    items: List<FloatingNavigationItem>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val refractionSupported = remember(context) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !DeviceUtil.isLowRamDevice(context)
    }
    val refractionEnabled = refractionSupported && LocalView.current.isHardwareAccelerated
    val motionEnabled = appMotionEnabled()
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().navigationGlassTrack(refractionEnabled))
        Box(Modifier.fillMaxWidth().padding(FloatingNavigationLayout.contentPadding)) {
            FloatingNavigationItems(
                items = items,
                selectedIndex = selectedIndex,
                compact = false,
                elasticMotion = motionEnabled,
                backdrop = null,
                refractionEnabled = refractionEnabled,
            )
        }
    }
}
