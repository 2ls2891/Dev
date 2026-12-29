package com.hyunnyApps.nonogram.ui.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.roundToInt
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.hyunnyApps.nonogram.ui.theme.BoardColors
import com.hyunnyApps.nonogram.ui.theme.HandFont
import com.hyunnyApps.nonogram.ui.theme.LocalBoardColors
import com.hyunnyApps.nonogram.core.Clue
import com.hyunnyApps.nonogram.core.game.Hint
import com.hyunnyApps.nonogram.core.game.Mark
import kotlin.math.ceil
import kotlin.math.floor

/**
 * 노노그램 보드.
 * - 한 손가락(격자): 칠하기 드래그 (시작은 격자 안에서만, 진행 중에는 가장자리로 고정)
 * - 한 손가락(단서 영역): 화면에 다 들어가지 않는 단서를 밀어서 보기
 * - 두 손가락: 확대/이동. 드래그 중에 두 번째 손가락이 닿으면 그 드래그는 취소된다.
 * 큰 판은 칸이 손가락으로 누를 만한 크기([BoardMetrics.AutoZoomCell])가 되도록 확대된 상태(왼쪽 위)로 시작한다.
 */
@Composable
fun BoardView(
    puzzleKey: String,
    columns: Int,
    rows: Int,
    rowClues: List<Clue>,
    colClues: List<Clue>,
    board: BoardUi,
    palette: List<Color>,
    isColor: Boolean,
    highlight: Hint?,
    activeCell: Int,
    enabled: Boolean,
    onStrokeStart: (Int) -> Unit,
    onStrokeMove: (Int) -> Unit,
    onStrokeEnd: () -> Unit,
    onStrokeCancel: () -> Unit,
    modifier: Modifier = Modifier,
    /** 방금 맞춘 줄 형광펜 효과 (0→1 진행) */
    flash: LineFlash? = null,
    /** 큰 판을 확대된 상태로 시작할지 (완성 연출용 보드는 false) */
    autoZoom: Boolean = true,
    /** 값이 바뀔 때마다 전체 보기 ↔ 확대 를 오간다 (0 = 요청 없음) */
    zoomToggle: Int = 0,
    /** 화면 읽기 프로그램용 보드 설명 */
    description: String? = null,
    /** 확대 상태가 바뀔 때 (true = 확대됨) */
    onZoomedChange: (Boolean) -> Unit = {},
    /** 단서 영역이 차지할 수 있는 최대 비율 */
    maxClueFraction: Float = BoardGeometry.MAX_CLUE_FRACTION,
) {
    val colors = LocalBoardColors.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val texts = remember(textMeasurer) { TextCache(textMeasurer) }
    var offsetX by rememberSaveable(puzzleKey) { mutableFloatStateOf(0f) }
    var offsetY by rememberSaveable(puzzleKey) { mutableFloatStateOf(0f) }
    var clueScrollX by rememberSaveable(puzzleKey) { mutableFloatStateOf(0f) }
    var clueScrollY by rememberSaveable(puzzleKey) { mutableFloatStateOf(0f) }
    val leftSlots = remember(rowClues) { rowClues.maxOf { it.size }.coerceAtLeast(1) }
    val topSlots = remember(colClues) { colClues.maxOf { it.size }.coerceAtLeast(1) }

    BoxWithConstraints(modifier) {
        val minSlot = with(density) { BoardMetrics.MinSlot.toPx() }
        val maxSlot = with(density) { BoardMetrics.MaxSlot.toPx() }
        val maxCell = with(density) { BoardMetrics.MaxCell.toPx() }
        val minTouch = with(density) { 40.dp.toPx() }
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        val base = remember(widthPx, heightPx, columns, rows, leftSlots, topSlots, maxCell, maxClueFraction) {
            BoardGeometry(widthPx, heightPx, columns, rows, leftSlots, topSlots, minSlot, maxSlot, maxCell = maxCell, maxClueFraction = maxClueFraction)
        }
        // 손가락으로 정확히 누를 수 있는 크기까지 확대 가능
        val maxScale = (minTouch * 1.5f / base.baseCell).coerceAtLeast(1f)
        val zoomedScale = BoardGeometry.autoZoomScale(base.baseCell, with(density) { BoardMetrics.AutoZoomCell.toPx() }, maxScale)
        // 처음 열 때 배율 (큰 판은 확대된 채로 시작). 보드 크기를 알아야 하므로 여기서 기억한다
        var scale by rememberSaveable(puzzleKey) { mutableFloatStateOf(if (autoZoom) zoomedScale else 1f) }
        val zoomed = scale > 1.01f
        val zoomedCallback by rememberUpdatedState(onZoomedChange)
        LaunchedEffect(zoomed) { zoomedCallback(zoomed) }
        LaunchedEffect(zoomToggle) {
            if (zoomToggle == 0) return@LaunchedEffect
            scale = if (scale > 1.01f) 1f else zoomedScale
            offsetX = 0f
            offsetY = 0f
        }
        val geometry = BoardGeometry(
            widthPx, heightPx, columns, rows, leftSlots, topSlots, minSlot, maxSlot,
            scale, offsetX, offsetY, maxScale, maxCell, clueScrollX, clueScrollY, maxClueFraction,
        )
        val currentGeometry by rememberUpdatedState(geometry)
        val currentEnabled by rememberUpdatedState(enabled)
        val start by rememberUpdatedState(onStrokeStart)
        val move by rememberUpdatedState(onStrokeMove)
        val end by rememberUpdatedState(onStrokeEnd)
        val cancel by rememberUpdatedState(onStrokeCancel)

        val boardWidthDp = with(density) { widthPx.toDp() }
        val boardHeightDp = with(density) { base.boardHeight.toDp() }
        Canvas(
            Modifier
                .size(boardWidthDp, boardHeightDp)
                .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
                .pointerInput(puzzleKey) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var painting = false
                        // 단서 영역을 한 손가락으로 밀면 넘치는 단서를 본다 (0 = 아님, 1 = 가로, 2 = 세로)
                        var clueDrag = 0
                        val g0 = currentGeometry
                        if (currentEnabled) {
                            val index = g0.hit(down.position.x, down.position.y)
                            if (index >= 0) {
                                start(index)
                                painting = true
                                down.consume()
                            }
                        }
                        if (!painting) {
                            clueDrag = when {
                                g0.maxClueScrollX > 0 && g0.inLeftClues(down.position.x, down.position.y) -> 1
                                g0.maxClueScrollY > 0 && g0.inTopClues(down.position.x, down.position.y) -> 2
                                else -> 0
                            }
                        }
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                clueDrag = 0
                                if (painting) {
                                    cancel()
                                    painting = false
                                }
                                // 리컴포지션 전에 이벤트가 연달아 와도 누락되지 않도록 최신 변환값으로 계산
                                val g = currentGeometry.withTransform(scale, offsetX, offsetY)
                                val centroid = event.calculateCentroid()
                                val pan = event.calculatePan()
                                val (s, x, y) = g.transformed(centroid.x, centroid.y, event.calculateZoom(), pan.x, pan.y)
                                scale = s
                                offsetX = x
                                offsetY = y
                                event.changes.forEach { it.consume() }
                            } else if (painting) {
                                val p = pressed[0].position
                                move(currentGeometry.hitClamped(p.x, p.y))
                                pressed[0].consume()
                            } else if (clueDrag != 0) {
                                // 오른쪽(아래)으로 밀면 바깥쪽 단서가 드러난다
                                val d = pressed[0].positionChange()
                                if (clueDrag == 1) clueScrollX = (clueScrollX + d.x).coerceIn(0f, currentGeometry.maxClueScrollX)
                                else clueScrollY = (clueScrollY + d.y).coerceIn(0f, currentGeometry.maxClueScrollY)
                                pressed[0].consume()
                            }
                        }
                        if (painting) end()
                    }
                }
        ) {
            drawBoard(geometry, rowClues, colClues, board, palette, isColor, highlight, activeCell, colors, texts, flash)
        }
    }
}

