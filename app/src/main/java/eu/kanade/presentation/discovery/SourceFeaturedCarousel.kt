package eu.kanade.presentation.discovery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.motion.PosterSource
import eu.kanade.presentation.motion.posterSource
import eu.kanade.presentation.motion.posterSourcePlaceholder
import eu.kanade.presentation.privacy.nsfwPrivacy
import eu.kanade.presentation.theme.LocalNyanimeStyle
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.discovery.FeaturedHomeCards
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.discovery.homePresentation
import tachiyomi.domain.entries.anime.model.Anime
import androidx.compose.ui.res.stringResource as androidStringResource

private data class FeaturedSourceCard(
    val anime: Anime,
    val key: String,
    val metadata: String,
    val hasAlternatives: Boolean,
)

/** Every title, image and action comes from the generic extension Home contract. */
@Composable
fun SourceFeaturedCarousel(
    items: List<Anime>,
    refreshKey: Int = 0,
    title: String = androidStringResource(R.string.home_content_featured),
    onSources: ((Anime) -> Unit)? = null,
    autoplay: Boolean = false,
    editorial: Boolean = false,
    primaryAction: @Composable (Anime) -> EditorialHomeAction? = { null },
    secondaryAction: @Composable (Anime) -> EditorialHomeAction? = { null },
    prepared: Boolean = false,
    onClick: (Anime) -> Unit,
) {
    if (!LocalNyanimeStyle.current) {
        return eu.kanade.presentation.discovery.legacy.SourceFeaturedCarousel(items, refreshKey, onClick)
    }
    if (items.isEmpty()) return
    // Keep the visible cards during a refresh of this feed; callers key the composition by feed and source scope.
    var preparedCards by remember { mutableStateOf<List<FeaturedSourceCard>?>(null) }
    LaunchedEffect(items, editorial, prepared) {
        preparedCards = withContext(Dispatchers.Default) {
            val works = if (prepared) items else FeaturedHomeCards.items(items)
            works.map { anime ->
                val presentation = anime.homePresentation
                FeaturedSourceCard(
                    anime,
                    FeaturedHomeCards.key(anime),
                    if (editorial) {
                        featuredCaption(
                            year = presentation?.releaseYear,
                            badges = presentation?.badges.orEmpty(),
                            genres = anime.genre.orEmpty(),
                            details = presentation?.details.orEmpty(),
                        )
                    } else {
                        (presentation?.badges.orEmpty() + presentation?.details.orEmpty()).joinToString(" · ")
                    },
                    presentation?.choices.orEmpty().size > 1,
                )
            }
        }
    }
    val cards = preparedCards
    if (cards == null) {
        if (editorial) EditorialHomeHeroSkeleton() else FeaturedCoverSkeleton()
        return
    }
    val actions: @Composable (FeaturedSourceCard) -> Unit = { card ->
        if (onSources != null && card.hasAlternatives) {
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = .8f), contentColor = Color.White) {
                IconButton(onClick = { onSources(card.anime) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Outlined.SwapHoriz, androidStringResource(R.string.home_content_sources))
                }
            }
        }
    }
    val artwork: @Composable (FeaturedSourceCard, Modifier, PosterSource) -> Unit = { card, modifier, poster ->
        val anime = card.anime
        Box(modifier.nsfwPrivacy(anime)) {
            SourceHomeArtwork(
                data = anime,
                refreshKey = refreshKey,
                contentDescription = if (editorial) null else anime.title,
                background = editorial && !anime.backgroundUrl.isNullOrBlank(),
                modifier = Modifier.matchParentSize().posterSource(poster),
                initialPainter = posterSourcePlaceholder(poster),
                animateAppearance = true,
                onPainterReady = { poster.painter = it },
            )
        }
    }
    if (editorial) {
        EditorialHomeHero(
            items = cards,
            itemKey = FeaturedSourceCard::key,
            title = { it.anime.title },
            metadata = FeaturedSourceCard::metadata,
            artworkData = FeaturedSourceCard::anime,
            privacyModifier = { Modifier.nsfwPrivacy(it.anime) },
            heading = title,
            autoplay = autoplay,
            onOpen = { onClick(it.anime) },
            actions = actions,
            primaryAction = { primaryAction(it.anime) },
            secondaryAction = { secondaryAction(it.anime) },
            synopsis = { it.anime.description },
            artwork = artwork,
        )
    } else {
        FeaturedCoverCarousel(
            items = cards,
            itemKey = FeaturedSourceCard::key,
            title = { it.anime.title },
            metadata = FeaturedSourceCard::metadata,
            artworkData = FeaturedSourceCard::anime,
            privacyModifier = { Modifier.nsfwPrivacy(it.anime) },
            heading = title,
            autoplay = autoplay,
            onOpen = { onClick(it.anime) },
            actions = actions,
            artwork = artwork,
        )
    }
}
