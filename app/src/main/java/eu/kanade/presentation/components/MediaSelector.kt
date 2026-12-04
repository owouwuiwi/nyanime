package eu.kanade.presentation.components

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.theme.LocalLiquidGlass
import it.lorelore.nyanime.presentation.main.FlatMediaSelector
import eu.kanade.tachiyomi.util.system.DeviceUtil
import it.lorelore.nyanime.navigation.FloatingNavigationItem
import it.lorelore.nyanime.presentation.main.GlassMediaSelector

@Composable
internal fun MediaSelector(
    items: List<FloatingNavigationItem>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = appMotionEnabled()
    if (!LocalLiquidGlass.current) {
        FlatMediaSelector(items, selectedIndex, modifier, motionEnabled)
        return
    }
    val context = LocalContext.current
    val refractionSupported = remember(context) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !DeviceUtil.isLowRamDevice(context)
    }
    val refractionEnabled = refractionSupported && LocalView.current.isHardwareAccelerated
    GlassMediaSelector(items, selectedIndex, modifier, motionEnabled, refractionEnabled)
}
