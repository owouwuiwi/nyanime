package eu.kanade.presentation.discovery

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.horizontalScrollAxisRange
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import eu.kanade.presentation.motion.PosterSource
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.motion.posterForeground
import eu.kanade.presentation.motion.posterNavigationRunning
import eu.kanade.presentation.motion.posterOpen
import eu.kanade.presentation.motion.rememberPosterSource
import eu.kanade.tachiyomi.R
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.heading as headingSemantics

data class EditorialHomeAction(
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
)

private val EditorialHeroShape = RoundedCornerShape(28.dp)
private val EditorialHeroSurface = Color(0xFF101012)
private val EditorialHeroContent = Color.White
private val EditorialHeroSecondary = Color(0xFFE5E2E9)
private val EditorialHeroMinimumHeight = 358.dp
private val EditorialHeroMinimumHeightPerFontScale = 64.dp
private val EditorialHeroActionInset = 10.dp
private val EditorialHeroActionHeight = 48.dp
private val EditorialHeroArrowSize = 18.dp
private val EditorialHeroArrowSpacing = 8.dp
private val EditorialHeroCopyInset = 18.dp
private val EditorialHeroCopySpacing = 10.dp
private val EditorialHeroCopyTopInset = EditorialHeroActionHeight + EditorialHeroActionInset
private val EditorialHeroMeasurementAllowance = 2.dp
private const val HERO_TITLE_LINES = 3
private const val HERO_SUBTITLE_LINES = 2
private const val HERO_ACTION_LINES = 2
private const val HERO_SELECTION_MILLIS = 380

@Composable
private fun editorialHeroStageHeight(): Dp {
    val density = LocalDensity.current
    val typography = MaterialTheme.typography
    val buttonPadding = ButtonDefaults.ContentPadding
    return remember(density, typography, buttonPadding) {
        with(density) {
            val minimumHeight = EditorialHeroMinimumHeight +
                EditorialHeroMinimumHeightPerFontScale *
                (fontScale.coerceAtLeast(1f) - 1f)
            val titleHeight = typography.headlineLarge.lineHeight.toDp() * HERO_TITLE_LINES
            val subtitleHeight = typography.bodyMedium.lineHeight.toDp() * HERO_SUBTITLE_LINES
            val headingHeight = typography.labelMedium.lineHeight.toDp() * 2
            val labelHeight = typography.labelLarge.lineHeight.toDp() * HERO_ACTION_LINES
            val actionHeight = maxOf(
                EditorialHeroActionHeight,
                maxOf(EditorialHeroArrowSize, labelHeight) +
                    buttonPadding.calculateTopPadding() +
                    buttonPadding.calculateBottomPadding(),
            )
            val copyHeight = headingHeight + titleHeight + subtitleHeight + actionHeight + EditorialHeroCopySpacing * 3
            // The pager shares one viewport so settling on a longer title never moves the feed below it.
            maxOf(
                minimumHeight,
                EditorialHeroCopyTopInset + copyHeight + EditorialHeroCopyInset + EditorialHeroMeasurementAllowance,
            )
        }
    }
}

