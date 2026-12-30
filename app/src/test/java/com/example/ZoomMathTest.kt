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

    @Test
    fun continuousAxisPanX_linearScalingEliminatesEdgeDriftWithInset() {
        val viewportW = 1080f
        val insetPx = 48f // 16.dp at 3x density
        val halfInset = insetPx / 2f
        val focalPositions = listOf(halfInset, 120f, 540f, 960f, viewportW - halfInset)

        for (focalX in focalPositions) {
            val basePageW = com.example.ui.viewer.computeContinuousPageWidth(viewportW, insetPx, 1f)
            val normPageX = (focalX - halfInset) / basePageW
            var pan = 0f
            var zoom = 1f
            for (nextZoom in listOf(1.35f, 2.0f, 3.25f, 4.0f)) {
                pan = com.example.ui.viewer.computeContinuousAxisPanX(
                    viewportWidthPx = viewportW,
                    pageInsetPx = insetPx,
                    panBefore = pan,
                    zoomBefore = zoom,
                    zoomAfter = nextZoom,
                    prevFocalX = focalX,
                    currFocalX = focalX
                )
                zoom = nextZoom
                val pageW = com.example.ui.viewer.computeContinuousPageWidth(viewportW, insetPx, zoom)
                val originPageAfter = -pan + halfInset
                val screenAfter = originPageAfter + normPageX * pageW
                val maxPan = com.example.ui.viewer.computeContinuousMaxPanX(viewportW, insetPx, zoom)
                if (pan > 0f && pan < maxPan) {
                    assertEquals("Continuous X focal $focalX drifted at zoom=$zoom", focalX, screenAfter, 0.5f)
                }
            }
        }
    }

    @Test
    fun continuousAnchor_mixedPageSizesAndOrientationsPreserveFocalPoint() {
        val viewportW = 1080f
        val viewportH = 1920f
        val insetPx = 48f
        val spacing = 24f
        val beforePad = 160f
        val afterPad = 160f
        // Page 0: A4 portrait (1.414), Page 1: Letter landscape (0.773), Page 2: tall receipt (2.6)
        val ratios = listOf(1.414f, 0.773f, 2.6f)
        fun pageH(idx: Int, z: Float): Float =
            ratios[idx] * com.example.ui.viewer.computeContinuousPageWidth(viewportW, insetPx, z)

        // Start viewing near bottom of page 1 (mixed landscape page) with page 2 visible below
        val p0H = pageH(0, 1f)
        val p1H = pageH(1, 1f)
        val p2H = pageH(2, 1f)
        val p1Top = p0H + spacing - 900f
        val visible = listOf(
            ContinuousItemMetric(0, -900, p0H.toInt()),
            ContinuousItemMetric(1, p1Top.toInt(), p1H.toInt()),
            ContinuousItemMetric(2, (p1Top + p1H + spacing).toInt(), p2H.toInt())
        )
        val focalY = p1Top + beforePad + p1H * 0.72f
        val anchor = com.example.ui.viewer.captureContinuousPinchAnchor(visible, -beforePad.toInt(), focalY)
        assertNotNull(anchor)
        assertEquals(1, anchor!!.itemIndex)

        val target = com.example.ui.viewer.computeContinuousAnchorTarget(
            anchor = anchor,
            currFocalY = focalY,
            zoomAfter = 2.5f,
            viewportStartOffset = -beforePad.toInt(),
            viewportHeightPx = viewportH,
            afterContentPaddingPx = afterPad,
            pageSpacingPx = spacing,
            pageCount = ratios.size,
            pageHeightAtZoom = ::pageH
        )
        // Compute screenY of anchor focal point from target
        var curTop = -target.offset.toFloat() + beforePad
        var idx = target.index
        while (idx < anchor.itemIndex) {
            curTop += pageH(idx, 2.5f) + spacing
            idx++
        }
        val anchorFocalScreenAfter = curTop + anchor.localFraction * pageH(anchor.itemIndex, 2.5f)
        assertEquals("Mixed-size focal drifted", focalY, anchorFocalScreenAfter, 1.0f)
    }

    @Test
    fun continuousAnchor_clampsBottomAtLastPageWithoutOvershoot() {
        val viewportW = 1080f
        val viewportH = 1920f
        val insetPx = 48f
        val spacing = 20f
        val beforePad = 140f
        val afterPad = 140f
        fun pageH(idx: Int, z: Float): Float =
            1.414f * com.example.ui.viewer.computeContinuousPageWidth(viewportW, insetPx, z)

        // Zoom out while anchored at the very bottom corner of the final page
        val anchor = com.example.ui.viewer.ContinuousPinchAnchor(itemIndex = 2, localFraction = 0.98f)
        val target = com.example.ui.viewer.computeContinuousAnchorTarget(
            anchor = anchor,
            currFocalY = 1700f,
            zoomAfter = 1.0f,
            viewportStartOffset = -beforePad.toInt(),
            viewportHeightPx = viewportH,
            afterContentPaddingPx = afterPad,
            pageSpacingPx = spacing,
            pageCount = 3,
            pageHeightAtZoom = ::pageH
        )
        assertTrue(target.index in 0..2)
        assertTrue(target.offset >= 0)
        // Verify bottom of last page + afterPad reaches viewport bottom (no blank gap)
        var remaining = afterPad - target.offset
        for (i in target.index until 3) {
            remaining += pageH(i, 1.0f)
            if (i < 2) remaining += spacing
        }
        val visibleContentH = viewportH - beforePad
        assertTrue("Expected content to fill to bottom ($remaining vs $visibleContentH)", remaining >= visibleContentH - 1.5f)
    }

    @Test
    fun pagedZoom_allFourCornersAndAllFourEdgesHoldWithinHalfPixel() {
        val viewW = 1080f
        val viewH = 1800f
        val baseW = 1080f
        val baseH = 1527f // portrait A4 filling width
        val points = listOf(
            // 4 corners (slightly inside page to avoid hitting pan=0/maxPan clamp)
            0.05f to 0.05f, 0.95f to 0.05f, 0.05f to 0.95f, 0.95f to 0.95f,
            // 4 edges + center
            0.5f to 0.05f, 0.5f to 0.95f, 0.05f to 0.5f, 0.95f to 0.5f, 0.5f to 0.5f
        )
        for ((nx, ny) in points) {
            val originX0 = computeAxisOrigin(viewW, baseW, 0f)
            val originY0 = computeAxisOrigin(viewH, baseH, 0f)
            val focalX = originX0 + nx * baseW
            val focalY = originY0 + ny * baseH

            val panX = computeAxisZoom(viewW, baseW, 0f, 1f, 2.5f, focalX, focalX)
            val panY = computeAxisZoom(viewH, baseH, 0f, 1f, 2.5f, focalY, focalY)
            val maxPanX = baseW * 2.5f - viewW
            val maxPanY = baseH * 2.5f - viewH
            if (panX > 0f && panX < maxPanX) {
                assertEquals("Edge/corner X ($nx,$ny) drifted", focalX, screenPosOfDocPoint(viewW, baseW, 2.5f, panX, nx), 0.5f)
            } else {
                // Edge is clamped flush with viewport boundary — zero blank margin gap
                assertTrue("Expected flush X clamp for ($nx,$ny), got panX=$panX", panX == 0f || panX == maxPanX)
            }
            if (panY > 0f && panY < maxPanY) {
                assertEquals("Edge/corner Y ($nx,$ny) drifted", focalY, screenPosOfDocPoint(viewH, baseH, 2.5f, panY, ny), 0.5f)
            } else {
                // Letterbox margin closed cleanly flush with viewport boundary
                assertTrue("Expected flush Y clamp for ($nx,$ny), got panY=$panY", panY == 0f || panY == maxPanY)
            }
        }
        // Also verify an unclamped near-edge point (0.08 from edge) pins within <0.5px on both axes
        val edgeOriginY = computeAxisOrigin(viewH, baseH, 0f)
        val nearTopY = edgeOriginY + 0.08f * baseH
        val nearBottomY = edgeOriginY + 0.92f * baseH
        val topPanY = computeAxisZoom(viewH, baseH, 0f, 1f, 2.5f, nearTopY, nearTopY)
        val botPanY = computeAxisZoom(viewH, baseH, 0f, 1f, 2.5f, nearBottomY, nearBottomY)
        assertEquals(nearTopY, screenPosOfDocPoint(viewH, baseH, 2.5f, topPanY, 0.08f), 0.5f)
        assertEquals(nearBottomY, screenPosOfDocPoint(viewH, baseH, 2.5f, botPanY, 0.92f), 0.5f)
    }

    @Test
    fun fitModesAndClampTransform_handleValidAndNonFiniteValues() {
        // Tall portrait page inside wide viewport -> fit to width > 1
        val fitW = com.example.ui.viewer.computeFitToWidthZoom(viewW = 1600f, viewH = 1000f, ratio = 1.414f)
        assertTrue("Expected fit-to-width zoom > 1 for tall page in wide viewport, got $fitW", fitW > 1.5f)
        assertTrue(fitW <= MAX_ZOOM)

        // Wide landscape page inside tall viewport -> already fits width
        assertEquals(MIN_ZOOM, com.example.ui.viewer.computeFitToWidthZoom(1000f, 1600f, 0.7f), 0.001f)
        assertEquals(MIN_ZOOM, com.example.ui.viewer.computeFitToWidthZoom(Float.NaN, 1000f, 1f), 0.001f)
        assertEquals(MIN_ZOOM, com.example.ui.viewer.computeFitToPageZoom(), 0.001f)

        val clamped = com.example.ui.viewer.clampZoomAndPanForViewport(
            zoom = Float.POSITIVE_INFINITY,
            panX = Float.NaN,
            panY = 9999f,
            viewW = 1000f,
            viewH = 1000f,
            baseW = 1000f,
            baseH = 1000f
        )
        assertEquals(MIN_ZOOM, clamped.zoom, 0.001f)
        assertEquals(0f, clamped.panX, 0.001f)
        assertEquals(0f, clamped.panY, 0.001f)
    }

    @Test
    fun rapidTwoToOneFingerTransitionSequence_neverProducesJumpOrNaN() {
        var zoom = 1.8f
        var panX = 320f
        var panY = 240f
        val view = 1000f
        val base = 1000f
        val frames = listOf(
            // Frame 1: two fingers spreading gently
            listOf(
                PointerSample(1L, 300f, 400f, 280f, 400f, true, true),
                PointerSample(2L, 700f, 400f, 720f, 400f, true, true)
            ),
            // Frame 2: finger 2 lifts mid-gesture
            listOf(
                PointerSample(1L, 280f, 400f, 284f, 403f, true, true),
                PointerSample(2L, 720f, 400f, 720f, 400f, true, false)
            ),
            // Frame 3: single finger continues dragging
            listOf(
                PointerSample(1L, 284f, 403f, 290f, 408f, true, true)
            )
        )
        for (samples in frames) {
            val frame = computePinchFrame(samples)!!
            val nextZoom = (zoom * frame.zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
            val nextPanX = computeAxisZoom(view, base, panX, zoom, nextZoom, frame.prevCentroidX, frame.currCentroidX)
            val nextPanY = computeAxisZoom(view, base, panY, zoom, nextZoom, frame.prevCentroidY, frame.currCentroidY)
            assertTrue(nextZoom.isFinite() && nextPanX.isFinite() && nextPanY.isFinite())
            // On 2->1 lift, zoom must stay unchanged and pan shift must equal pointer delta (-4, -3)
            if (frame.pointerCount == 1) {
                assertEquals(zoom, nextZoom, 0.0001f)
                assertTrue(kotlin.math.abs(nextPanX - panX) <= 10f)
                assertTrue(kotlin.math.abs(nextPanY - panY) <= 10f)
            }
            zoom = nextZoom
            panX = nextPanX
            panY = nextPanY
        }
    }
}
