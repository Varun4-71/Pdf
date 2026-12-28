package com.example.ui.viewer

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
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
    return if (contentSize <= safeViewport) {
        (safeViewport - contentSize) / 2f
    } else {
        -pan.coerceIn(0f, contentSize - safeViewport)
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
    val safeBefore = zoomBefore.coerceIn(MIN_ZOOM, MAX_ZOOM)
    val safeAfter = zoomAfter.coerceIn(MIN_ZOOM, MAX_ZOOM)
    val sizeBefore = safeBase * safeBefore
    val sizeAfter = safeBase * safeAfter
    if (sizeAfter <= safeViewport || safeBase <= 0f) return 0f

    val originBefore = computeAxisOrigin(safeViewport, sizeBefore, panBefore)
    if (!prevFocal.isFinite() || !currFocal.isFinite()) {
        return panBefore.coerceIn(0f, sizeAfter - safeViewport)
    }
    val factor = safeAfter / safeBefore
    val docOffset = prevFocal - originBefore
    val originAfter = currFocal - docOffset * factor
    val maxPanAfter = sizeAfter - safeViewport
    return (-originAfter).coerceIn(0f, maxPanAfter)
}

/**
 * Computes the new LazyColumn scroll anchor so the document point beneath [prevFocalY] remains
 * beneath [currFocalY] when continuous page widths scale from [zoomBefore] to [zoomAfter].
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
    currFocalY: Float
): ScrollTarget {
    if (!prevFocalY.isFinite() || !currFocalY.isFinite()) {
        return ScrollTarget(firstItem.index, (-firstItem.offset).coerceAtLeast(0))
    }

    val beforeContentPadding = -viewportStartOffset
    val safeBefore = zoomBefore.coerceIn(MIN_ZOOM, MAX_ZOOM)
    val safeAfter = zoomAfter.coerceIn(MIN_ZOOM, MAX_ZOOM)
    val pageWidthBefore = max(1f, viewportWidthPx * safeBefore - pageInsetPx)
    val pageWidthAfter = max(1f, viewportWidthPx * safeAfter - pageInsetPx)
    val pageFactor = pageWidthAfter / pageWidthBefore

    val anchor = visibleItems.firstOrNull { item ->
        val top = item.offset + beforeContentPadding
        prevFocalY >= top && prevFocalY <= top + item.size
    } ?: visibleItems.minByOrNull { item ->
        val top = item.offset + beforeContentPadding
        val center = top + item.size / 2f
        kotlin.math.abs(prevFocalY - center)
    } ?: firstItem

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

    // Walk backward to keep scrollOffset non-negative when zooming out near the top of an item.
    val approxItemStep = (anchor.size * pageFactor + pageSpacingPx).coerceAtLeast(1f)
    val pagesBack = ceil((-targetFirstScrollOffset) / approxItemStep).toInt()
        .coerceIn(1, firstItem.index)
    val newIndex = firstItem.index - pagesBack
    val newOffset = (pagesBack * approxItemStep + targetFirstScrollOffset).roundToInt().coerceAtLeast(0)
    return ScrollTarget(newIndex, newOffset)
}