/** The art, title and unit action all describe the same source item. */
@Composable
internal fun <T : Any> EditorialHomeHero(
    items: List<T>,
    itemKey: (T) -> String,
    title: (T) -> String,
    metadata: (T) -> String,
    artworkData: (T) -> Any,
    privacyModifier: (T) -> Modifier = { Modifier },
    heading: String = stringResource(R.string.home_content_featured),
    autoplay: Boolean = false,
    onOpen: (T) -> Unit,
    actions: @Composable (T) -> Unit = {},
    primaryAction: (T) -> EditorialHomeAction? = { null },
    selectorDetail: (T) -> String? = { null },
    artwork: @Composable (T, Modifier, PosterSource) -> Unit,
) {
    if (items.isEmpty()) return
    val keys = remember(items, itemKey) { items.map(itemKey) }
    val repeated = remember(items, title) { items.groupingBy(title).eachCount().filterValues { it > 1 }.keys }
    val size = keys.size
    var selectedKey by rememberSaveable { mutableStateOf(keys.first()) }
    key(keys) {
        val pager = remember {
            PagerState(
                currentPage = FeaturedCarouselPages.initial(size, keys.indexOf(selectedKey).coerceAtLeast(0)),
                pageCount = { if (size == 1) 1 else FeaturedCarouselPages.WINDOW },
            )
        }
        val motion = appMotionEnabled()
        val active = LocalHomeContentActive.current &&
            LocalWindowInfo.current.isWindowFocused &&
            !posterNavigationRunning()
        val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
        val touchExploration = featuredCarouselTouchExploration()
        var touching by remember { mutableStateOf(false) }
        val visible by rememberUpdatedState(autoplay)
        val canRotate = active &&
            lifecycle.isAtLeast(Lifecycle.State.RESUMED) &&
            motion &&
            !touchExploration &&
            size > 1
        val selected by remember(pager) {
            derivedStateOf { FeaturedCarouselPages.index(pager.settledPage, size) }
        }
        val scope = rememberCoroutineScope()

        LaunchedEffect(pager) {
            snapshotFlow { selected }.collect { selectedKey = keys[it] }
        }
        LaunchedEffect(pager, active) {
            if (!active && pager.currentPageOffsetFraction != 0f) {
                pager.requestScrollToPage(pager.currentPage)
            }
        }
        LaunchedEffect(pager, canRotate) {
            if (canRotate) {
                runFeaturedAutoplay(snapshotFlow { !visible || touching || pager.isScrollInProgress }) {
                    if (pager.settledPage >= FeaturedCarouselPages.WINDOW - size * 2) {
                        pager.scrollToPage(FeaturedCarouselPages.initial(size, selected))
                    }
                    pager.animateScrollToPage(
                        pager.settledPage + 1,
                        animationSpec = tween(HERO_SELECTION_MILLIS, easing = FastOutSlowInEasing),
                    )
                }
            }
        }

        fun step(direction: Int) {
            scope.launch {
                if (pager.currentPage < size || pager.currentPage >= FeaturedCarouselPages.WINDOW - size) {
                    pager.scrollToPage(FeaturedCarouselPages.initial(size, selected))
                }
                val nextPage = pager.currentPage + direction
                if (motion) {
                    pager.animateScrollToPage(nextPage, animationSpec = tween(HERO_SELECTION_MILLIS))
                } else {
                    pager.scrollToPage(nextPage)
                }
            }
        }
        Column(Modifier.fillMaxWidth()) {
            HorizontalPager(
                state = pager,
                key = { it },
                contentPadding = PaddingValues(horizontal = 16.dp),
                pageSpacing = 10.dp,
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pager,
                    snapAnimationSpec = if (motion) {
                        spring(stiffness = Spring.StiffnessLow, visibilityThreshold = 1f)
                    } else {
                        snap()
                    },
                    snapPositionalThreshold = FeaturedCarouselPages.SWIPE_THRESHOLD,
                ),
                userScrollEnabled = active && size > 1,
                modifier = Modifier.fillMaxWidth().height(editorialHeroStageHeight()).semantics {
                    collectionInfo = CollectionInfo(1, size)
                    horizontalScrollAxisRange = ScrollAxisRange(
                        value = { selected.toFloat() },
                        maxValue = { (size - 1).toFloat() },
                    )
                }.pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        touching = true
                        try {
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                            } while (event.changes.any { it.pressed })
                        } finally {
                            touching = false
                        }
                    }
                },
            ) { page ->
                val item = items[FeaturedCarouselPages.index(page, size)]
                val poster = rememberPosterSource(artworkData(item), EditorialHeroShape)
                val label = title(item)
                val details = posterOpen(poster, label) { onOpen(item) }
                val description = metadata(item)
                val variant = selectorDetail(item)?.takeIf { label in repeated && it !in description }
                EditorialHeroSlide(
                    title = label,
                    subtitle = listOfNotNull(description.takeIf(String::isNotBlank), variant).joinToString(" · "),
                    heading = heading,
                    modifier = privacyModifier(item),
                    poster = poster,
                    onDetails = details,
                    primary = primaryAction(item),
                    actions = { actions(item) },
                ) { imageModifier -> artwork(item, imageModifier, poster) }
            }
            if (size > 1) {
                Row(
                    Modifier.align(Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { step(-1) }, enabled = active) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.home_previous_featured))
                    }
                    Text(
                        stringResource(R.string.home_featured_count, selected + 1, size),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    IconButton(onClick = { step(1) }, enabled = active) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, stringResource(R.string.home_next_featured))
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorialHeroSlide(
    title: String,
    subtitle: String,
    heading: String,
    modifier: Modifier,
    poster: PosterSource,
    onDetails: () -> Unit,
    primary: EditorialHomeAction?,
    actions: @Composable () -> Unit,
    artwork: @Composable (Modifier) -> Unit,
) {
    val bottomScrim = remember {
        Brush.verticalGradient(
            0f to Color.Transparent,
            .34f to EditorialHeroSurface.copy(alpha = .10f),
            .62f to EditorialHeroSurface.copy(alpha = .76f),
            .85f to EditorialHeroSurface.copy(alpha = .97f),
            1f to EditorialHeroSurface,
        )
    }
    Box(
        Modifier.fillMaxSize().then(modifier).clip(EditorialHeroShape)
            .background(EditorialHeroSurface)
            .border(1.dp, Color.White.copy(alpha = .12f), EditorialHeroShape),
    ) {
        artwork(Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(bottomScrim))
        Box(Modifier.align(Alignment.TopEnd).padding(EditorialHeroActionInset).posterForeground(poster)) { actions() }
        Column(
            Modifier.align(Alignment.BottomStart)
                .widthIn(max = 480.dp)
                .padding(
                    start = EditorialHeroCopyInset,
                    end = EditorialHeroCopyInset,
                    top = EditorialHeroCopyTopInset,
                    bottom = EditorialHeroCopyInset,
                )
                .posterForeground(poster),
            verticalArrangement = Arrangement.spacedBy(EditorialHeroCopySpacing, Alignment.Bottom),
        ) {
            if (heading.isNotBlank()) {
                Text(
                    heading,
                    Modifier.semantics { headingSemantics() },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = EditorialHeroSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                title,
                Modifier.clickable(role = Role.Button, onClick = onDetails),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
                color = EditorialHeroContent,
                maxLines = HERO_TITLE_LINES,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = EditorialHeroSecondary,
                    maxLines = HERO_SUBTITLE_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val action = primary ?: EditorialHomeAction(stringResource(R.string.home_editorial_details), onDetails)
            Button(
                onClick = action.onClick,
                enabled = action.enabled,
                modifier = Modifier.heightIn(min = EditorialHeroActionHeight),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HomeCinemaRed,
                    contentColor = Color.White,
                    disabledContainerColor = EditorialHeroSecondary,
                    disabledContentColor = EditorialHeroSurface,
                ),
            ) {
                Box(contentAlignment = Alignment.CenterStart) {
                    Text(
                        action.label,
                        modifier = Modifier.padding(end = EditorialHeroArrowSize + EditorialHeroArrowSpacing),
                        maxLines = HERO_ACTION_LINES,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowForward,
                        null,
                        Modifier.align(Alignment.CenterEnd).size(EditorialHeroArrowSize),
                    )
                }
            }
        }
    }
}

@Composable
internal fun EditorialHomeHeroSkeleton() {
    val stageHeight = editorialHeroStageHeight()
    HomeSkeleton {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(EditorialHeroShape)) {
            SkeletonBlock(Modifier.fillMaxWidth().height(stageHeight))
        }
    }
}
