package eu.kanade.presentation.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.more.settings.widget.PreferenceGroupHeader
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import eu.kanade.presentation.theme.LocalNyanimeStyle
import eu.kanade.presentation.theme.NyanimeWordmark
import it.lorelore.nyanime.settings.SettingsSectionRow
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

internal data class MoreLink(
    val title: String,
    val icon: ImageVector,
    val open: () -> Unit,
    val subtitle: String? = null,
)

@Composable
internal fun MoreHeader(onSettings: () -> Unit) {
    if (!LocalNyanimeStyle.current) {
        LogoHeader()
        return
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NyanimeWordmark(Modifier.weight(1f))
        val label = stringResource(MR.strings.label_settings)
        val compact = LocalDensity.current.fontScale > 1.15f || LocalConfiguration.current.screenWidthDp < 350
        TextButton(
            onClick = onSettings,
            contentPadding = PaddingValues(horizontal = 10.dp),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Icon(
                Icons.Outlined.Settings,
                contentDescription = label.takeIf { compact },
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurface,
            )
            if (!compact) {
                Text(label, Modifier.padding(start = 8.dp), color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
internal fun MoreShortcuts(items: List<MoreLink>) {
    if (items.isEmpty()) return
    val compact = LocalDensity.current.fontScale <= 1.15f && LocalConfiguration.current.screenWidthDp >= 340
    if (!LocalNyanimeStyle.current || !compact || items.size > 3 || items.any { it.title.length > 13 }) {
        MoreLinks(items)
        return
    }
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for (shortcut in items) {
            Surface(
                onClick = shortcut.open,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(18.dp),
                color = colors.surfaceContainerHigh,
                border = BorderStroke(1.dp, colors.onSurface.copy(alpha = .07f)),
            ) {
                Column(
                    Modifier.padding(horizontal = 4.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(shortcut.icon, null, Modifier.size(24.dp), tint = colors.primary)
                    Text(
                        shortcut.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
internal fun MoreGroup(content: @Composable () -> Unit) {
    if (!LocalNyanimeStyle.current) {
        Column { content() }
        return
    }
    Surface(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) { Column { content() } }
}

@Composable
internal fun MoreLinks(items: List<MoreLink>, title: String? = null) {
    val modern = LocalNyanimeStyle.current
    if (title != null) {
        if (modern) {
            Text(
                title,
                Modifier.padding(start = 28.dp, end = 28.dp, top = 14.dp, bottom = 2.dp).semantics { heading() },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleSmall,
            )
        } else {
            PreferenceGroupHeader(title)
        }
    }
    MoreGroup {
        items.forEachIndexed { index, link ->
            if (modern) {
                if (index > 0) {
                    HorizontalDivider(
                        Modifier.padding(start = 62.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f),
                    )
                }
                SettingsSectionRow(link.title, link.icon, link.open, subtitle = link.subtitle)
            } else {
                TextPreferenceWidget(
                    title = link.title,
                    subtitle = link.subtitle,
                    icon = link.icon,
                    onPreferenceClick = link.open,
                )
            }
        }
    }
}
