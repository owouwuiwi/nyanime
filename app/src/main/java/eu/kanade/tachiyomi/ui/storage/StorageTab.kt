// Modified for Nyanime.
package eu.kanade.tachiyomi.ui.storage

import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import eu.kanade.presentation.navigation.LocalTabNavigator
import eu.kanade.presentation.navigation.TabOptions
import eu.kanade.presentation.components.TabbedScreen
import eu.kanade.presentation.util.Screen
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.storage.anime.animeStorageTab
import eu.kanade.tachiyomi.ui.storage.manga.mangaStorageTab
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

data object StorageTab : Tab {

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_updates_enter)
            return TabOptions(
                index = 8u,
                title = stringResource(AYMR.strings.label_storage),
                icon = rememberAnimatedVectorPainter(image, isSelected),
            )
        }

    @Composable
    override fun Content() = OfflineDownloads(initialPage = 0)
}

internal class OfflineDownloadsRoute(private val initialPage: Int) : Screen() {
    @Composable
    override fun Content() = OfflineDownloads(initialPage)
}

@Composable
private fun OfflineDownloads(initialPage: Int) {
    val context = LocalContext.current
    val tabs = persistentListOf(StorageTab.animeStorageTab(), StorageTab.mangaStorageTab())
    TabbedScreen(
        titleRes = AYMR.strings.label_storage,
        tabs = tabs,
        state = rememberPagerState(initialPage = initialPage) { tabs.size },
    )
    LaunchedEffect(Unit) {
        (context as? MainActivity)?.ready = true
    }
}
