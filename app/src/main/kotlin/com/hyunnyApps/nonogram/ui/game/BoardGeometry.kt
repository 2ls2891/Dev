package com.hyunnyApps.nonogram.ui.game

import androidx.compose.ui.unit.dp
import kotlin.math.floor

/** 보드 칸 크기 기준. BoardView 와 완성 연출(RevealBoard)이 같은 값을 써야 위치가 맞는다 */
object BoardMetrics {
    val MinSlot = 15.dp
    val MaxSlot = 34.dp
    /** 큰 태블릿에서 작은 판이 지나치게 커지지 않도록 칸 크기 상한 */
    val MaxCell = 72.dp
    /** 큰 판을 처음 열 때 이 칸 크기가 되도록 확대한다 (손가락으로 누를 만한 크기) */
    val AutoZoomCell = 22.dp
}

/**
 * 보드 배치 계산 (순수 계산, 단위 테스트 가능).
 *
 *  ┌──────┬───────────────┐
 *  │      │  열 단서(위)   │  topArea  : 세로로 고정, 가로는 칸과 함께 확대/이동
 *  ├──────┼───────────────┤
 *  │ 행   │     격자       │  격자 영역 : 확대/이동(두 손가락)
 *  │ 단서 │               │
 *  └──────┴───────────────┘
 *  leftArea : 가로로 고정, 세로는 칸과 함께 확대/이동
 *
 * 단서 칸(slot)은 최소 크기를 보장해 큰 판에서도 숫자가 읽히게 하고, 남는 공간으로 격자 칸 크기를 정한다.
 * 단서가 아주 많은 줄이 있어도 단서 영역은 화면의 [MAX_CLUE_FRACTION] 까지만 차지하고,
 * 넘치는 단서는 단서 영역을 한 손가락으로 밀어서(clueScroll) 본다.
 */
