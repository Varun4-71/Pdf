package com.example.ui.viewer

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.engine.NormRect
import com.example.engine.PageLink
import com.example.engine.PageTransition
import com.example.engine.SearchHit
import com.example.engine.ViewerSession
import com.example.engine.rotateNorm
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Reports taps and double taps without ever blocking scrolling or pinching. */
@Composable
fun Modifier.tapGestures(
    shouldIgnoreTap: () -> Boolean = { false },
    onTap: () -> Unit,
    onDoubleTap: (Offset) -> Unit
): Modifier {
    val ignore = rememberUpdatedState(shouldIgnoreTap)
    val tap = rememberUpdatedState(onTap)
    val double = rememberUpdatedState(onDoubleTap)
    return this.pointerInput(Unit) {
        detectTapGestures(
            onTap = {
                if (!ignore.value.invoke()) tap.value.invoke()
            },
            onDoubleTap = { offset ->
                if (!ignore.value.invoke()) double.value.invoke(offset)
            }
        )
    }
}

/**
 * Pinch to zoom around the exact midpoint between active fingers, tracking both scale change and
 * centroid movement, plus one-finger panning once zoomed in.
 * Listens before the scroll containers so it can claim two-finger gestures.
 */
@Composable
fun Modifier.pinchZoomGestures(
    state: ViewerState,
    panVertical: Boolean,
    viewportW: Float,
    viewportH: Float,
    baseW: () -> Float,
    baseH: () -> Float,
    focalOffsetY: Float = 0f,
    computePanX: ((panBefore: Float, zoomBefore: Float, zoomAfter: Float, prevFocalX: Float, currFocalX: Float) -> Float)? = null,
    computeMaxPanX: ((zoom: Float) -> Float)? = null,
    onContinuousPinch: ((zoomBefore: Float, zoomAfter: Float, prevFocalY: Float, currFocalY: Float) -> Unit)? = null,
    onContinuousPinchPause: (() -> Unit)? = null
): Modifier {
    val curViewportW = rememberUpdatedState(viewportW)
    val curViewportH = rememberUpdatedState(viewportH)
    val curBaseW = rememberUpdatedState(baseW)
    val curBaseH = rememberUpdatedState(baseH)
    val curFocalOffsetY = rememberUpdatedState(focalOffsetY)
    val curComputePanX = rememberUpdatedState(computePanX)
    val curComputeMaxPanX = rememberUpdatedState(computeMaxPanX)
    val curOnContinuousPinch = rememberUpdatedState(onContinuousPinch)
    val curOnContinuousPinchPause = rememberUpdatedState(onContinuousPinchPause)

    return this.pointerInput(state, panVertical) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var hadMultiTouch = false
            var pinchActive = false
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressedCount = event.changes.count { it.pressed }
                    val samples = event.changes.map { c ->
                        PointerSample(
                            id = c.id.value,
                            prevX = c.previousPosition.x,
                            prevY = c.previousPosition.y,
                            currX = c.position.x,
                            currY = c.position.y,
                            prevPressed = c.previousPressed,
                            currPressed = c.pressed
                        )
                    }
                    val frame = computePinchFrame(samples)

                    if (pressedCount >= 2) {
                        hadMultiTouch = true
                        pinchActive = true
                        if (frame != null && frame.pointerCount >= 2) {
                            val before = state.zoom
                            val after = (before * frame.zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
                            val offsetY = curFocalOffsetY.value
                            val prevFy = frame.prevCentroidY - offsetY
                            val currFy = frame.currCentroidY - offsetY
                            val vw = curViewportW.value
                            val vh = curViewportH.value
                            val bw = curBaseW.value.invoke()
                            val bh = curBaseH.value.invoke()

                            val customPanX = curComputePanX.value
                            val newPanX = if (customPanX != null) {
                                customPanX(state.panX, before, after, frame.prevCentroidX, frame.currCentroidX)
                            } else {
                                computeAxisZoom(
                                    viewportSize = vw,
                                    baseSize = bw,
                                    panBefore = state.panX,
                                    zoomBefore = before,
                                    zoomAfter = after,
                                    prevFocal = frame.prevCentroidX,
                                    currFocal = frame.currCentroidX
                                )
                            }
                            val newPanY = if (panVertical) {
                                computeAxisZoom(
                                    viewportSize = vh,
                                    baseSize = bh,
                                    panBefore = state.panY,
                                    zoomBefore = before,
                                    zoomAfter = after,
                                    prevFocal = prevFy,
                                    currFocal = currFy
                                )
                            } else {
                                state.panY
                            }

                            state.zoom = after
                            state.panX = newPanX
                            if (panVertical) {
                                state.panY = newPanY
                            } else {
                                curOnContinuousPinch.value?.invoke(before, after, frame.prevCentroidY, frame.currCentroidY)
                            }
                            state.pulsePageIndicator()
                        }
                        for (change in event.changes) {
                            if (change.positionChanged()) change.consume()
                        }
                    } else {
                        if (pinchActive) {
                            pinchActive = false
                            curOnContinuousPinchPause.value?.invoke()
                        }
                        if (pressedCount == 1 && state.zoom > ZOOM_SNAP_EPSILON && frame != null) {
                            val dx = frame.currCentroidX - frame.prevCentroidX
                            val dy = frame.currCentroidY - frame.prevCentroidY
                            val vw = curViewportW.value
                            val vh = curViewportH.value
                            val bw = curBaseW.value.invoke()
                            val bh = curBaseH.value.invoke()
                            val maxX = curComputeMaxPanX.value?.invoke(state.zoom)
                                ?: max(0f, bw * state.zoom - vw)
                            val maxY = max(0f, bh * state.zoom - vh)
                            state.panX = (state.panX - dx).coerceIn(0f, maxX)
                            if (panVertical) {
                                state.panY = (state.panY - dy).coerceIn(0f, maxY)
                                for (change in event.changes) {
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        }
                    }
                } while (event.changes.any { it.pressed })
            } finally {
                if (pinchActive) curOnContinuousPinchPause.value?.invoke()
                if (hadMultiTouch) {
                    state.lastPinchEndMs = System.currentTimeMillis()
                }
            }
        }
    }
}

