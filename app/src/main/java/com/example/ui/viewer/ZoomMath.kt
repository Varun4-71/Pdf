package com.example.ui.viewer

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal const val MIN_ZOOM = 1f
internal const val MAX_ZOOM = 4f
internal const val ZOOM_SNAP_EPSILON = 1.01f

/** Platform-independent snapshot of a single touch pointer across consecutive frames. */
internal data class PointerSample(
    val id: Long,
    val prevX: Float,
    val prevY: Float,
    val currX: Float,
    val currY: Float,
    val prevPressed: Boolean,
    val currPressed: Boolean
)

/** Consistent centroid and scale delta computed from the exact same set of active pointers. */
internal data class PinchFrame(
    val prevCentroidX: Float,
    val prevCentroidY: Float,
    val currCentroidX: Float,
    val currCentroidY: Float,
    val zoomChange: Float,
    val pointerCount: Int
)

/** Layout snapshot of one visible item in a continuous vertical list. */
internal data class ContinuousItemMetric(
    val index: Int,
    val offset: Int,
    val size: Int
)

/** Target scroll anchor for LazyListState. */
internal data class ScrollTarget(
    val index: Int,
    val offset: Int
)

/**
 * Anchors a continuous-mode pinch gesture to one exact document coordinate captured at the start
 * of the pinch so rapid multi-event frames never drift while Compose waits to re-measure items.
 */
internal data class ContinuousPinchAnchor(
    val itemIndex: Int,
    val localFraction: Float
)

/** Clamped viewport-safe zoom and pan values. */
internal data class ClampedTransform(
    val zoom: Float,
    val panX: Float,
    val panY: Float
)

/**
 * Computes centroid positions and scale change exclusively from pointers that remained pressed
 * between the previous and current event. This prevents jumps during 1<->2 finger transitions.
 */
internal fun computePinchFrame(samples: List<PointerSample>): PinchFrame? {
    var count = 0
    var sumPrevX = 0f
    var sumPrevY = 0f
    var sumCurrX = 0f
    var sumCurrY = 0f

    for (s in samples) {
        if (s.prevPressed && s.currPressed &&
            s.prevX.isFinite() && s.prevY.isFinite() &&
            s.currX.isFinite() && s.currY.isFinite()
        ) {
            sumPrevX += s.prevX
            sumPrevY += s.prevY
            sumCurrX += s.currX
            sumCurrY += s.currY
            count++
        }
    }
    if (count == 0) return null

    val prevCx = sumPrevX / count
    val prevCy = sumPrevY / count
    val currCx = sumCurrX / count
    val currCy = sumCurrY / count

    if (count < 2) {
        return PinchFrame(prevCx, prevCy, currCx, currCy, 1f, count)
    }

    var sumPrevDist = 0f
    var sumCurrDist = 0f
    for (s in samples) {
        if (s.prevPressed && s.currPressed &&
            s.prevX.isFinite() && s.prevY.isFinite() &&
            s.currX.isFinite() && s.currY.isFinite()
        ) {
            sumPrevDist += hypot(s.prevX - prevCx, s.prevY - prevCy)
            sumCurrDist += hypot(s.currX - currCx, s.currY - currCy)
        }
    }
    val zoomChange = if (sumPrevDist > 1e-2f) {
        (sumCurrDist / sumPrevDist).let { if (it.isFinite() && it > 0f) it else 1f }
    } else {
        1f
    }
    return PinchFrame(prevCx, prevCy, currCx, currCy, zoomChange, count)
}

/**
 * Computes the rendered top/left origin of a single axis when content may either be centered
 * inside the viewport (contentSize <= viewportSize) or panned (contentSize > viewportSize).
 */
internal fun computeAxisOrigin(viewportSize: Float, contentSize: Float, pan: Float): Float {
    val safeViewport = max(0f, viewportSize)
    val safePan = if (pan.isFinite()) pan else 0f
    return if (contentSize <= safeViewport) {
        (safeViewport - contentSize) / 2f
    } else {
        -safePan.coerceIn(0f, contentSize - safeViewport)
    }
}

/**
 * Computes the new positive pan offset along one axis so that the document coordinate beneath
 * [prevFocal] before scaling stays beneath [currFocal] after scaling from [zoomBefore] to
 * [zoomAfter]. Handles centered-to-overflowing transitions without jumping.
 */
