package com.hyunnyApps.nonogram.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hyunnyApps.nonogram.NonogramApplication
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 완성 뒤 "다음 퍼즐"과 튜토리얼 뒤 첫 퍼즐 고르기 (실제 번들 콘텐츠로) */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NextPuzzleTest {
    private val content = ApplicationProvider.getApplicationContext<NonogramApplication>().container.content

    private suspend fun ids(pack: String) = content.pack(pack).puzzles.map { it.id }
    private fun solved(pack: String, ids: List<String>) = ids.associateWith { PuzzleStatus(pack, completed = true, bestMs = 1) }

    @Test
    fun firstPuzzleForNewUserIsTheEasiestSmallOne() = runBlocking {
        val link = content.firstUnsolved("mono", emptyMap())!!
        assertEquals(STARTER, link.source)
        val puzzle = content.puzzle(link.source, link.puzzleId).puzzle
        assertEquals(1, puzzle.difficulty.level)
        assertTrue(maxOf(puzzle.w, puzzle.h) <= 10)
    }

    @Test
    fun dailyLeadsToTheNotebookInProgress() = runBlocking {
        val ref = content.puzzle(DAILY, content.daily().puzzles[0].id)
        assertEquals(STARTER, content.nextPuzzle(ref, emptyMap())!!.source)
        // 입문 노트보다 큰 퍼즐을 푼 적이 있으면 입문 노트로 돌려보내지 않고 풀던 팩으로
        val travel = ids("mono-travel-2")
        assertEquals(PuzzleLink("mono-travel-2", travel[4]), content.nextPuzzle(ref, solved("mono-travel-2", travel.take(4))))
    }

    @Test
    fun packSkipsSolvedThenWrapsThenMovesToAnotherPack() = runBlocking {
        val pack = "mono-nature-1"
        val all = ids(pack)
        val ref = content.puzzle(pack, all[1])
        // 2번을 푸는 중, 3번은 이미 풀었음 → 4번
        assertEquals(PuzzleLink(pack, all[3]), content.nextPuzzle(ref, solved(pack, listOf(all[2]))))
        // 뒤쪽을 다 풀었으면 앞의 안 푼 퍼즐
        assertEquals(PuzzleLink(pack, all[0]), content.nextPuzzle(ref, solved(pack, all.drop(2))))
        // 이 팩에 남은 게 없으면 같은 테마의 다음 권
        assertEquals(PuzzleLink("mono-nature-2", ids("mono-nature-2")[0]), content.nextPuzzle(ref, solved(pack, all - all[1])))
    }

    @Test
    fun endlessGoesToTheNextNumber() = runBlocking {
        val ref = content.puzzle(RANDOM, randomPuzzleId(10, 7))
        assertEquals(PuzzleLink(RANDOM, randomPuzzleId(10, 8)), content.nextPuzzle(ref, emptyMap()))
    }
}
