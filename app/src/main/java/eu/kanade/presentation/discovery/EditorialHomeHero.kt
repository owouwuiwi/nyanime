package eu.kanade.presentation.discovery

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.horizontalScrollAxisRange
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import eu.kanade.presentation.motion.PosterSource
import eu.kanade.presentation.motion.appMotionEnabled
import eu.kanade.presentation.motion.posterNavigationRunning
import eu.kanade.presentation.motion.posterOpen
import eu.kanade.presentation.motion.rememberPosterSource
import eu.kanade.tachiyomi.R
import kotlinx.coroutines.launch

data class EditorialHomeAction(
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val icon: ImageVector? = null,
    val keepPreviewOpen: Boolean = false,
)

internal val EditorialHeroShape = RoundedCornerShape(20.dp)
private const val HERO_SELECTION_MILLIS = 380

@Composable
private fun editorialHeroStageHeight(): Dp {
    val window = LocalConfiguration.current
    val portrait = window.screenWidthDp <= window.screenHeightDp
    val stage = if (portrait) (window.screenWidthDp * 1.10f).dp.coerceIn(354.dp, 472.dp) else 300.dp
    val typography = MaterialTheme.typography
    // Reserve room for the tallest caption in the carousel, even with large system text.
    return with(LocalDensity.current) {
        val title = typography.headlineLarge.lineHeight.toDp() * 3
        val subtitle = typography.bodyMedium.lineHeight.toDp() * 2
        val button = maxOf(48.dp, typography.labelLarge.lineHeight.toDp() * 2 + 12.dp)
        val stacked = fontScale > 1.28f || window.screenWidthDp < 328
        val actions = if (stacked) button * 2 + 8.dp else button
        maxOf(stage, 106.dp + title + subtitle + actions)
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
    primaryAction: @Composable (T) -> EditorialHomeAction? = { null },
    secondaryAction: @Composable (T) -> EditorialHomeAction? = { null },
    synopsis: (T) -> String? = { null },
    selectorDetail: (T) -> String? = { null },
    artwork: @Composable (T, Modifier, PosterSource) -> Unit,
) {
    if (items.isEmpty()) return
    val keys = remember(items, itemKey) { items.map(itemKey) }
    val repeated = remember(items, title) { items.groupingBy(title).eachCount().filterValues { it > 1 }.keys }
    val size = keys.size
    var selectedKey by rememberSaveable { mutableStateOf(keys.first()) }
    var browsing by rememberSaveable { mutableStateOf(false) }
    key(keys) {
        val pager = remember {
            PagerState(
                currentPage = FeaturedCarouselPages.initial(size, keys.indexOf(selectedKey).coerceAtLeast(0)),
                pageCount = { if (size == 1) 1 else FeaturedCarouselPages.WINDOW },
            )
        }
        val motion = appMotionEnabled()
        val foreground = LocalHomeContentActive.current
        val active = foreground &&
            !browsing &&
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
        val previous = stringResource(R.string.home_previous_featured)
        val next = stringResource(R.string.home_next_featured)
        val position = stringResource(R.string.home_featured_count, selected + 1, size)
        val ambient = remember { mutableStateOf<Painter?>(null) }
        val slide: @Composable (Int, Boolean, Modifier) -> Unit = { index, expanded, imageModifier ->
            val item = items[index]
            val poster = rememberPosterSource(artworkData(item), EditorialHeroShape)
            if (index == selected && !expanded) {
                val painted = poster.painter
                SideEffect { ambient.value = painted }
            }
            val label = title(item)
            val details: () -> Unit = if (expanded) {
                {
                    browsing = false
                    onOpen(item)
                }
            } else {
                posterOpen(poster, label) { onOpen(item) }
            }
            val description = metadata(item)
            val variant = selectorDetail(item)?.takeIf { label in repeated && it !in description }
            EditorialHeroSlide(
                title = label,
                subtitle = listOfNotNull(description.takeIf(String::isNotBlank), variant).joinToString(" · "),
                synopsis = if (expanded) synopsis(item) else null,
                heading = heading,
                expanded = expanded,
                modifier = privacyModifier(item),
                poster = poster,
                onDetails = details,
                onBrowse = { browsing = true },
                primary = primaryAction(item)?.dismissOnTap(expanded) { browsing = false },
                secondary = secondaryAction(item)?.dismissOnTap(expanded) { browsing = false },
                actions = { actions(item) },
            ) { target -> artwork(item, target.then(imageModifier), poster) }
        }
        Box(Modifier.fillMaxWidth().featuredBackdrop(ambient)) {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                HorizontalPager(
                    state = pager,
                    key = { it },
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    pageSpacing = 20.dp,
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
                        if (size > 1) {
                            stateDescription = position
                            horizontalScrollAxisRange = ScrollAxisRange(
                                value = { selected.toFloat() },
                                maxValue = { (size - 1).toFloat() },
                            )
                            customActions = listOf(
                                CustomAccessibilityAction(previous) {
                                    step(-1)
                                    true
                                },
                                CustomAccessibilityAction(next) {
                                    step(1)
                                    true
                                },
                            )
                        }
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
                    val parallax = if (motion) {
                        Modifier.graphicsLayer {
                            val distance = pager.getOffsetDistanceInPages(page).coerceIn(-1f, 1f)
                            translationX = -distance * this.size.width * .16f
                        }
                    } else {
                        Modifier
                    }
                    slide(FeaturedCarouselPages.index(page, size), false, parallax)
                }
                if (size > 1) {
                    FeaturedPosition(
                        count = size,
                        selected = selected,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            }
        }
        if (browsing && foreground) {
            FeaturedBrowser(
                keys = keys,
                initial = selected,
                motion = motion,
                onSelection = { index ->
                    selectedKey = keys[index]
                    pager.requestScrollToPage(FeaturedCarouselPages.initial(size, index))
                },
                onClose = { browsing = false },
            ) { index -> slide(index, true, Modifier) }
        }
    }
}

private fun EditorialHomeAction.dismissOnTap(expanded: Boolean, dismiss: () -> Unit): EditorialHomeAction =
    if (!expanded || keepPreviewOpen) {
        this
    } else {
        copy(onClick = {
            dismiss()
            onClick()
        })
    }

@Composable
internal fun EditorialHomeHeroSkeleton() {
    val stageHeight = editorialHeroStageHeight()
    HomeSkeleton {
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.fillMaxWidth().height(stageHeight).clip(EditorialHeroShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                SkeletonBlock(Modifier.padding(12.dp).width(92.dp).height(28.dp))
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SkeletonBlock(Modifier.fillMaxWidth(.8f).height(28.dp))
                    SkeletonBlock(Modifier.fillMaxWidth(.45f).height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        repeat(2) { SkeletonBlock(Modifier.weight(1f).height(48.dp)) }
                    }
                }
            }
            Box(Modifier.height(FeaturedIndicatorHeight), contentAlignment = Alignment.Center) {
                SkeletonBlock(Modifier.width(58.dp).height(4.dp))
            }
        }
    }
}
