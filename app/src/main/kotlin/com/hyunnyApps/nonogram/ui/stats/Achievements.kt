package com.hyunnyApps.nonogram.ui.stats

import com.hyunnyApps.nonogram.data.DAILY
import com.hyunnyApps.nonogram.data.PuzzleStatus
import com.hyunnyApps.nonogram.data.RANDOM

enum class BadgeKind { FIRST, SOLVED, DAILY, STREAK, COLOR, BIG, PACK, ENDLESS }

/** 배지 하나. progress 가 goal 이상이면 받은 것 */
data class Badge(val kind: BadgeKind, val goal: Int, val progress: Int) {
    val unlocked: Boolean get() = progress >= goal
}

/**
 * 배지 (순수 계산, 단위 테스트 가능). 따로 저장하지 않고 진행 요약·연속 기록에서 매번 계산한다
 * → 기록이 바뀌면 자동으로 맞춰지고, 앱을 새로 깔아 기록을 복원해도 그대로 나온다.
 */
object Achievements {
    /** 큰 그림 배지 기준 (긴 변) */
    const val BIG_SIZE = 25

    private val SIZE_IN_ID = Regex("""-[mc](\d+)$""")

    /**
     * @param packCounts 팩 id → 퍼즐 수 (노트 한 권 배지)
     * @param kindOf 팩 id → "mono" / "color"
     */
    fun evaluate(
        statuses: Map<String, PuzzleStatus>,
        bestStreak: Int,
        packCounts: Map<String, Int>,
        kindOf: Map<String, String>,
    ): List<Badge> {
        val solved = statuses.filterValues { it.everSolved }
        val total = solved.size
        val daily = solved.values.count { it.source == DAILY }
        val color = solved.values.count { kindOf[it.source] == "color" }
        val endless = solved.values.count { it.source == RANDOM }
        // 팩 퍼즐 id 끝의 크기 (예: fe-dog-m15 → 15). 데일리 키(daily-<날짜>)에는 없어서 팩 퍼즐만 센다
        val big = solved.keys.count { id -> SIZE_IN_ID.find(id)?.groupValues?.get(1)?.toIntOrNull()?.let { it >= BIG_SIZE } == true }
        val solvedByPack = solved.values.groupingBy { it.source }.eachCount()
        val fullPacks = packCounts.count { (id, count) -> count > 0 && (solvedByPack[id] ?: 0) >= count }
        return listOf(
            Badge(BadgeKind.FIRST, 1, total),
            Badge(BadgeKind.SOLVED, 10, total),
            Badge(BadgeKind.SOLVED, 50, total),
            Badge(BadgeKind.SOLVED, 100, total),
            Badge(BadgeKind.SOLVED, 500, total),
            Badge(BadgeKind.DAILY, 7, daily),
            Badge(BadgeKind.DAILY, 30, daily),
            Badge(BadgeKind.STREAK, 3, bestStreak),
            Badge(BadgeKind.STREAK, 7, bestStreak),
            Badge(BadgeKind.STREAK, 30, bestStreak),
            Badge(BadgeKind.COLOR, 10, color),
            Badge(BadgeKind.BIG, 1, big),
            Badge(BadgeKind.PACK, 1, fullPacks),
            Badge(BadgeKind.ENDLESS, 10, endless),
        )
    }
}