internal fun computeAxisZoom(
    viewportSize: Float,
    baseSize: Float,
    panBefore: Float,
    zoomBefore: Float,
    zoomAfter: Float,
    prevFocal: Float,
    currFocal: Float
): Float {
    val safeViewport = max(0f, viewportSize)
    val safeBase = max(0f, baseSize)
    val safeBefore = if (zoomBefore.isFinite()) zoomBefore.coerceIn(MIN_ZOOM, MAX_ZOOM) else MIN_ZOOM
    val safeAfter = if (zoomAfter.isFinite()) zoomAfter.coerceIn(MIN_ZOOM, MAX_ZOOM) else MIN_ZOOM
    val sizeBefore = safeBase * safeBefore
    val sizeAfter = safeBase * safeAfter
    if (sizeAfter <= safeViewport || safeBase <= 0f) return 0f

    val originBefore = computeAxisOrigin(safeViewport, sizeBefore, panBefore)
    if (!prevFocal.isFinite() || !currFocal.isFinite()) {
        val safePan = if (panBefore.isFinite()) panBefore else 0f
        return safePan.coerceIn(0f, sizeAfter - safeViewport)
    }
    val factor = safeAfter / safeBefore
    val docOffset = prevFocal - originBefore
    val originAfter = currFocal - docOffset * factor
    val maxPanAfter = sizeAfter - safeViewport
    return (-originAfter).coerceIn(0f, maxPanAfter)
}

/**
 * Linear page width in continuous mode: `(viewportWidthPx - pageInsetPx) * zoom`.
 * Scaling the page width (rather than the outer inset-padded container) guarantees exact linear
 * scaling on both X and Y axes with zero edge drift from fixed horizontal margins.
 */
internal fun computeContinuousPageWidth(
    viewportWidthPx: Float,
    pageInsetPx: Float,
    zoom: Float
): Float {
    val safeViewport = max(1f, viewportWidthPx)
    val safeInset = pageInsetPx.coerceIn(0f, safeViewport - 1f)
    val safeZoom = if (zoom.isFinite()) zoom.coerceIn(MIN_ZOOM, MAX_ZOOM) else MIN_ZOOM
    return max(1f, (safeViewport - safeInset) * safeZoom)
}

/**
 * Maximum horizontal pan offset in continuous mode when content width is
 * `computeContinuousPageWidth(...) + pageInsetPx`.
 */
internal fun computeContinuousMaxPanX(
    viewportWidthPx: Float,
    pageInsetPx: Float,
    zoom: Float
): Float {
    val safeViewport = max(1f, viewportWidthPx)
    val safeInset = pageInsetPx.coerceIn(0f, safeViewport - 1f)
    val pageWidth = computeContinuousPageWidth(safeViewport, safeInset, zoom)
    return max(0f, pageWidth + safeInset - safeViewport)
}

/**
 * Horizontal pan update for continuous mode where each page has width `(viewportW - inset) * zoom`
 * centered inside a container of width `pageWidth + inset`. Keeps the exact page coordinate beneath
 * [prevFocalX] pinned under [currFocalX] across all edges and corners.
 */
internal fun computeContinuousAxisPanX(
    viewportWidthPx: Float,
    pageInsetPx: Float,
    panBefore: Float,
    zoomBefore: Float,
    zoomAfter: Float,
    prevFocalX: Float,
    currFocalX: Float
): Float {
    val safeViewport = max(1f, viewportWidthPx)
    val safeInset = pageInsetPx.coerceIn(0f, safeViewport - 1f)
    val safeBefore = if (zoomBefore.isFinite()) zoomBefore.coerceIn(MIN_ZOOM, MAX_ZOOM) else MIN_ZOOM
    val safeAfter = if (zoomAfter.isFinite()) zoomAfter.coerceIn(MIN_ZOOM, MAX_ZOOM) else MIN_ZOOM
    val maxPanAfter = computeContinuousMaxPanX(safeViewport, safeInset, safeAfter)
    if (maxPanAfter <= 0f) return 0f

    val safePanBefore = if (panBefore.isFinite()) panBefore else 0f
    if (!prevFocalX.isFinite() || !currFocalX.isFinite()) {
        return safePanBefore.coerceIn(0f, maxPanAfter)
    }

    val halfInset = safeInset / 2f
    val maxPanBefore = computeContinuousMaxPanX(safeViewport, safeInset, safeBefore)
    val originPageBefore = -safePanBefore.coerceIn(0f, maxPanBefore) + halfInset
    val docX = prevFocalX - originPageBefore
    val factor = safeAfter / safeBefore
    val originPageAfter = currFocalX - docX * factor
    return (halfInset - originPageAfter).coerceIn(0f, maxPanAfter)
}

