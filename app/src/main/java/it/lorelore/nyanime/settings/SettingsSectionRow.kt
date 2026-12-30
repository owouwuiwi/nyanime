package it.lorelore.nyanime.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.VideoSettings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.LocalCinemaGlass
import eu.kanade.presentation.theme.TachiyomiPreviewTheme

/** Navigation categories stay compact; individual preferences retain their explanatory text. */
@Composable
fun SettingsSectionRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean? = null,
    subtitle: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(
                if (isSelected != null) {
                    Modifier.semantics { selected = isSelected }
                } else {
                    Modifier
                },
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val colors = MaterialTheme.colorScheme
        val active = isSelected == true
        val cinema = LocalCinemaGlass.current
        Box(
            modifier = Modifier.size(34.dp).background(
                when {
                    active -> colors.primary
                    cinema -> colors.surfaceContainer
                    else -> colors.primary.copy(alpha = 0.12f)
                },
                if (cinema) CircleShape else RoundedCornerShape(10.dp),
            ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(21.dp),
                tint = when {
                    active -> colors.onPrimary
                    cinema -> colors.onSurface
                    else -> colors.primary
                },
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = if (cinema) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                fontWeight = if (cinema) FontWeight.SemiBold else null,
                color = if (active) colors.onPrimaryContainer else colors.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                )
            }
        }
        if (isSelected == null || active) {
            Spacer(Modifier.width(8.dp))
            Icon(
                if (active) Icons.Outlined.Check else Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
            )
        }
    }
}

@PreviewLightDark
@Preview(name = "Large text", fontScale = 2f, widthDp = 320)
@Composable
private fun SettingsSectionRowPreview() {
    TachiyomiPreviewTheme {
        Surface {
            Column {
                SettingsSectionRow("Appearance", Icons.Outlined.Palette, {})
                SettingsSectionRow("Player", Icons.Outlined.VideoSettings, {})
                SettingsSectionRow("Security and privacy", Icons.Outlined.Security, {})
            }
        }
    }
}