/** 방금 맞춘 줄 (형광펜이 단서 위를 쓱 지나간다) */
class LineFlash(val rows: Set<Int>, val cols: Set<Int>, val progress: Float)

/** 형광펜 효과: 앞쪽 60% 동안 칠해지고 나머지 동안 사라진다 */
private fun DrawScope.drawFlash(p: Float, x: Float, y: Float, w: Float, h: Float, horizontal: Boolean, colors: BoardColors) {
    val sweep = (p / 0.6f).coerceIn(0f, 1f)
    val fade = 1f - ((p - 0.6f) / 0.4f).coerceIn(0f, 1f)
    val color = colors.activeClue.copy(alpha = 0.9f * fade)
    if (horizontal) drawRect(color, Offset(x, y + h * 0.12f), Size(w * sweep, h * 0.76f))
    else drawRect(color, Offset(x + w * 0.12f, y), Size(w * 0.76f, h * sweep))
}

/** 단서 숫자 레이아웃 캐시 (같은 숫자·크기는 한 번만 측정). 확대 중엔 크기가 계속 바뀌므로 크기를 반올림하고 개수를 제한한다 */
private class TextCache(val measurer: TextMeasurer) {
    private val cache = HashMap<Long, TextLayoutResult>()

    fun layout(text: String, value: Int, fontPx: Float, scope: DrawScope): TextLayoutResult {
        val quantized = (fontPx * 2).roundToInt().coerceAtLeast(1) / 2f
        val key = (value.toLong() shl 32) or quantized.toRawBits().toLong().and(0xffffffffL)
        cache[key]?.let { return it }
        if (cache.size >= MAX_ENTRIES) cache.clear()
        return measurer.measure(
            text,
            TextStyle(fontSize = with(scope) { quantized.toSp() }, fontFamily = HandFont, fontWeight = FontWeight.Bold),
        ).also { cache[key] = it }
    }