/**
 * Captures which page and normalized vertical fraction sit beneath [focalY].
 */
internal fun captureContinuousPinchAnchor(
    visibleItems: List<ContinuousItemMetric>,
    viewportStartOffset: Int,
    focalY: Float
): ContinuousPinchAnchor? {
    if (visibleItems.isEmpty() || !focalY.isFinite()) return null
    val beforeContentPadding = -viewportStartOffset
    val anchor = visibleItems.firstOrNull { item ->
        val top = item.offset + beforeContentPadding
        focalY >= top && focalY <= top + item.size
    } ?: visibleItems.minByOrNull { item ->
        val top = item.offset + beforeContentPadding
        abs(focalY - (top + item.size / 2f))
    } ?: return null

    val anchorScreenY = anchor.offset + beforeContentPadding
    val size = anchor.size.coerceAtLeast(1)
    val fraction = ((focalY - anchorScreenY) / size.toFloat()).coerceIn(0f, 1f)
    return ContinuousPinchAnchor(anchor.index, fraction)
}

/**
 * Computes the exact LazyColumn `(index, offset)` placement so that [anchor] sits directly beneath
 * [currFocalY] at [zoomAfter], walking backward using exact per-page heights for mixed-size /
 * mixed-orientation PDFs and clamping cleanly against the end of the last page.
 */
internal fun computeContinuousAnchorTarget(
    anchor: ContinuousPinchAnchor,
    currFocalY: Float,
    zoomAfter: Float,
    viewportStartOffset: Int,
    viewportHeightPx: Float,
    afterContentPaddingPx: Float,
    pageSpacingPx: Float,
    pageCount: Int,
    pageHeightAtZoom: (index: Int, zoom: Float) -> Float
): ScrollTarget {
    if (pageCount <= 0) return ScrollTarget(0, 0)
    val safeIndex = anchor.itemIndex.coerceIn(0, pageCount - 1)
    if (!currFocalY.isFinite()) return ScrollTarget(safeIndex, 0)

    val beforeContentPadding = -viewportStartOffset.toFloat()
    val safeZoom = if (zoomAfter.isFinite()) zoomAfter.coerceIn(MIN_ZOOM, MAX_ZOOM) else MIN_ZOOM
    val anchorHeight = max(1f, pageHeightAtZoom(safeIndex, safeZoom))
    val localOffset = anchor.localFraction.coerceIn(0f, 1f) * anchorHeight
    val desiredAnchorScreenY = currFocalY - localOffset
    val rawOffsetInAnchor = beforeContentPadding - desiredAnchorScreenY

    val rawTarget = if (rawOffsetInAnchor >= 0f) {
        ScrollTarget(safeIndex, rawOffsetInAnchor.roundToInt())
    } else if (safeIndex == 0) {
        ScrollTarget(0, 0)
    } else {
        // Walk backward using the actual height of each preceding page.
        var remaining = -rawOffsetInAnchor
        var idx = safeIndex
        var resolvedOffset = 0
        while (idx > 0 && remaining > 0f) {
            val prevIdx = idx - 1
            val prevStep = max(1f, pageHeightAtZoom(prevIdx, safeZoom)) + pageSpacingPx
            if (remaining <= prevStep) {
                idx = prevIdx
                resolvedOffset = (prevStep - remaining).roundToInt().coerceAtLeast(0)
                remaining = 0f
            } else {
                remaining -= prevStep
                idx = prevIdx
            }
        }
        if (remaining > 0f) ScrollTarget(0, 0) else ScrollTarget(idx, resolvedOffset)
    }

    // Clamp against the bottom of the final page so zooming near the end cannot overshoot.
    return if (viewportHeightPx > 0f) {
        clampContinuousScrollBottom(
            target = rawTarget,
            zoom = safeZoom,
            beforeContentPaddingPx = beforeContentPadding,
            afterContentPaddingPx = max(0f, afterContentPaddingPx),
            viewportHeightPx = viewportHeightPx,
            pageSpacingPx = pageSpacingPx,
            pageCount = pageCount,
            pageHeightAtZoom = pageHeightAtZoom
        )
    } else {
        rawTarget
    }
}

