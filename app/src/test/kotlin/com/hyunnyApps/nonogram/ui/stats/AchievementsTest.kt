package com.hyunnyApps.nonogram.ui.stats

import com.hyunnyApps.nonogram.data.PuzzleStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AchievementsTest {
    private fun badge(list: List<Badge>, kind: BadgeKind, goal: Int) = list.first { it.kind == kind && it.goal == goal }

    @Test
    fun countsFromStatuses() {
        val statuses = buildMap {
            put("fe-dog-m15", PuzzleStatus("mono-nature-1", completed = true))
            put("fe-cat-m25", PuzzleStatus("mono-nature-1", completed = false, bestMs = 1000)) // 예전에 품
            put("fe-car-c20", PuzzleStatus("color-travel-1", completed = true))
            put("fe-bus-m10", PuzzleStatus("mono-travel-1", completed = false)) // 진행 중 → 안 셈
            put("daily-3", PuzzleStatus("daily", completed = true))
            put("r10-1", PuzzleStatus("random", completed = true))
        }
        val badges = Achievements.evaluate(
            statuses, bestStreak = 7,
            packCounts = mapOf("mono-nature-1" to 2, "color-travel-1" to 5),
            kindOf = mapOf("mono-nature-1" to "mono", "color-travel-1" to "color"),
        )
        assertEquals(5, badge(badges, BadgeKind.SOLVED, 10).progress)
        assertTrue(badge(badges, BadgeKind.FIRST, 1).unlocked)
        assertEquals(1, badge(badges, BadgeKind.DAILY, 7).progress)
        assertTrue(badge(badges, BadgeKind.STREAK, 7).unlocked)
        assertFalse(badge(badges, BadgeKind.STREAK, 30).unlocked)
        assertEquals(1, badge(badges, BadgeKind.COLOR, 10).progress)
        assertTrue(badge(badges, BadgeKind.BIG, 1).unlocked) // fe-cat-m25
        assertTrue(badge(badges, BadgeKind.PACK, 1).unlocked) // mono-nature-1 두 개 모두
        assertEquals(1, badge(badges, BadgeKind.ENDLESS, 10).progress)
    }
}