/** One rendered page with search highlights and tappable links on top. */
@Composable
fun PdfPage(
    session: ViewerSession,
    index: Int,
    width: Dp,
    rotation: Int,
    colorMode: ColorMode,
    hits: List<SearchHit>,
    activeHit: SearchHit?,
    onLink: (PageLink) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val widthPx = with(density) { width.roundToPx() }
    val ratio = session.ratioOf(index, rotation)
    val height = width * ratio
    var bitmap by remember(index, rotation) { mutableStateOf<Bitmap?>(null) }
    val bucket = ((widthPx + 127) / 128) * 128

    LaunchedEffect(session, index, rotation, bucket) {
        if (bitmap != null) delay(90)
        val rendered = session.renderPage(index, bucket, rotation)
        if (rendered != null) bitmap = rendered
    }
    val links by produceState(initialValue = emptyList<PageLink>(), session, index) {
        value = session.loadLinks(index)
    }

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .background(Color.White)
    ) {
        val shown = bitmap
        if (shown != null) {
            val image = remember(shown) { shown.asImageBitmap() }
            Image(
                bitmap = image,
                contentDescription = "Page ${index + 1} of ${session.pageCount}",
                contentScale = ContentScale.FillBounds,
                colorFilter = colorFilterFor(colorMode),
                modifier = Modifier.fillMaxSize()
            )
        }
        if (hits.isNotEmpty()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                for (hit in hits) {
                    val active = hit === activeHit
                    val color = if (active) Color(0x99FF8A00) else Color(0x66FFEB3B)
                    for (r in hit.rects) {
                        val rr = rotateNorm(r, rotation)
                        drawRect(
                            color = color,
                            topLeft = Offset(rr.left * size.width, rr.top * size.height),
                            size = Size((rr.right - rr.left) * size.width, (rr.bottom - rr.top) * size.height)
                        )
                    }
                }
            }
        }
        for (link in links) {
            val rr = rotateNorm(NormRect(link.left, link.top, link.right, link.bottom), rotation)
            val linkDesc = if (link.targetPage >= 0) {
                "Go to page ${link.targetPage + 1}"
            } else if (!link.uri.isNullOrBlank()) {
                "Open link ${link.uri}"
            } else {
                "PDF link"
            }
            Box(
                modifier = Modifier
                    .offset(x = width * rr.left, y = height * rr.top)
                    .size(width * (rr.right - rr.left), height * (rr.bottom - rr.top))
                    .semantics { contentDescription = linkDesc }
                    .clickable(role = Role.Button) { onLink(link) }
            )
        }
    }
}