class BoardGeometry(
    private val viewportWidth: Float,
    private val viewportHeight: Float,
    val columns: Int,
    val rows: Int,
    private val leftSlots: Int,
    private val topSlots: Int,
    private val minSlot: Float,
    private val maxSlot: Float,
    scale: Float = 1f,
    offsetX: Float = 0f,
    offsetY: Float = 0f,
    val maxScale: Float = 4f,
    private val maxCell: Float = Float.MAX_VALUE,
    clueScrollX: Float = 0f,
    clueScrollY: Float = 0f,
    /** 단서 영역이 차지할 수 있는 최대 비율 (줄 단서 띠를 함께 보여주는 큰 판은 더 작게) */
    private val maxClueFraction: Float = MAX_CLUE_FRACTION,
) {
    val baseCell: Float
    val slot: Float

    /** 화면에 보이는 단서 영역 크기 */
    val leftArea: Float
    val topArea: Float

    init {
        require(columns > 0 && rows > 0)
        val ls = leftSlots.coerceAtLeast(1)
        val ts = topSlots.coerceAtLeast(1)
        val s = minOf(viewportWidth / (ls + columns), viewportHeight / (ts + rows)).coerceIn(minSlot, maxSlot)
        leftArea = minOf(ls * s, viewportWidth * maxClueFraction)
        topArea = minOf(ts * s, viewportHeight * maxClueFraction)
        baseCell = minOf((viewportWidth - leftArea) / columns, (viewportHeight - topArea) / rows).coerceAtMost(maxCell).coerceAtLeast(1f)
        slot = s
    }

    /** 단서 전체 크기 (보이는 영역보다 크면 밀어서 본다) */
    val maxClueScrollX = (leftSlots.coerceAtLeast(1) * slot - leftArea).coerceAtLeast(0f)
    val maxClueScrollY = (topSlots.coerceAtLeast(1) * slot - topArea).coerceAtLeast(0f)

    /** 0 = 격자에 가까운 단서가 보이는 기본 위치, 클수록 바깥쪽(앞쪽) 단서가 보인다 */
    val clueScrollX = clueScrollX.coerceIn(0f, maxClueScrollX)
    val clueScrollY = clueScrollY.coerceIn(0f, maxClueScrollY)

    /** 확대 1배일 때 보드 전체 크기, 화면 가운데 정렬 */
    val boardWidth = leftArea + columns * baseCell
    val boardHeight = topArea + rows * baseCell
    val originX = ((viewportWidth - boardWidth) / 2).coerceAtLeast(0f)
    /** 위쪽 정렬 (보드 아래에 진행 상황·안내를 붙이기 위해) */
    val originY = 0f

    /** 격자가 보이는 영역 (고정) */
    val gridLeft = originX + leftArea
    val gridTop = originY + topArea
    val gridWidth = columns * baseCell
    val gridHeight = rows * baseCell

    val scale = scale.coerceIn(1f, maxScale)
    val cell = baseCell * this.scale
    val offsetX = offsetX.coerceIn(gridWidth - columns * cell, 0f)
    val offsetY = offsetY.coerceIn(gridHeight - rows * cell, 0f)

    fun cellLeft(col: Int) = gridLeft + offsetX + col * cell
    fun cellTop(row: Int) = gridTop + offsetY + row * cell

    fun inGrid(x: Float, y: Float) = x >= gridLeft && x < gridLeft + gridWidth && y >= gridTop && y < gridTop + gridHeight

    /** 행 단서 영역 안인지 */
    fun inLeftClues(x: Float, y: Float) = x >= originX && x < gridLeft && y >= gridTop && y < gridTop + gridHeight

    /** 열 단서 영역 안인지 */
    fun inTopClues(x: Float, y: Float) = x >= gridLeft && x < gridLeft + gridWidth && y >= originY && y < gridTop

    /** 격자 안이면 칸 index, 아니면 -1 (드래그 시작용) */
    fun hit(x: Float, y: Float): Int = if (!inGrid(x, y)) -1 else hitClamped(x, y)

    /** 격자 밖으로 나가도 가장 가까운 칸 (드래그 중 가장자리 처리용) */
    fun hitClamped(x: Float, y: Float): Int {
        val c = floor((x - gridLeft - offsetX) / cell).toInt().coerceIn(0, columns - 1)
        val r = floor((y - gridTop - offsetY) / cell).toInt().coerceIn(0, rows - 1)
        return r * columns + c
    }

    /** 같은 보드에 다른 확대/이동 값을 적용한 배치 */
    fun withTransform(scale: Float, offsetX: Float, offsetY: Float) = BoardGeometry(
        viewportWidth, viewportHeight, columns, rows, leftSlots, topSlots, minSlot, maxSlot,
        scale, offsetX, offsetY, maxScale, maxCell, clueScrollX, clueScrollY, maxClueFraction,
    )

    /** 두 손가락 제스처: (cx, cy)를 중심으로 zoom 배 확대하고 (dx, dy)만큼 이동한 새 변환 */
    fun transformed(cx: Float, cy: Float, zoom: Float, dx: Float, dy: Float): Triple<Float, Float, Float> {
        val newScale = (scale * zoom).coerceIn(1f, maxScale)
        val k = newScale / scale
        val px = cx - gridLeft
        val py = cy - gridTop
        val nx = px - (px - offsetX) * k + dx
        val ny = py - (py - offsetY) * k + dy
        return Triple(newScale, nx, ny)
    }

    companion object {
        /** 단서 영역이 화면에서 차지할 수 있는 최대 비율 */
        const val MAX_CLUE_FRACTION = 0.45f
        /** 줄 단서 띠가 있는 큰 판: 단서는 띠에서 크게 보이므로 격자에 자리를 더 준다 */
        const val BIG_BOARD_CLUE_FRACTION = 0.3f

        /** 이보다 조금만 확대하면 되는 판은 확대하지 않는다 (가장자리만 잘리고 얻는 게 적다) */
        const val MIN_AUTO_ZOOM = 1.3f

        /**
         * 큰 판을 처음 열 때의 배율: 칸이 [targetCell] 보다 작으면 그 크기가 되도록 확대한다 (최대 [maxScale]).
         * 칸이 충분히 크거나 [MIN_AUTO_ZOOM] 배 미만으로만 확대하면 되는 판은 1 (확대하지 않음).
         */
        fun autoZoomScale(baseCell: Float, targetCell: Float, maxScale: Float): Float {
            val need = targetCell / baseCell
            return if (need < MIN_AUTO_ZOOM) 1f else need.coerceAtMost(maxScale)
        }
    }
}
