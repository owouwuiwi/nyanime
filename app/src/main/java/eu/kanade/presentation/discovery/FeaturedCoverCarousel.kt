package eu.kanade.presentation.discovery

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.horizontalScrollAxisRange
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.absoluteValue
import androidx.compose.ui.res.stringResource as androidStringResource

/** A finite lazy window with room to swipe in either direction, without a visible last/first jump. */
internal object FeaturedCarouselPages {
    const val WINDOW = 1_000_000
    const val INTERVAL_MILLIS = 6_000L
    const val SWIPE_THRESHOLD = 0.35f
    val pageSpacing = 10.dp
    val stagePadding = 12.dp
    fun index(page: Int, count: Int): Int = Math.floorMod(page, count.coerceAtLeast(1))
    fun initial(count: Int, selected: Int = 0): Int = if (count <= 1) {
        0
    } else {
        WINDOW / 2 - WINDOW / 2 % count + selected.coerceIn(0, count - 1)
    }
    fun coverWidth(width: Dp): Dp = (width * .66f).coerceAtMost(280.dp)
    fun coverHeight(width: Dp): Dp = coverWidth(width) / .72f
    fun stageHeight(width: Dp): Dp = coverHeight(width) + stagePadding * 2
}

/** Wait for a full idle interval. A gesture can interrupt one advance while the timer survives. */
internal suspend fun runFeaturedAutoplay(scrolling: Flow<Boolean>, advance: suspend () -> Unit) {
    while (true) {
        scrolling.first { !it }
        val interrupted = withTimeoutOrNull(FeaturedCarouselPages.INTERVAL_MILLIS) {
            scrolling.first { it }
        }
        if (interrupted == true) continue
        try {
            // MutatorMutex cancels its caller's Job when a user scroll takes over.
            coroutineScope { advance() }
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive()
        }
    }
}

private const val AUTOPLAY_MIN_VISIBLE_FRACTION = 0.60f

/** The body decides visibility; scrolling never launches or restarts a network request. */
@Composable
internal fun featuredCarouselAutoplay(listState: LazyListState, key: String, active: Boolean = true): Boolean {
    val inset = with(androidx.compose.ui.platform.LocalDensity.current) { LocalHomeContentInset.current.roundToPx() }
    val visible by remember(listState, key, active, inset) {
        derivedStateOf {
            if (!active || listState.isScrollInProgress) return@derivedStateOf false
            val layout = listState.layoutInfo
            val item = layout.visibleItemsInfo.firstOrNull { it.key == key }
            val shown = item?.let {
                (
                    minOf(it.offset + it.size, layout.viewportEndOffset) -
                        maxOf(it.offset, layout.viewportStartOffset + inset)
                    )
                    .coerceAtLeast(0)
            } ?: 0
            item != null && shown >= item.size * AUTOPLAY_MIN_VISIBLE_FRACTION
        }
    }
    return visible
}

