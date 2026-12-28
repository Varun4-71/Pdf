package com.example

import com.example.ui.viewer.ContinuousItemMetric
import com.example.ui.viewer.MAX_ZOOM
import com.example.ui.viewer.MIN_ZOOM
import com.example.ui.viewer.PointerSample
import com.example.ui.viewer.ViewerState
import com.example.ui.viewer.computeAxisOrigin
import com.example.ui.viewer.computeAxisZoom
import com.example.ui.viewer.computeContinuousScrollTarget
import com.example.ui.viewer.computePinchFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomMathTest {

    private fun screenPosOfDocPoint(
        viewportSize: Float,
        baseSize: Float,
        zoom: Float,
        pan: Float,
        normalizedDocPoint: Float
    ): Float {
        val contentSize = baseSize * zoom
        val origin = computeAxisOrigin(viewportSize, contentSize, pan)
        return origin + normalizedDocPoint * contentSize
    }

    @Test
    fun pinchFrame_computesExactMidpointAndScaleChange() {
        val samples = listOf(
            PointerSample(id = 1L, prevX = 100f, prevY = 200f, currX = 50f, currY = 150f, prevPressed = true, currPressed = true),
            PointerSample(id = 2L, prevX = 300f, prevY = 200f, currX = 450f, currY = 150f, prevPressed = true, currPressed = true)
        )
        val frame = computePinchFrame(samples)
        assertNotNull(frame)
        assertEquals(2, frame!!.pointerCount)
        assertEquals(200f, frame.prevCentroidX, 0.001f)
        assertEquals(200f, frame.prevCentroidY, 0.001f)
        assertEquals(250f, frame.currCentroidX, 0.001f)
        assertEquals(150f, frame.currCentroidY, 0.001f)
        // Previous span = 200, new span = 400 => 2x zoom change
        assertEquals(2.0f, frame.zoomChange, 0.001f)
    }

    @Test
    fun pinchFrame_fingerTransitionsDoNotSpikeOrJump() {
        // 1 -> 2 finger landing: second pointer has prevPressed = false
        val landing = listOf(
            PointerSample(id = 1L, prevX = 100f, prevY = 200f, currX = 105f, currY = 200f, prevPressed = true, currPressed = true),
            PointerSample(id = 2L, prevX = 500f, prevY = 600f, currX = 500f, currY = 600f, prevPressed = false, currPressed = true)
        )
        val landingFrame = computePinchFrame(landing)!!
        assertEquals(1, landingFrame.pointerCount)
        assertEquals(1.0f, landingFrame.zoomChange, 0.001f)
        assertEquals(5f, landingFrame.currCentroidX - landingFrame.prevCentroidX, 0.001f)

        // 2 -> 1 finger lift: second pointer has currPressed = false
        val lifting = listOf(
            PointerSample(id = 1L, prevX = 200f, prevY = 300f, currX = 210f, currY = 308f, prevPressed = true, currPressed = true),
            PointerSample(id = 2L, prevX = 600f, prevY = 700f, currX = 610f, currY = 710f, prevPressed = true, currPressed = false)
        )
        val liftFrame = computePinchFrame(lifting)!!
        assertEquals(1, liftFrame.pointerCount)
        assertEquals(1.0f, liftFrame.zoomChange, 0.001f)
        assertEquals(10f, liftFrame.currCentroidX - liftFrame.prevCentroidX, 0.001f)
        assertEquals(8f, liftFrame.currCentroidY - liftFrame.prevCentroidY, 0.001f)

        // No persistent pointers => null
        assertNull(
            computePinchFrame(
                listOf(PointerSample(1L, 0f, 0f, 10f, 10f, prevPressed = false, currPressed = true))
            )
        )
    }

    @Test
    fun axisZoom_preservesDocumentPointAtVariousScreenPositions() {
        val viewport = 1000f
        val base = 1000f
        val focalPositions = listOf(150f, 320f, 500f, 730f, 880f)

        for (focal in focalPositions) {
            val docBefore = focal / (base * 1f)
            val panAfter = computeAxisZoom(
                viewportSize = viewport,
                baseSize = base,
                panBefore = 0f,
                zoomBefore = 1f,
                zoomAfter = 2.4f,
                prevFocal = focal,
                currFocal = focal
            )
            val screenAfter = screenPosOfDocPoint(viewport, base, 2.4f, panAfter, docBefore)
            assertEquals("Focal point $focal shifted after zoom", focal, screenAfter, 0.01f)
        }
    }

    @Test
    fun axisZoom_handlesSimultaneousScalingAndCentroidMovement() {
        val viewport = 1080f
        val base = 1080f
        val zoomBefore = 1.5f
        val zoomAfter = 2.75f
        val panBefore = 200f
        val prevFocal = 420f
        val currFocal = 495f // fingers drifted right 75px while spreading

        val originBefore = computeAxisOrigin(viewport, base * zoomBefore, panBefore)
        val normalizedDoc = (prevFocal - originBefore) / (base * zoomBefore)

        val panAfter = computeAxisZoom(viewport, base, panBefore, zoomBefore, zoomAfter, prevFocal, currFocal)
        val screenAfter = screenPosOfDocPoint(viewport, base, zoomAfter, panAfter, normalizedDoc)
        assertEquals(currFocal, screenAfter, 0.01f)
    }

    @Test
    fun axisZoom_handlesCenteredLetterboxToOverflowTransitionWithoutJump() {
        // Portrait page centered in taller viewport (baseH = 1400, viewH = 1800 => 200px margin top & bottom)
        val viewportH = 1800f
        val baseH = 1400f
        val topPadPx = 220f
        // Touch near the lower part of the page in outer screen coordinates, then convert to inner viewport space
        val rawScreenFocalY = 1620f
        val localFocalY = rawScreenFocalY - topPadPx // 1400 in inner viewport
        val originBefore = computeAxisOrigin(viewportH, baseH * 1f, 0f) // 200
        assertEquals(200f, originBefore, 0.001f)
        val normalizedDoc = (localFocalY - originBefore) / baseH // (1400 - 200) / 1400 = 0.85714

        // Step across threshold: 1.0 -> 1.25 (still centered: 1750 <= 1800)
        val pan125 = computeAxisZoom(viewportH, baseH, 0f, 1.0f, 1.25f, localFocalY, localFocalY)
        assertEquals(0f, pan125, 0.001f)

        // Step further: 1.0 -> 2.0 (now overflowing: 2800 > 1800)
        val pan200 = computeAxisZoom(viewportH, baseH, 0f, 1.0f, 2.0f, localFocalY, localFocalY)
        val screenAfter = screenPosOfDocPoint(viewportH, baseH, 2.0f, pan200, normalizedDoc)
        assertEquals(localFocalY, screenAfter, 0.01f)
    }

    @Test
    fun axisZoom_respectsMinMaxZoomAndAllowsCentroidPanAtBoundary() {
        val viewport = 1000f
        val base = 1000f

        // Trying to zoom below MIN_ZOOM clamps cleanly with pan = 0
        val atMin = computeAxisZoom(viewport, base, panBefore = 120f, zoomBefore = 1.2f, zoomAfter = 0.4f, prevFocal = 500f, currFocal = 480f)
        assertEquals(0f, atMin, 0.001f)

        // At MAX_ZOOM, trying to zoom in further keeps scale at MAX_ZOOM and still pans with centroid movement
        val panAtMax = computeAxisZoom(
            viewportSize = viewport,
            baseSize = base,
            panBefore = 1000f,
            zoomBefore = MAX_ZOOM,
            zoomAfter = MAX_ZOOM * 1.5f,
            prevFocal = 500f,
            currFocal = 560f // moved right +60 => pan decreases by 60
        )
        assertEquals(940f, panAtMax, 0.01f)

        // Clamped within [0, base * MAX_ZOOM - viewport]
        val clampedHigh = computeAxisZoom(viewport, base, panBefore = 2950f, zoomBefore = MAX_ZOOM, zoomAfter = MAX_ZOOM, prevFocal = 500f, currFocal = 200f)
        assertEquals(viewport * (MAX_ZOOM - MIN_ZOOM), clampedHigh, 0.001f)

        val clampedLow = computeAxisZoom(viewport, base, panBefore = 20f, zoomBefore = MAX_ZOOM, zoomAfter = MAX_ZOOM, prevFocal = 500f, currFocal = 900f)
        assertEquals(0f, clampedLow, 0.001f)
    }

    @Test
    fun axisZoom_rotatedAndTwoPageSpreadPreserveFocalPoint() {
        // Landscape spread (wide page): viewW=1080, viewH=1600, ratio=0.7 => baseW=1080, baseH=756 (centered vertically)
        val viewW = 1080f
        val viewH = 1600f
        val baseW = 1080f
        val baseH = 756f
        val focalX = 810f
        val focalY = 650f // inside centered page [422..1178]

        val originX0 = computeAxisOrigin(viewW, baseW, 0f)
        val originY0 = computeAxisOrigin(viewH, baseH, 0f)
        val docX = (focalX - originX0) / baseW
        val docY = (focalY - originY0) / baseH

        val panX = computeAxisZoom(viewW, baseW, 0f, 1f, 3.0f, focalX, focalX)
        val panY = computeAxisZoom(viewH, baseH, 0f, 1f, 3.0f, focalY, focalY)

        assertEquals(focalX, screenPosOfDocPoint(viewW, baseW, 3.0f, panX, docX), 0.01f)
        assertEquals(focalY, screenPosOfDocPoint(viewH, baseH, 3.0f, panY, docY), 0.01f)
    }

    @Test
    fun continuousScroll_preservesFocalPointOnSingleAndAcrossPageBoundary() {
        // Page 0 at top with beforeContentPadding = 200 (viewportStartOffset = -200)
        val page0 = ContinuousItemMetric(index = 0, offset = 0, size = 1400)
        val t0 = computeContinuousScrollTarget(
            firstItem = page0,
            visibleItems = listOf(page0),
            viewportStartOffset = -200,
            pageSpacingPx = 20f,
            zoomBefore = 1f,
            zoomAfter = 2f,
            viewportWidthPx = 1000f,
            pageInsetPx = 0f,
            prevFocalY = 900f, // 700px into page 0 (screen top = 200)
            currFocalY = 900f
        )
        assertEquals(0, t0.index)
        assertEquals(700, t0.offset)

        // Across page boundary: first item = page 2 (offset = -300), anchor = page 3 (offset = 1120) with 20px gap
        val p2 = ContinuousItemMetric(index = 2, offset = -300, size = 1400)
        val p3 = ContinuousItemMetric(index = 3, offset = 1120, size = 1400)
        val tCross = computeContinuousScrollTarget(
            firstItem = p2,
            visibleItems = listOf(p2, p3),
            viewportStartOffset = -200,
            pageSpacingPx = 20f,
            zoomBefore = 1f,
            zoomAfter = 2f,
            viewportWidthPx = 1000f,
            pageInsetPx = 0f,
            prevFocalY = 1420f, // 100px into page 3 (p3 screenY = 1120 + 200 = 1320)
            currFocalY = 1370f  // also moved finger up 50px
        )
        assertEquals(2, tCross.index)
        // New p2 offset = -tCross.offset, p2 size = 2800, gap = 20 => p3 screenY = -tCross.offset + 2800 + 20 + 200
        // Focal point 200px into p3 => must equal currFocalY (1370)
        val p3ScreenYAfter = -tCross.offset + 2800f + 20f + 200f
        assertEquals(1370f, p3ScreenYAfter + 200f, 1.0f)
    }

    @Test
    fun continuousScroll_accountsForPageInsetAndZoomOutClamping() {
        val viewportW = 1080f
        val inset = 48f
        val page0 = ContinuousItemMetric(index = 0, offset = -200, size = 1400)
        val beforeFactor = (viewportW * 1f - inset)
        val afterFactor = (viewportW * 2f - inset)
        val exactPageScale = afterFactor / beforeFactor

        val target = computeContinuousScrollTarget(
            firstItem = page0,
            visibleItems = listOf(page0),
            viewportStartOffset = -100,
            pageSpacingPx = 20f,
            zoomBefore = 1f,
            zoomAfter = 2f,
            viewportWidthPx = viewportW,
            pageInsetPx = inset,
            prevFocalY = 700f, // screenTop = -200 + 100 = -100 => local = 800
            currFocalY = 700f
        )
        val expectedScreenY = -target.offset + 100f + 800f * exactPageScale
        assertEquals(700f, expectedScreenY, 1.0f)

        // Zooming out near the top of page 0 clamps cleanly to (0, 0)
        val topClamp = computeContinuousScrollTarget(
            firstItem = ContinuousItemMetric(index = 0, offset = 0, size = 2800),
            visibleItems = listOf(ContinuousItemMetric(index = 0, offset = 0, size = 2800)),
            viewportStartOffset = -200,
            pageSpacingPx = 20f,
            zoomBefore = 2f,
            zoomAfter = 1f,
            viewportWidthPx = viewportW,
            pageInsetPx = inset,
            prevFocalY = 1000f,
            currFocalY = 1000f
        )
        assertEquals(0, topClamp.index)
        assertEquals(0, topClamp.offset)

        // Zooming out near top of page 3 never returns a negative scrollOffset
        val backWalk = computeContinuousScrollTarget(
            firstItem = ContinuousItemMetric(index = 3, offset = -50, size = 2800),
            visibleItems = listOf(ContinuousItemMetric(index = 3, offset = -50, size = 2800)),
            viewportStartOffset = -200,
            pageSpacingPx = 20f,
            zoomBefore = 2f,
            zoomAfter = 1f,
            viewportWidthPx = viewportW,
            pageInsetPx = inset,
            prevFocalY = 1500f,
            currFocalY = 1500f
        )
        assertTrue(backWalk.index in 0..3)
        assertTrue(backWalk.offset >= 0)
    }

    @Test
    fun continuousScroll_handlesNonFiniteInputsAndResetZoom() {
        val p = ContinuousItemMetric(index = 1, offset = -120, size = 1000)
        val safe = computeContinuousScrollTarget(
            firstItem = p,
            visibleItems = listOf(p),
            viewportStartOffset = -100,
            pageSpacingPx = 20f,
            zoomBefore = 1.5f,
            zoomAfter = 2.0f,
            viewportWidthPx = 1000f,
            pageInsetPx = 0f,
            prevFocalY = Float.NaN,
            currFocalY = 500f
        )
        assertEquals(1, safe.index)
        assertEquals(120, safe.offset)

        val state = ViewerState(startPage = 0)
        state.zoom = 2.5f
        state.panX = 320f
        state.panY = 180f
        state.resetZoom()
        assertEquals(1f, state.zoom, 0.001f)
        assertEquals(0f, state.panX, 0.001f)
        assertEquals(0f, state.panY, 0.001f)
    }
}