private fun clampContinuousScrollBottom(
    target: ScrollTarget,
    zoom: Float,
    beforeContentPaddingPx: Float,
    afterContentPaddingPx: Float,
    viewportHeightPx: Float,
    pageSpacingPx: Float,
    pageCount: Int,
    pageHeightAtZoom: (index: Int, zoom: Float) -> Float
): ScrollTarget {
    val visibleContentHeight = max(0f, viewportHeightPx - beforeContentPaddingPx)
    if (visibleContentHeight <= 0f) return target

    // Distance from target.offset inside target.index to the end of the final page + bottom padding.
    var remainingHeight = afterContentPaddingPx - target.offset.toFloat()
    var i = target.index
    while (i < pageCount) {
        remainingHeight += max(1f, pageHeightAtZoom(i, zoom))
        if (i < pageCount - 1) remainingHeight += pageSpacingPx
        if (remainingHeight >= visibleContentHeight) {
            return target
        }
        i++
    }

    // Target would leave blank space past the end of the document; walk back from the bottom.
    var needed = visibleContentHeight - afterContentPaddingPx
    if (needed <= 0f) return ScrollTarget(pageCount - 1, max(0, pageHeightAtZoom(pageCount - 1, zoom).roundToInt()))
    var idx = pageCount - 1
    while (idx >= 0) {
        val h = max(1f, pageHeightAtZoom(idx, zoom))
        if (h >= needed) {
            val offset = (h - needed).roundToInt().coerceAtLeast(0)
            return ScrollTarget(idx, offset)
        }
        needed -= h
        if (idx > 0) {
            if (needed <= pageSpacingPx) {
                return ScrollTarget(idx, 0)
            }
            needed -= pageSpacingPx
        }
        idx--
    }
    return ScrollTarget(0, 0)
}

/**
 * Computes the new LazyColumn scroll anchor so the document point beneath [prevFocalY] remains
 * beneath [currFocalY] when continuous page widths scale from [zoomBefore] to [zoomAfter].
 *
 * When [pageHeightAtZoom] and [pageCount] are supplied, backward walking and bottom clamping use
 * exact per-page heights (handling mixed portrait/landscape PDFs with zero drift).
 *
 * [viewportStartOffset] is Compose's `LazyListLayoutInfo.viewportStartOffset` (`-beforeContentPadding`).
 */