/** Shared by extension video, extension manga and the optional catalogue fallback. */
@Composable
internal fun <T : Any> FeaturedCoverCarousel(
    items: List<T>,
    itemKey: (T) -> String,
    title: (T) -> String,
    metadata: (T) -> String,
    artworkData: (T) -> Any,
    privacyModifier: (T) -> Modifier = { Modifier },
    heading: String = androidStringResource(R.string.home_content_featured),
    autoplay: Boolean = false,
    onOpen: (T) -> Unit,
    actions: @Composable (T) -> Unit = {},
    artwork: @Composable (T, Modifier, PosterSource) -> Unit,
) {
    if (items.isEmpty()) return
    val keys = remember(items, itemKey) { items.map(itemKey) }
    var selectedKey by rememberSaveable { mutableStateOf(keys.first()) }
    key(keys) {
        // Persist the selected work, since a gesture or an interrupted rotation can leave a fractional offset.
        val pager = remember {
            PagerState(
                currentPage = FeaturedCarouselPages.initial(keys.size, keys.indexOf(selectedKey)),
                pageCount = { if (keys.size == 1) 1 else FeaturedCarouselPages.WINDOW },
            )
        }
        val motion = appMotionEnabled()
        val navigating = posterNavigationRunning()
        val active = LocalHomeContentActive.current
        val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
        val touchExploration = featuredCarouselTouchExploration()
        val windowFocused = LocalWindowInfo.current.isWindowFocused
        var touching by remember { mutableStateOf(false) }
        val current by remember { derivedStateOf { FeaturedCarouselPages.index(pager.settledPage, items.size) } }
        val scrolling by remember { derivedStateOf { pager.isScrollInProgress } }
        val autoplayVisible by rememberUpdatedState(autoplay)
        val onScreen = active &&
            windowFocused &&
            !navigating &&
            lifecycle.isAtLeast(Lifecycle.State.RESUMED)
        val canRotate = onScreen && motion && !touchExploration && items.size > 1
        LaunchedEffect(pager) {
            snapshotFlow {
                pager.settledPage.takeIf { !pager.isScrollInProgress && pager.currentPageOffsetFraction == 0f }
            }.collect { page ->
                if (page != null) selectedKey = keys[FeaturedCarouselPages.index(page, keys.size)]
            }
        }
        LaunchedEffect(pager, onScreen) {
            if (!onScreen && pager.currentPageOffsetFraction != 0f) {
                // Recover an interrupted animation only while the carousel cannot receive a gesture.
                pager.requestScrollToPage(pager.currentPage)
            }
        }
        LaunchedEffect(pager, canRotate) {
            if (canRotate) {
                runFeaturedAutoplay(snapshotFlow { !autoplayVisible || touching || pager.isScrollInProgress }) {
                    if (pager.currentPage >= FeaturedCarouselPages.WINDOW - items.size * 2 ||
                        pager.currentPage < items.size * 2
                    ) {
                        val selected = FeaturedCarouselPages.index(pager.currentPage, items.size)
                        pager.scrollToPage(FeaturedCarouselPages.initial(items.size, selected))
                    }
                    pager.animateScrollToPage(
                        pager.currentPage + 1,
                        animationSpec = tween(460, easing = FastOutSlowInEasing),
                    )
                }
            }
        }
        val positionLabel = androidStringResource(R.string.home_featured_position, heading, current + 1, items.size)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            BoxWithConstraints(Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                val coverWidth = FeaturedCarouselPages.coverWidth(maxWidth)
                val inset = (maxWidth - coverWidth) / 2
                HorizontalPager(
                    state = pager,
                    pageSize = PageSize.Fixed(coverWidth),
                    contentPadding = PaddingValues(horizontal = inset, vertical = FeaturedCarouselPages.stagePadding),
                    pageSpacing = FeaturedCarouselPages.pageSpacing,
                    flingBehavior = PagerDefaults.flingBehavior(
                        state = pager,
                        snapAnimationSpec = if (motion) {
                            spring(
                                stiffness = Spring.StiffnessLow,
                                visibilityThreshold = 1f,
                            )
                        } else {
                            snap()
                        },
                        snapPositionalThreshold = FeaturedCarouselPages.SWIPE_THRESHOLD,
                    ),
                    userScrollEnabled = active && items.size > 1 && !navigating,
                    key = { it },
                    modifier = Modifier.fillMaxWidth().height(FeaturedCarouselPages.stageHeight(maxWidth))
                        .semantics {
                            collectionInfo = CollectionInfo(1, items.size)
                            stateDescription = positionLabel
                            horizontalScrollAxisRange = ScrollAxisRange(
                                value = { current.toFloat() },
                                maxValue = { (items.size - 1).toFloat() },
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
                    val item = items[FeaturedCarouselPages.index(page, items.size)]
                    val poster = rememberPosterSource(artworkData(item), RoundedCornerShape(24.dp))
                    val open = posterOpen(poster, title(item)) { onOpen(item) }
                    val centered = page == pager.settledPage
                    Box(
                        Modifier.fillMaxSize().then(privacyModifier(item)).graphicsLayer {
                            val offset = ((pager.currentPage - page) + pager.currentPageOffsetFraction)
                                .coerceIn(-2f, 2f)
                            val distance = offset.absoluteValue
                            scaleX = 1f - .15f * distance
                            scaleY = scaleX
                            alpha = 1f - .42f * distance
                        }.then(if (centered) Modifier else Modifier.clearAndSetSemantics {})
                            .clip(RoundedCornerShape(24.dp))
                            .cancelFeaturedTapOnDrag()
                            .clickable(enabled = centered && !scrolling, role = Role.Button, onClick = open),
                    ) {
                        artwork(item, Modifier.fillMaxSize(), poster)
                        if (centered) {
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(8.dp).posterForeground(poster)
                                    .graphicsLayer {
                                        alpha = if (motion) {
                                            (1f - pager.currentPageOffsetFraction.absoluteValue * 2f).coerceIn(0f, 1f)
                                        } else {
                                            1f
                                        }
                                    },
                            ) {
                                actions(item)
                            }
                        }
                    }
                }
            }
            val item = items[current]
            Row(
                featuredCaptionModifier().then(privacyModifier(item)).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        title(item),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val details = metadata(item)
                    if (details.isNotBlank()) {
                        Text(
                            details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (items.size > 1) {
                    Text(
                        androidStringResource(R.string.home_featured_count, current + 1, items.size),
                        modifier = Modifier.clearAndSetSemantics {}
                            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun featuredCarouselTouchExploration(): Boolean {
    val manager = LocalContext.current.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    var enabled by remember(manager) { mutableStateOf(manager?.isTouchExplorationEnabled == true) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { enabled = it }
        manager?.addTouchExplorationStateChangeListener(listener)
        onDispose { manager?.removeTouchExplorationStateChangeListener(listener) }
    }
    return enabled
}

@Composable
internal fun homeSectionHeaderHeight(): Dp = with(LocalDensity.current) {
    (MaterialTheme.typography.titleMedium.lineHeight.toDp() * 2 + 8.dp).coerceAtLeast(56.dp)
}

@Composable
private fun featuredCaptionModifier(): Modifier {
    val height = with(LocalDensity.current) {
        MaterialTheme.typography.titleMedium.lineHeight.toDp() *
            2 +
            MaterialTheme.typography.bodySmall.lineHeight.toDp() +
            18.dp
    }
    return Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 20.dp)
        .height(height)
        .clip(RoundedCornerShape(20.dp))
        .background(MaterialTheme.colorScheme.surfaceContainer)
}

@Composable
internal fun FeaturedCoverSkeleton() {
    HomeSkeleton {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            BoxWithConstraints(Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                val coverWidth = FeaturedCarouselPages.coverWidth(maxWidth)
                val coverHeight = FeaturedCarouselPages.coverHeight(maxWidth)
                Box(
                    Modifier.fillMaxWidth().height(FeaturedCarouselPages.stageHeight(maxWidth)).clipToBounds(),
                    contentAlignment = Alignment.Center,
                ) {
                    listOf(-1, 1, 0).forEach { side ->
                        Box(
                            Modifier.offset(x = (coverWidth + FeaturedCarouselPages.pageSpacing) * side)
                                .width(coverWidth).height(coverHeight)
                                .graphicsLayer {
                                    scaleX = if (side == 0) 1f else .85f
                                    scaleY = scaleX
                                    alpha = if (side == 0) 1f else .58f
                                }.clip(RoundedCornerShape(24.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        )
                    }
                }
            }
            Column(
                featuredCaptionModifier().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                SkeletonBlock(Modifier.fillMaxWidth(.63f).height(16.dp))
                SkeletonBlock(Modifier.fillMaxWidth(.39f).height(12.dp))
            }
        }
    }
}
