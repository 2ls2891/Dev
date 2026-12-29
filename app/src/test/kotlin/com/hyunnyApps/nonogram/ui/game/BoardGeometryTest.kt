package com.hyunnyApps.nonogram.ui.game

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BoardGeometryTest {
    private fun geometry(scale: Float = 1f, ox: Float = 0f, oy: Float = 0f) =
        BoardGeometry(1000f, 1200f, columns = 20, rows = 20, leftSlots = 5, topSlots = 6, minSlot = 40f, maxSlot = 90f,
            scale = scale, offsetX = ox, offsetY = oy, maxScale = 3f)

    @Test
    fun fitsInsideViewportWithMinimumClueSlot() {
        val g = geometry()
        assertTrue(g.slot >= 40f)
        assertTrue(g.boardWidth <= 1000f + 0.01f)
        assertTrue(g.boardHeight <= 1200f + 0.01f)
        assertEquals(g.gridLeft + g.gridWidth, g.originX + g.boardWidth, 0.01f)
    }

    @Test
    fun hitTestMapsCells() {
        val g = geometry()
        val x = g.cellLeft(3) + g.cell / 2
        val y = g.cellTop(7) + g.cell / 2
        assertEquals(7 * 20 + 3, g.hit(x, y))
        assertEquals(-1, g.hit(g.gridLeft - 1, y)) // 단서 영역
        assertEquals(7 * 20 + 0, g.hitClamped(g.gridLeft - 50, y))
    }

    @Test
    fun zoomKeepsPointUnderFingerAndClampsOffsets() {
        val g = geometry()
        val cx = g.gridLeft + g.gridWidth / 2
        val cy = g.gridTop + g.gridHeight / 2
        val before = g.hit(cx, cy)
        val (s, x, y) = g.transformed(cx, cy, 2f, 0f, 0f)
        val zoomed = geometry(s, x, y)
        assertEquals(2f, zoomed.scale, 0.001f)
        assertEquals(before, zoomed.hit(cx, cy))
        // 과도한 이동은 격자 범위 안으로 제한
        val panned = geometry(2f, 99999f, -99999f)
        assertEquals(0f, panned.offsetX)
        assertEquals(panned.gridHeight - 20 * panned.cell, panned.offsetY, 0.01f)
    }

    @Test
    fun scaleIsClamped() {
        assertEquals(3f, geometry(scale = 10f).scale)
        assertEquals(1f, geometry(scale = 0.2f).scale)
    }

    @Test
    fun manyCluesAreCappedAndScrollable() {
        // 단서 21칸짜리 행: 최소 크기로도 화면을 넘으므로 단서 영역을 제한하고 밀어서 보게 한다
        val g = BoardGeometry(1000f, 1200f, columns = 25, rows = 25, leftSlots = 21, topSlots = 4, minSlot = 40f, maxSlot = 90f)
        assertEquals(1000f * BoardGeometry.MAX_CLUE_FRACTION, g.leftArea, 0.01f)
        assertEquals(21 * g.slot - g.leftArea, g.maxClueScrollX, 0.01f)
        assertEquals(0f, g.maxClueScrollY)
        assertTrue(g.boardWidth <= 1000f + 0.01f)
        // 스크롤 값은 범위 안으로 제한
        val scrolled = BoardGeometry(1000f, 1200f, 25, 25, 21, 4, 40f, 90f, clueScrollX = 99999f)
        assertEquals(scrolled.maxClueScrollX, scrolled.clueScrollX)
        assertTrue(g.inLeftClues(g.originX + 1, g.gridTop + 1))
        assertTrue(!g.inLeftClues(g.gridLeft + 1, g.gridTop + 1))
    }

    @Test
    fun autoZoomOnlyForSmallCells() {
        val big = BoardGeometry(1000f, 1200f, columns = 30, rows = 30, leftSlots = 8, topSlots = 8, minSlot = 40f, maxSlot = 90f, maxScale = 4f)
        assertTrue(big.baseCell < 60f)
        assertEquals(60f / big.baseCell, BoardGeometry.autoZoomScale(big.baseCell, 60f, 4f), 0.001f)
        assertEquals(4f, BoardGeometry.autoZoomScale(big.baseCell, 9999f, 4f))
        val small = BoardGeometry(1000f, 1200f, columns = 5, rows = 5, leftSlots = 2, topSlots = 2, minSlot = 40f, maxSlot = 90f, maxScale = 4f)
        assertEquals(1f, BoardGeometry.autoZoomScale(small.baseCell, 60f, 4f))
        // 조금만 확대하면 되는 판(1.3배 미만)은 그대로
        assertEquals(1f, BoardGeometry.autoZoomScale(50f, 60f, 4f))
        assertEquals(1.5f, BoardGeometry.autoZoomScale(40f, 60f, 4f), 0.001f)
    }
}