internal fun computeContinuousScrollTarget(
    firstItem: ContinuousItemMetric,
    visibleItems: List<ContinuousItemMetric>,
    viewportStartOffset: Int,
    pageSpacingPx: Float,
    zoomBefore: Float,
    zoomAfter: Float,
    viewportWidthPx: Float,
    pageInsetPx: Float,
    prevFocalY: Float,
    currFocalY: Float,
    linearPageScaling: Boolean = false,
    pageCount: Int = 0,
    viewportHeightPx: Float = 0f,
    afterContentPaddingPx: Float = 0f,
    pageHeightAtZoom: ((index: Int, zoom: Float) -> Float)? = null
): ScrollTarget {
    if (!prevFocalY.isFinite() || !currFocalY.isFinite()) {
        return ScrollTarget(firstItem.index, (-firstItem.offset).coerceAtLeast(0))
    }

    val beforeContentPadding = -viewportStartOffset
    val safeBefore = if (zoomBefore.isFinite()) zoomBefore.coerceIn(MIN_ZOOM, MAX_ZOOM) else MIN_ZOOM
    val safeAfter = if (zoomAfter.isFinite()) zoomAfter.coerceIn(MIN_ZOOM, MAX_ZOOM) else MIN_ZOOM

    val pageFactor = if (linearPageScaling) {
        safeAfter / safeBefore
    } else {
        val pageWidthBefore = max(1f, viewportWidthPx * safeBefore - pageInsetPx)
        val pageWidthAfter = max(1f, viewportWidthPx * safeAfter - pageInsetPx)
        pageWidthAfter / pageWidthBefore
    }

    val anchor = visibleItems.firstOrNull { item ->
        val top = item.offset + beforeContentPadding
        prevFocalY >= top && prevFocalY <= top + item.size
    } ?: visibleItems.minByOrNull { item ->
        val top = item.offset + beforeContentPadding
        val center = top + item.size / 2f
        abs(prevFocalY - center)
    } ?: firstItem

    if (pageHeightAtZoom != null && pageCount > 0) {
        val anchorScreenY = anchor.offset + beforeContentPadding
        val localFrac = ((prevFocalY - anchorScreenY) / anchor.size.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        return computeContinuousAnchorTarget(
            anchor = ContinuousPinchAnchor(anchor.index, localFrac),
            currFocalY = currFocalY,
            zoomAfter = safeAfter,
            viewportStartOffset = viewportStartOffset,
            viewportHeightPx = viewportHeightPx,
            afterContentPaddingPx = afterContentPaddingPx,
            pageSpacingPx = pageSpacingPx,
            pageCount = pageCount,
            pageHeightAtZoom = pageHeightAtZoom
        )
    }

    val anchorScreenY = anchor.offset + beforeContentPadding
    val localInAnchorBefore = prevFocalY - anchorScreenY
    val gapCount = (anchor.index - firstItem.index).coerceAtLeast(0)
    val spacingTotal = gapCount * pageSpacingPx
    val distFromFirstToAnchorBefore = (anchor.offset - firstItem.offset).toFloat()
    val purePagesBefore = (distFromFirstToAnchorBefore - spacingTotal).coerceAtLeast(0f)
    val anchorOffsetFromFirstAfter = purePagesBefore * pageFactor + spacingTotal
    val focalOffsetFromFirstAfter = anchorOffsetFromFirstAfter + localInAnchorBefore * pageFactor
    val desiredFirstScreenYAfter = currFocalY - focalOffsetFromFirstAfter
    val targetFirstScrollOffset = (beforeContentPadding - desiredFirstScreenYAfter).roundToInt()

    if (targetFirstScrollOffset >= 0) {
        return ScrollTarget(firstItem.index, targetFirstScrollOffset)
    }
    if (firstItem.index == 0) {
        return ScrollTarget(0, 0)
    }

    // Fallback when exact per-page heights are not supplied.
    val approxItemStep = (anchor.size * pageFactor + pageSpacingPx).coerceAtLeast(1f)
    val pagesBack = ceil((-targetFirstScrollOffset) / approxItemStep).toInt()
        .coerceIn(1, firstItem.index)
    val newIndex = firstItem.index - pagesBack
    val newOffset = (pagesBack * approxItemStep + targetFirstScrollOffset).roundToInt().coerceAtLeast(0)
    return ScrollTarget(newIndex, newOffset)
}

/** Zoom factor that makes a page/spread of aspect [ratio] (height/width) fill viewport width. */
internal fun computeFitToWidthZoom(viewW: Float, viewH: Float, ratio: Float): Float {
    if (!viewW.isFinite() || !viewH.isFinite() || !ratio.isFinite()) return MIN_ZOOM
    if (viewW <= 0f || viewH <= 0f || ratio <= 0f) return MIN_ZOOM
    val fitPageW = min(viewW, viewH / ratio)
    if (fitPageW <= 0f) return MIN_ZOOM
    return (viewW / fitPageW).coerceIn(MIN_ZOOM, MAX_ZOOM)
}

/** Zoom factor that fits the entire page/spread inside the viewport. */
internal fun computeFitToPageZoom(): Float = MIN_ZOOM

/** Sanitizes restored zoom/pan values so they are always finite and within viewport bounds. */
internal fun clampZoomAndPanForViewport(
    zoom: Float,
    panX: Float,
    panY: Float,
    viewW: Float,
    viewH: Float,
    baseW: Float,
    baseH: Float
): ClampedTransform {
    val safeZoom = if (zoom.isFinite()) zoom.coerceIn(MIN_ZOOM, MAX_ZOOM) else MIN_ZOOM
    val maxPanX = max(0f, baseW * safeZoom - max(0f, viewW))
    val maxPanY = max(0f, baseH * safeZoom - max(0f, viewH))
    val safePanX = if (panX.isFinite()) panX.coerceIn(0f, maxPanX) else 0f
    val safePanY = if (panY.isFinite()) panY.coerceIn(0f, maxPanY) else 0f
    return ClampedTransform(safeZoom, safePanX, safePanY)
}
