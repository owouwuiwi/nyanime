package eu.kanade.presentation.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.motion.PosterSource
import eu.kanade.presentation.motion.posterForeground
import eu.kanade.tachiyomi.R

private val heroBase = Color(0xFF09090B)
private val heroButtonShape = RoundedCornerShape(12.dp)
private val heroRim = Brush.verticalGradient(
    listOf(Color.White.copy(alpha = .32f), Color.White.copy(alpha = .08f), Color.White.copy(alpha = .16f)),
)

@Composable
internal fun EditorialHeroSlide(
    title: String,
    subtitle: String,
    synopsis: String?,
    heading: String,
    expanded: Boolean,
    modifier: Modifier,
    poster: PosterSource,
    onDetails: () -> Unit,
    onBrowse: () -> Unit,
    primary: EditorialHomeAction?,
    secondary: EditorialHomeAction?,
    actions: @Composable () -> Unit,
    artwork: @Composable (Modifier) -> Unit,
) {
    val safeInsets = if (expanded) Modifier.safeDrawingPadding() else Modifier
    val scale = LocalDensity.current.fontScale
    val shade = remember(scale, expanded) {
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = .25f),
            .20f to Color.Transparent,
            .40f to Color.Black.copy(alpha = if (scale > 1.15f) .44f else .10f),
            .63f to heroBase.copy(alpha = if (expanded) .72f else .58f),
            .88f to heroBase.copy(alpha = .94f),
            1f to heroBase,
        )
    }
    val shape = if (expanded) RectangleShape else EditorialHeroShape
    val frame = if (expanded) Modifier else Modifier.border(1.dp, heroRim, shape)
    Box(
        Modifier.fillMaxSize().then(modifier).clip(shape).background(heroBase).then(frame)
            .cancelFeaturedTapOnDrag()
            .clickable(
                onClickLabel = stringResource(R.string.home_editorial_details),
                role = Role.Button,
                onClick = onDetails,
            ),
    ) {
        artwork(Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(shade))
        if (!expanded) {
            Row(
                Modifier.fillMaxWidth().padding(8.dp).posterForeground(poster),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BrowseFeaturedButton(heading, onBrowse, Modifier.weight(1f, fill = false))
                actions()
            }
        }
        BoxWithConstraints(
            Modifier.align(Alignment.BottomCenter).then(safeInsets)
                .widthIn(max = 540.dp).fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 60.dp, bottom = if (expanded) 30.dp else 16.dp)
                .posterForeground(poster),
        ) {
            val compact = expanded && maxHeight < 324.dp * scale
            val showSummary = expanded && !compact && !synopsis.isNullOrBlank()
            val largeText = scale > 1.28f || maxWidth < 264.dp
            val summaryLines = if (maxHeight > 500.dp * scale) 6 else 3
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val type = MaterialTheme.typography
                val headline = if (compact) type.titleLarge else type.headlineLarge
                Text(
                    text = title,
                    modifier = Modifier.semantics { heading() },
                    style = headline.copy(
                        letterSpacing = (-.8).sp,
                        shadow = Shadow(Color.Black.copy(alpha = .6f), blurRadius = 12f),
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    color = Color.White,
                    maxLines = if (compact) 1 else 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank() && !compact) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
                if (showSummary) {
                    Text(
                        synopsis.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFEBEBF0),
                        maxLines = summaryLines,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
                val leading = primary ?: EditorialHomeAction(
                    stringResource(R.string.home_editorial_details),
                    onDetails,
                    icon = Icons.Outlined.Info,
                )
                val stacked = !compact && secondary != null && largeText
                if (stacked) {
                    HeroButton(leading, true, Modifier.fillMaxWidth())
                    HeroButton(requireNotNull(secondary), false, Modifier.fillMaxWidth())
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HeroButton(leading, true, Modifier.weight(1f))
                        if (secondary != null) HeroButton(secondary, false, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowseFeaturedButton(label: String, onBrowse: () -> Unit, modifier: Modifier) {
    val browse = stringResource(R.string.home_browse_featured)
    Box(
        modifier.heightIn(min = 48.dp).clip(CircleShape)
            .clickable(onClickLabel = browse, role = Role.Button, onClick = onBrowse),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.background(Color.Black.copy(alpha = .52f), CircleShape)
                .border(1.dp, Color.White.copy(alpha = .22f), CircleShape).padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.OpenInFull, null, Modifier.size(15.dp), tint = Color.White)
            Text(
                label.ifBlank { browse },
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HeroButton(action: EditorialHomeAction, prominent: Boolean, modifier: Modifier) {
    val rim = if (prominent) Modifier else Modifier.border(1.dp, Color.White.copy(alpha = .22f), heroButtonShape)
    Button(
        onClick = action.onClick,
        enabled = action.enabled,
        modifier = modifier.heightIn(min = 48.dp).then(rim),
        shape = heroButtonShape,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (prominent) Color.White else Color.White.copy(alpha = .18f),
            contentColor = if (prominent) heroBase else Color.White,
            disabledContainerColor = Color.White.copy(alpha = .12f),
            disabledContentColor = Color.White.copy(alpha = .65f),
        ),
    ) {
        if (action.icon != null) {
            Icon(action.icon, null, Modifier.padding(end = 6.dp).size(21.dp))
        }
        Text(
            text = action.label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
