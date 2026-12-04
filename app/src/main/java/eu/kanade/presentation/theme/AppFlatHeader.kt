package eu.kanade.presentation.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.motion.posterForeground

@Composable
internal fun NyanimeHeader(
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    sharedTransitionOverlay: Boolean = false,
    content: @Composable () -> Unit,
) {
    val overlay = if (sharedTransitionOverlay) {
        Modifier.posterForeground(zIndex = 2.5f, fadeOnEnter = false)
    } else {
        Modifier
    }
    Column(
        modifier.fillMaxWidth().then(overlay)
            .background(MaterialTheme.colorScheme.background)
            .padding(top = topInset),
    ) {
        content()
    }
}