    private companion object {
        const val MAX_ENTRIES = 512
    }
}

private fun DrawScope.drawBoard(
    g: BoardGeometry,
    rowClues: List<Clue>,
    colClues: List<Clue>,
    board: BoardUi,
    palette: List<Color>,
    isColor: Boolean,
    highlight: Hint?,
    activeCell: Int,
    colors: BoardColors,
    texts: TextCache,
    flash: LineFlash?,
) {
    val activeRow = if (activeCell >= 0) activeCell / g.columns else -1
    val activeCol = if (activeCell >= 0) activeCell % g.columns else -1
    fun fillColor(value: Int) = if (isColor) palette.getOrElse(value - 1) { colors.monoFill } else colors.monoFill

    val cell = g.cell
    val c0 = floor(-g.offsetX / cell).toInt().coerceIn(0, g.columns - 1)
    val c1 = (ceil((g.gridWidth - g.offsetX) / cell).toInt() - 1).coerceIn(0, g.columns - 1)
    val r0 = floor(-g.offsetY / cell).toInt().coerceIn(0, g.rows - 1)
    val r1 = (ceil((g.gridHeight - g.offsetY) / cell).toInt() - 1).coerceIn(0, g.rows - 1)

    // ---- 격자 ----
    clipRect(g.gridLeft, g.gridTop, g.gridLeft + g.gridWidth, g.gridTop + g.gridHeight) {
        drawRect(colors.background, Offset(g.gridLeft, g.gridTop), Size(g.gridWidth, g.gridHeight))

        // 손가락이 있는 행·열 강조 (어느 단서를 보고 있는지 바로 보이게)
        if (activeRow >= 0) {
            drawRect(colors.activeLine, Offset(g.gridLeft, g.cellTop(activeRow)), Size(g.gridWidth, cell))
            drawRect(colors.activeLine, Offset(g.cellLeft(activeCol), g.gridTop), Size(cell, g.gridHeight))
        }

        if (highlight is Hint.Deduce) {
            val band = colors.highlight.copy(alpha = 0.12f)
            if (highlight.lineIsRow) drawRect(band, Offset(g.gridLeft, g.cellTop(highlight.line)), Size(g.gridWidth, cell))
            else drawRect(band, Offset(g.cellLeft(highlight.line), g.gridTop), Size(cell, g.gridHeight))
        }

        val crossInset = cell * 0.28f
        val crossWidth = (cell * 0.07f).coerceAtLeast(1.5f)
        for (r in r0..r1) {
            for (c in c0..c1) {
                val i = r * g.columns + c
                val m = board.marks[i]
                if (m == Mark.UNKNOWN) continue
                val x = g.cellLeft(c)
                val y = g.cellTop(r)
                // 실수 표시가 켜져 있으면 틀린 칸을 빨간 색연필로
                val mistake = board.mistakes?.get(i) == true
                if (m > 0) {
                    drawRect(fillColor(m), Offset(x, y), Size(cell, cell))
                    if (mistake) {
                        val w = (cell * 0.09f).coerceAtLeast(2f)
                        val inset = w / 2 + 1f
                        drawRect(colors.mistake, Offset(x + inset, y + inset), Size(cell - inset * 2, cell - inset * 2), style = Stroke(w))
                    }
                } else {
                    val crossColor = if (mistake) colors.mistake else colors.cross
                    val w = if (mistake) (cell * 0.09f).coerceAtLeast(2f) else crossWidth
                    drawLine(crossColor, Offset(x + crossInset, y + crossInset), Offset(x + cell - crossInset, y + cell - crossInset), w)
                    drawLine(crossColor, Offset(x + cell - crossInset, y + crossInset), Offset(x + crossInset, y + cell - crossInset), w)
                }
            }
        }

        val thin = 1f
        val bold = (cell * 0.06f).coerceIn(2f, 4f)
        for (c in c0..(c1 + 1)) {
            val x = g.cellLeft(c)
            val isBold = c % 5 == 0 || c == g.columns
            drawLine(if (isBold) colors.gridLineBold else colors.gridLine, Offset(x, g.gridTop), Offset(x, g.gridTop + g.gridHeight), if (isBold) bold else thin)
        }
        for (r in r0..(r1 + 1)) {
            val y = g.cellTop(r)
            val isBold = r % 5 == 0 || r == g.rows
            drawLine(if (isBold) colors.gridLineBold else colors.gridLine, Offset(g.gridLeft, y), Offset(g.gridLeft + g.gridWidth, y), if (isBold) bold else thin)
        }

        if (highlight != null) {
            val r = highlight.index / g.columns
            val c = highlight.index % g.columns
            drawRect(colors.highlight, Offset(g.cellLeft(c), g.cellTop(r)), Size(cell, cell), style = Stroke(width = bold * 1.4f))
        }
    }

    // ---- 단서 ----
    /** length = 0 이면 빈 줄을 뜻하는 "0" (항상 흐리게) */
    fun drawClueNumber(colorIndex: Int, length: Int, done: Boolean, x: Float, y: Float, w: Float, h: Float, fontPx: Float) {
        val color: Color
        if (isColor && length > 0) {
            val bg = fillColor(colorIndex)
            val inset = minOf(w, h) * 0.08f
            drawRect(bg.copy(alpha = if (done) 0.35f else 1f), Offset(x + inset, y + inset), Size(w - inset * 2, h - inset * 2))
            color = (if (bg.luminance() > 0.5f) Color.Black else Color.White).copy(alpha = if (done) 0.5f else 1f)
        } else {
            color = if (done || length == 0) colors.clueDone else colors.clueText
        }
        val layout = texts.layout(length.toString(), length, fontPx, this)
        drawText(layout, color, Offset(x + (w - layout.size.width) / 2, y + (h - layout.size.height) / 2))
    }

    fun Clue.items(): List<Pair<Int, Int>> = if (isEmpty()) listOf(0 to 0) else map { it.color to it.length }

    val slot = g.slot
    // 왼쪽(행) 단서: 오른쪽 정렬
    clipRect(g.originX, g.gridTop, g.gridLeft, g.gridTop + g.gridHeight) {
        drawRect(colors.clueBackground, Offset(g.originX, g.gridTop), Size(g.leftArea, g.gridHeight))
        if (activeRow >= 0) drawRect(colors.activeClue, Offset(g.originX, g.cellTop(activeRow)), Size(g.leftArea, cell))
        val fontPx = minOf(slot, cell) * 0.72f
        for (r in r0..r1) {
            val items = rowClues[r].items()
            val y = g.cellTop(r)
            if (flash != null && r in flash.rows) drawFlash(flash.progress, g.originX, y, g.leftArea, cell, horizontal = true, colors)
            items.forEachIndexed { i, (color, length) ->
                drawClueNumber(color, length, board.rowDone[r], g.gridLeft - (items.size - i) * slot + g.clueScrollX, y, slot, cell, fontPx)
            }
            // 맞춘 줄은 연필로 쓱 그어 지운다
            if (board.rowDone[r] && rowClues[r].isNotEmpty()) {
                val x0 = g.gridLeft - items.size * slot + slot * 0.2f + g.clueScrollX
                drawLine(colors.clueDone, Offset(x0, y + cell * 0.55f), Offset(g.gridLeft - slot * 0.2f + g.clueScrollX, y + cell * 0.45f), (cell * 0.07f).coerceIn(1.5f, 3f))
            }
        }
        // 가려진 단서가 있는 쪽을 흐리게 해서 밀어 볼 수 있음을 알린다
        val fade = minOf(slot * 0.8f, 24.dp.toPx())
        if (g.clueScrollX < g.maxClueScrollX) {
            drawRect(Brush.horizontalGradient(listOf(colors.clueFade, Color.Transparent), g.originX, g.originX + fade), Offset(g.originX, g.gridTop), Size(fade, g.gridHeight))
        }
        if (g.clueScrollX > 0f) {
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, colors.clueFade), g.gridLeft - fade, g.gridLeft), Offset(g.gridLeft - fade, g.gridTop), Size(fade, g.gridHeight))
        }
    }
    // 위쪽(열) 단서: 아래 정렬
    clipRect(g.gridLeft, g.originY, g.gridLeft + g.gridWidth, g.gridTop) {
        drawRect(colors.clueBackground, Offset(g.gridLeft, g.originY), Size(g.gridWidth, g.topArea))
        if (activeCol >= 0) drawRect(colors.activeClue, Offset(g.cellLeft(activeCol), g.originY), Size(cell, g.topArea))
        val fontPx = minOf(slot, cell) * 0.72f
        for (c in c0..c1) {
            val items = colClues[c].items()
            val x = g.cellLeft(c)
            if (flash != null && c in flash.cols) drawFlash(flash.progress, x, g.originY, cell, g.topArea, horizontal = false, colors)
            items.forEachIndexed { i, (color, length) ->
                drawClueNumber(color, length, board.colDone[c], x, g.gridTop - (items.size - i) * slot + g.clueScrollY, cell, slot, fontPx)
            }
            if (board.colDone[c] && colClues[c].isNotEmpty()) {
                val y0 = g.gridTop - items.size * slot + slot * 0.2f + g.clueScrollY
                drawLine(colors.clueDone, Offset(x + cell * 0.45f, y0), Offset(x + cell * 0.55f, g.gridTop - slot * 0.2f + g.clueScrollY), (cell * 0.07f).coerceIn(1.5f, 3f))
            }
        }
        val fade = minOf(slot * 0.8f, 24.dp.toPx())
        if (g.clueScrollY < g.maxClueScrollY) {
            drawRect(Brush.verticalGradient(listOf(colors.clueFade, Color.Transparent), g.originY, g.originY + fade), Offset(g.gridLeft, g.originY), Size(g.gridWidth, fade))
        }
        if (g.clueScrollY > 0f) {
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, colors.clueFade), g.gridTop - fade, g.gridTop), Offset(g.gridLeft, g.gridTop - fade), Size(g.gridWidth, fade))
        }
    }

    // ---- 왼쪽 위 빈 칸: 드래그 중 칠한 칸 수 ----
    if (board.strokeLength > 0) {
        val w = g.leftArea
        val h = g.topArea
        val layout = texts.layout(board.strokeLength.toString(), -board.strokeLength, minOf(w, h) * 0.6f, this)
        drawText(layout, colors.highlight, Offset(g.originX + (w - layout.size.width) / 2, g.originY + (h - layout.size.height) / 2))
    }
}
