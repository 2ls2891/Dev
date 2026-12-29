package com.hyunnyApps.nonogram.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hyunnyApps.nonogram.NonogramApplication
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** 입문 노트: 흩어진 작은 퍼즐 모음 (실제 번들 콘텐츠로) */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class StarterNotebookTest {
    private val content = ApplicationProvider.getApplicationContext<NonogramApplication>().container.content

    /** 퍼즐마다 원래 팩으로 저장된 상태 */
    private suspend fun solved(ids: List<String>) =
        ids.associateWith { PuzzleStatus(content.puzzle(STARTER, it).home, completed = true, bestMs = 1) }

    @Test
    fun holdsEverySmallMonoPuzzleOnce() = runBlocking {
        val small = content.index().packs.filter { it.kind == "mono" }
            .flatMap { content.pack(it.id).puzzles }.filter { maxOf(it.w, it.h) <= 10 }.map { it.id }
        val starter = content.pack(STARTER).puzzles
        assertEquals(small.toSet(), starter.map { it.id }.toSet())
        assertEquals(small.size, starter.size)
        val summary = content.starterSummary()
        assertEquals(starter.size, summary.count)
        assertEquals((1..5).map { level -> starter.count { it.difficulty.level == level } }, summary.levels)
        // 쉬운 것부터
        assertEquals(starter.map { it.difficulty.level }.sorted(), starter.map { it.difficulty.level })
    }

    @Test
    fun staysInTheNotebookUntilItIsFinished() = runBlocking {
        val ids = STARTER_IDS.toList()
        val first = content.puzzle(STARTER, ids[0])
        assertEquals(PuzzleLink(STARTER, ids[1]), content.nextPuzzle(first, emptyMap()))
        assertEquals(PuzzleLink(STARTER, ids[3]), content.nextPuzzle(first, solved(ids.slice(1..2))))
        // 마지막 퍼즐인데 앞에 안 푼 게 남았으면 앞으로
        assertEquals(PuzzleLink(STARTER, ids[4]), content.nextPuzzle(content.puzzle(STARTER, ids.last()), solved(ids - ids[4] - ids.last())))
    }

    @Test
    fun leadsToAPackAfterTheLastOne() = runBlocking {
        val ids = STARTER_IDS.toList()
        for (last in ids) {
            val next = content.nextPuzzle(content.puzzle(STARTER, last), solved(ids - last))!!
            assertEquals("mono-nature-1", next.source)
            assertNotEquals(last, next.puzzleId)
        }
    }

    @Test
    fun progressIsSavedUnderTheOriginalPack() = runBlocking {
        for (id in STARTER_IDS) {
            val home = content.puzzle(STARTER, id).home
            assertEquals(id, content.puzzle(home, id).puzzle.id)
        }
    }
}
