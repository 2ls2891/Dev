package com.hyunnyApps.nonogram.core.random

import com.hyunnyApps.nonogram.core.BoardSolver
import com.hyunnyApps.nonogram.core.Difficulty
import com.hyunnyApps.nonogram.core.DifficultyRater
import com.hyunnyApps.nonogram.core.Grid
import com.hyunnyApps.nonogram.core.Outcome
import java.util.Random

/**
 * 무한 모드용 무작위 흑백 퍼즐.
 *  - 같은 (크기, seed)면 항상 같은 퍼즐 → 진행 저장·이어하기·다음 퍼즐을 퍼즐 자체를 저장하지 않고 처리한다
 *  - 앱과 같은 추론기로 "추리만으로 답이 하나"인 판만 낸다 (아니면 다음 후보로)
 *  - 모든 행·열에 칠할 칸이 하나 이상 있다 (빈 줄만 많은 판은 재미가 없다)
 * iOS 도 같은 결과를 내려면 java.util.Random(48비트 LCG)과 같은 난수 규칙을 쓴다.
 */
object RandomPuzzle {
    /** 칠할 칸 비율. 너무 낮으면 답이 여러 개인 판이 많고, 높으면 너무 쉽다 */
    const val FILL = 0.58

    class Generated(val grid: Grid, val difficulty: Difficulty)

    fun generate(width: Int, height: Int, seed: Long, probeBudget: Int = 40_000): Generated {
        require(width in 5..30 && height in 5..30)
        var attempt = 0L
        while (true) {
            val rnd = Random(seed * 1_000_003L + attempt)
            val cells = IntArray(width * height) { if (rnd.nextDouble() < FILL) 1 else 0 }
            attempt++
            val grid = Grid(width, height, cells)
            if (grid.rowClues().any { it.isEmpty() } || grid.colClues().any { it.isEmpty() }) continue
            val result = BoardSolver(grid).solve(useProbing = true, probeBudget = probeBudget)
            if (result.outcome == Outcome.SOLVED) return Generated(grid, DifficultyRater.rate(grid, result))
        }
    }
}
