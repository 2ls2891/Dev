package com.hyunnyApps.nonogram.core

import com.hyunnyApps.nonogram.core.random.RandomPuzzle
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RandomPuzzleTest {
    @Test
    fun sameSeedSamePuzzle() {
        val a = RandomPuzzle.generate(10, 10, seed = 42)
        val b = RandomPuzzle.generate(10, 10, seed = 42)
        assertContentEquals(a.grid.cells, b.grid.cells)
    }

    @Test
    fun generatedPuzzlesAreUniqueAndHaveNoEmptyLines() {
        for (size in listOf(10, 15, 20)) {
            for (seed in 1L..5L) {
                val g = RandomPuzzle.generate(size, size, seed).grid
                assertEquals(Outcome.SOLVED, BoardSolver(g).solve().outcome, "size $size seed $seed")
                assertTrue(g.rowClues().none { it.isEmpty() } && g.colClues().none { it.isEmpty() })
                assertTrue(g.maxClueBlocks() <= 12)
            }
        }
    }
}