/** All pages stacked vertically. Zoom widens every page linearly; the content pans sideways. */
@Composable
fun ContinuousView(
    session: ViewerSession,
    state: ViewerState,
    search: SearchState,
    topPad: Dp,
    bottomPad: Dp,
    onLink: (PageLink) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val lastIndex = max(0, session.pageCount - 1)
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = state.currentPage.coerceIn(0, lastIndex),
        initialFirstVisibleItemScrollOffset = state.pendingScrollOffset.coerceAtLeast(0)
    )
    var activePinchAnchor by remember { mutableStateOf<ContinuousPinchAnchor?>(null) }

    LaunchedEffect(listState) {
        if (state.pendingScrollOffset > 0) {
            state.pendingScrollOffset = 0
        }
        snapshotFlow {
            val info = listState.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
            var page = listState.firstVisibleItemIndex
            for (item in info.visibleItemsInfo) {
                if (item.offset <= center && item.offset + item.size >= center) {
                    page = item.index
                    break
                }
            }
            Triple(page, listState.firstVisibleItemScrollOffset, listState.isScrollInProgress)
        }.collect { (page, offset, inProgress) ->
            val pageChanged = page != state.currentPage
            state.currentPage = page
            state.scrollOffset = offset
            state.scrolling = inProgress
            if (inProgress || pageChanged) {
                state.pulsePageIndicator()
            }
        }
    }
    LaunchedEffect(state.jumpTo) {
        val target = state.jumpTo
        if (target != null) {
            listState.scrollToItem(target.coerceIn(0, lastIndex), 0)
            state.pulsePageIndicator()
            state.jumpTo = null
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize().clipToBounds()) {
        val viewportW = maxWidth
        val viewportPx = with(density) { viewportW.toPx() }
        val viewportHPx = with(density) { maxHeight.toPx() }
        val pageSpacingPx = with(density) { 10.dp.toPx() }
        val pageInsetPx = with(density) { 16.dp.toPx() }
        val afterContentPaddingPx = with(density) { (bottomPad + 16.dp).toPx() }
        val basePageW = (viewportW - 16.dp).coerceAtLeast(1.dp)
        val pageW = basePageW * state.zoom
        val contentW = pageW + 16.dp
        val current = search.currentHit
        val groupedHits = search.hitsByPage

        fun pageHeightAtZoom(index: Int, zoom: Float): Float {
            val widthAtZoom = computeContinuousPageWidth(viewportPx, pageInsetPx, zoom)
            return widthAtZoom * session.ratioOf(index, state.rotation)
        }

        // Keep horizontal pan within bounds when viewport or rotation changes.
        LaunchedEffect(viewportPx, state.zoom, state.rotation) {
            val maxPanX = computeContinuousMaxPanX(viewportPx, pageInsetPx, state.zoom)
            if (state.panX > maxPanX) state.panX = maxPanX
            if (state.panX < 0f || !state.panX.isFinite()) state.panX = 0f
        }

        fun scrollWithAnchor(zoomAfter: Float, prevFocalY: Float, currFocalY: Float) {
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            if (visible.isEmpty()) return
            val metrics = visible.map { ContinuousItemMetric(it.index, it.offset, it.size) }
            val anchor = activePinchAnchor ?: captureContinuousPinchAnchor(
                visibleItems = metrics,
                viewportStartOffset = info.viewportStartOffset,
                focalY = prevFocalY
            )?.also { activePinchAnchor = it } ?: return

            val target = computeContinuousAnchorTarget(
                anchor = anchor,
                currFocalY = currFocalY,
                zoomAfter = zoomAfter,
                viewportStartOffset = info.viewportStartOffset,
                viewportHeightPx = viewportHPx,
                afterContentPaddingPx = afterContentPaddingPx,
                pageSpacingPx = pageSpacingPx,
                pageCount = session.pageCount,
                pageHeightAtZoom = ::pageHeightAtZoom
            )
            listState.requestScrollToItem(target.index, target.offset)
        }

        fun scrollAroundOneShot(zoomBefore: Float, zoomAfter: Float, focalY: Float) {
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            if (visible.isEmpty()) return
            val metrics = visible.map { ContinuousItemMetric(it.index, it.offset, it.size) }
            val firstMetric = metrics.firstOrNull { it.index == listState.firstVisibleItemIndex } ?: metrics.first()
            val target = computeContinuousScrollTarget(
                firstItem = firstMetric,
                visibleItems = metrics,
                viewportStartOffset = info.viewportStartOffset,
                pageSpacingPx = pageSpacingPx,
                zoomBefore = zoomBefore,
                zoomAfter = zoomAfter,
                viewportWidthPx = viewportPx,
                pageInsetPx = pageInsetPx,
                prevFocalY = focalY,
                currFocalY = focalY,
                linearPageScaling = true,
                pageCount = session.pageCount,
                viewportHeightPx = viewportHPx,
                afterContentPaddingPx = afterContentPaddingPx,
                pageHeightAtZoom = ::pageHeightAtZoom
            )
            listState.requestScrollToItem(target.index, target.offset)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pinchZoomGestures(
                    state = state,
                    panVertical = false,
                    viewportW = viewportPx,
                    viewportH = viewportHPx,
                    baseW = { viewportPx },
                    baseH = { viewportHPx },
                    computePanX = { panBefore, zoomBefore, zoomAfter, prevFx, currFx ->
                        computeContinuousAxisPanX(
                            viewportWidthPx = viewportPx,
                            pageInsetPx = pageInsetPx,
                            panBefore = panBefore,
                            zoomBefore = zoomBefore,
                            zoomAfter = zoomAfter,
                            prevFocalX = prevFx,
                            currFocalX = currFx
                        )
                    },
                    computeMaxPanX = { z ->
                        computeContinuousMaxPanX(viewportPx, pageInsetPx, z)
                    },
                    onContinuousPinch = { _, after, prevFy, currFy ->
                        scrollWithAnchor(after, prevFy, currFy)
                    },
                    onContinuousPinchPause = {
                        activePinchAnchor = null
                    }
                )
                .tapGestures(
                    shouldIgnoreTap = { System.currentTimeMillis() - state.lastPinchEndMs < 260L },
                    onTap = onTap,
                    onDoubleTap = { offset ->
                        if (state.zoom > 1.05f) {
                            state.resetZoom()
                        } else {
                            val before = state.zoom
                            val after = 2.5f
                            val newPanX = computeContinuousAxisPanX(
                                viewportWidthPx = viewportPx,
                                pageInsetPx = pageInsetPx,
                                panBefore = state.panX,
                                zoomBefore = before,
                                zoomAfter = after,
                                prevFocalX = offset.x,
                                currFocalX = offset.x
                            )
                            state.zoom = after
                            state.panX = newPanX
                            scrollAroundOneShot(before, after, offset.y)
                        }
                        state.pulsePageIndicator()
                    }
                )
        ) {
            Box(
                modifier = Modifier
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .width(contentW)
                    .fillMaxHeight()
                    .graphicsLayer { translationX = -state.panX }
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = topPad + 8.dp, bottom = bottomPad + 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        count = session.pageCount,
                        key = { it },
                        contentType = { "pdf_page" }
                    ) { i ->
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            PdfPage(
                                session = session,
                                index = i,
                                width = pageW,
                                rotation = state.rotation,
                                colorMode = state.colorMode,
                                hits = groupedHits[i] ?: emptyList(),
                                activeHit = if (current?.page == i) current else null,
                                onLink = onLink
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun fitSize(viewW: Float, viewH: Float, ratio: Float, zoom: Float): Pair<Float, Float> {
    val baseW = min(viewW, viewH / ratio)
    val w = baseW * zoom
    return Pair(w, w * ratio)
}

internal fun spreadRatioFor(session: ViewerSession, first: Int, perSpread: Int, rotation: Int): Float {
    val r1 = session.ratioOf(first, rotation)
    if (perSpread == 1) return r1
    val r2 = if (first + 1 < session.pageCount) session.ratioOf(first + 1, rotation) else r1
    return max(r1, r2) / 2f
}

/** One page (or one two-page spread) at a time, swiped like a book. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PagedView(
    session: ViewerSession,
    state: ViewerState,
    search: SearchState,
    topPad: Dp,
    bottomPad: Dp,
    twoPage: Boolean,
    onLink: (PageLink) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val perSpread = if (twoPage) 2 else 1
    val spreadCount = (session.pageCount + perSpread - 1) / perSpread
    val lastSpread = max(0, spreadCount - 1)
    val initialSpread = (state.currentPage / perSpread).coerceIn(0, lastSpread)
    val pagerState = rememberPagerState(
        initialPage = initialSpread,
        pageCount = { spreadCount }
    )
    var lastObservedSpread by remember(pagerState) { mutableStateOf(initialSpread) }

    LaunchedEffect(pagerState) {
        snapshotFlow {
            Pair(pagerState.currentPage, pagerState.isScrollInProgress)
        }.collect { (spread, inProgress) ->
            state.scrolling = inProgress
            if (inProgress) state.pulsePageIndicator()
            if (spread != lastObservedSpread) {
                lastObservedSpread = spread
                state.currentPage = spread * perSpread
                state.scrollOffset = 0
                state.resetZoom()
                state.pulsePageIndicator()
            } else {
                state.currentPage = spread * perSpread
            }
        }
    }
    LaunchedEffect(state.jumpTo) {
        val target = state.jumpTo
        if (target != null) {
            val targetSpread = (target / perSpread).coerceIn(0, lastSpread)
            pagerState.scrollToPage(targetSpread)
            state.pulsePageIndicator()
            state.jumpTo = null
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize().clipToBounds()) {
        val viewW = with(density) { maxWidth.toPx() }
        val topPadPx = with(density) { topPad.toPx() }
        val viewH = max(1f, with(density) { (maxHeight - topPad - bottomPad).toPx() })
        val current = search.currentHit
        val groupedHits = search.hitsByPage

        fun currentBaseSize(): Pair<Float, Float> {
            val first = (state.currentPage / perSpread) * perSpread
            val ratio = spreadRatioFor(session, first, perSpread, state.rotation)
            return fitSize(viewW, viewH, ratio, 1f)
        }

        // Clamp restored/rotated transform safely whenever viewport or orientation changes.
        LaunchedEffect(viewW, viewH, state.rotation, state.currentPage) {
            val base = currentBaseSize()
            val clamped = clampZoomAndPanForViewport(
                zoom = state.zoom,
                panX = state.panX,
                panY = state.panY,
                viewW = viewW,
                viewH = viewH,
                baseW = base.first,
                baseH = base.second
            )
            if (clamped.zoom != state.zoom) state.zoom = clamped.zoom
            if (clamped.panX != state.panX) state.panX = clamped.panX
            if (clamped.panY != state.panY) state.panY = clamped.panY
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pinchZoomGestures(
                    state = state,
                    panVertical = true,
                    viewportW = viewW,
                    viewportH = viewH,
                    baseW = { currentBaseSize().first },
                    baseH = { currentBaseSize().second },
                    focalOffsetY = topPadPx
                )
                .tapGestures(
                    shouldIgnoreTap = { System.currentTimeMillis() - state.lastPinchEndMs < 260L },
                    onTap = onTap,
                    onDoubleTap = { offset ->
                        if (state.zoom > 1.05f) {
                            state.resetZoom()
                        } else {
                            val before = state.zoom
                            val after = 2.5f
                            val base = currentBaseSize()
                            val localY = offset.y - topPadPx
                            state.panX = computeAxisZoom(
                                viewportSize = viewW,
                                baseSize = base.first,
                                panBefore = state.panX,
                                zoomBefore = before,
                                zoomAfter = after,
                                prevFocal = offset.x,
                                currFocal = offset.x
                            )
                            state.panY = computeAxisZoom(
                                viewportSize = viewH,
                                baseSize = base.second,
                                panBefore = state.panY,
                                zoomBefore = before,
                                zoomAfter = after,
                                prevFocal = localY,
                                currFocal = localY
                            )
                            state.zoom = after
                        }
                        state.pulsePageIndicator()
                    }
                )
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = state.zoom <= ZOOM_SNAP_EPSILON,
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxSize()
            ) { spread ->
                val first = spread * perSpread
                val ratio = spreadRatioFor(session, first, perSpread, state.rotation)
                val isCurrentSpread = spread == pagerState.currentPage
                val spreadZoom = if (isCurrentSpread) state.zoom else 1f
                val spreadPanX = if (isCurrentSpread) state.panX else 0f
                val spreadPanY = if (isCurrentSpread) state.panY else 0f
                val sized = fitSize(viewW, viewH, ratio, spreadZoom)
                val wPx = sized.first
                val hPx = sized.second
                val wDp = with(density) { wPx.toDp() }
                val hDp = with(density) { hPx.toDp() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topPad, bottom = bottomPad)
                        .clipToBounds()
                ) {
                    Box(
                        modifier = Modifier
                            .wrapContentSize(Alignment.TopStart, unbounded = true)
                            .size(wDp, hDp)
                            .offset {
                                val x = computeAxisOrigin(viewW, wPx, spreadPanX)
                                val y = computeAxisOrigin(viewH, hPx, spreadPanY)
                                IntOffset(x.roundToInt(), y.roundToInt())
                            }
                    ) {
                        Row {
                            for (k in 0 until perSpread) {
                                val pageIndex = first + k
                                if (pageIndex < session.pageCount) {
                                    PdfPage(
                                        session = session,
                                        index = pageIndex,
                                        width = wDp / perSpread,
                                        rotation = state.rotation,
                                        colorMode = state.colorMode,
                                        hits = groupedHits[pageIndex] ?: emptyList(),
                                        activeHit = if (current?.page == pageIndex) current else null,
                                        onLink = onLink
                                    )
                                } else {
                                    Spacer(modifier = Modifier.width(wDp / perSpread))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun transitionFor(style: String?, forward: Boolean, ms: Int): ContentTransform {
    if (style == null) {
        return fadeIn(tween<Float>(120)) togetherWith fadeOut(tween<Float>(120))
    }
    val slides = style == "Push" || style == "Cover" || style == "Uncover" || style == "Fly" ||
        style == "Wipe" || style == "Split" || style == "Blinds" || style == "Box" || style == "R"
    if (slides) {
        val enter = slideInHorizontally(tween<IntOffset>(ms)) { w -> if (forward) w else -w } + fadeIn(tween<Float>(ms))
        val exit = slideOutHorizontally(tween<IntOffset>(ms)) { w -> if (forward) -w else w } + fadeOut(tween<Float>(ms))
        return enter togetherWith exit
    }
    return fadeIn(tween<Float>(ms)) togetherWith fadeOut(tween<Float>(ms))
}

/** Full-screen slide show that plays the transitions and timings stored in the PDF. */
@Composable
fun PresentationView(
    session: ViewerSession,
    state: ViewerState,
    modifier: Modifier = Modifier
) {
    var transitions by remember { mutableStateOf<Map<Int, PageTransition>>(emptyMap()) }
    LaunchedEffect(session) { transitions = session.loadTransitions() }
    val lastIndex = max(0, session.pageCount - 1)
    val page = state.currentPage.coerceIn(0, lastIndex)
    val currentTransition = transitions[page]

    LaunchedEffect(page, currentTransition) {
        val wait = currentTransition?.autoAdvanceSec
        if (wait != null && wait > 0f && page < lastIndex) {
            delay((wait * 1000f).toLong())
            state.currentPage = page + 1
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(page, lastIndex) {
                detectTapGestures(onTap = { offset ->
                    if (offset.x < size.width / 3f) {
                        if (page > 0) state.currentPage = page - 1
                    } else {
                        if (page < lastIndex) state.currentPage = page + 1
                    }
                })
            }
    ) {
        val viewW = maxWidth.value
        val viewH = maxHeight.value
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val t = transitions[targetState]
                val ms = (((t?.durationSec ?: 0.5f) * 1000f).toInt()).coerceIn(100, 2500)
                transitionFor(t?.style, targetState >= initialState, ms)
            },
            label = "presentation"
        ) { p ->
            val ratio = session.ratioOf(p, state.rotation)
            val pageWidth = min(viewW, viewH / ratio)
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                PdfPage(
                    session = session,
                    index = p,
                    width = pageWidth.dp,
                    rotation = state.rotation,
                    colorMode = state.colorMode,
                    hits = emptyList(),
                    activeHit = null,
                    onLink = { }
                )
            }
        }
    }
}
