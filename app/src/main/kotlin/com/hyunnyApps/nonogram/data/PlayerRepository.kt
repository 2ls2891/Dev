package com.hyunnyApps.nonogram.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import com.hyunnyApps.nonogram.core.daily.Streak

private val Context.playerStore by preferencesDataStore(name = "player")

/** 마지막으로 연 퍼즐 (홈의 "이어하기"). 데일리면 그 날의 dayIndex 가 있다 */
data class LastPlayed(val source: String, val puzzleId: String, val day: Long?)

/**
 * 플레이어 상태: 힌트 개수, 데일리 연속 기록.
 * 힌트는 하루에 [DAILY_FREE_HINTS]개까지 무료로 채워지고, 보상형 광고 1회 시청마다 [REWARDED_HINTS]개 추가.
 */
class PlayerRepository(context: Context) {
    private val store = context.applicationContext.playerStore

    val hints: Flow<Int> = store.data.map { it[HINTS] ?: DAILY_FREE_HINTS }

    val streak: Flow<Streak> = store.data.map {
        Streak(it[STREAK_CURRENT] ?: 0, it[STREAK_BEST] ?: 0, it[STREAK_LAST_DAY])
    }

    /** 튜토리얼을 한 번이라도 열었는지 (첫 실행 시 자동으로 한 번만 보여준다) */
    val tutorialSeen: Flow<Boolean> = store.data.map { it[TUTORIAL_SEEN] == true }

    /** 마지막으로 연 퍼즐 (홈의 "이어하기") */
    val lastPlayed: Flow<LastPlayed?> = store.data.map { p ->
        val source = p[LAST_SOURCE]
        val id = p[LAST_ID]
        if (source != null && id != null) LastPlayed(source, id, p[LAST_DAY]) else null
    }

    suspend fun setLastPlayed(source: String, puzzleId: String, day: Long?) {
        store.edit {
            it[LAST_SOURCE] = source
            it[LAST_ID] = puzzleId
            if (day != null) it[LAST_DAY] = day else it.remove(LAST_DAY)
        }
    }

    val soundOn: Flow<Boolean> = store.data.map { it[SOUND] ?: true }
    val hapticOn: Flow<Boolean> = store.data.map { it[HAPTIC] ?: true }
    suspend fun setSound(on: Boolean) { store.edit { it[SOUND] = on } }
    suspend fun setHaptic(on: Boolean) { store.edit { it[HAPTIC] = on } }

    /** 줄을 다 칠하면 남은 칸 자동 ✕ (기본 켬) */
    val autoCross: Flow<Boolean> = store.data.map { it[AUTO_CROSS] ?: true }
    /** 틀린 칸을 바로 빨갛게 표시 (기본 끔) */
    val showMistakes: Flow<Boolean> = store.data.map { it[SHOW_MISTAKES] ?: false }
    suspend fun setAutoCross(on: Boolean) { store.edit { it[AUTO_CROSS] = on } }
    suspend fun setShowMistakes(on: Boolean) { store.edit { it[SHOW_MISTAKES] = on } }

    /** 매일 알림 시각 (0~23시). null 이면 꺼짐 */
    val reminderHour: Flow<Int?> = store.data.map { p -> p[REMINDER_HOUR]?.takeIf { it >= 0 } }
    /** 알림 제안 카드를 이미 보여줬는지 */
    val reminderAsked: Flow<Boolean> = store.data.map { it[REMINDER_ASKED] == true }

    suspend fun setReminderHour(hour: Int?) {
        store.edit { it[REMINDER_HOUR] = hour ?: -1; it[REMINDER_ASKED] = true }
    }

    suspend fun markReminderAsked() { store.edit { it[REMINDER_ASKED] = true } }

    /** 마지막으로 평점·리뷰를 요청한 날 (epochDay). 한 번도 안 했으면 null */
    val reviewAskedDay: Flow<Long?> = store.data.map { it[REVIEW_ASKED_DAY] }
    suspend fun setReviewAskedDay(epochDay: Long) { store.edit { it[REVIEW_ASKED_DAY] = epochDay } }

    /** 마지막 전면 광고 이후 완성한 퍼즐 수 (광고 빈도 규칙용) */
    val completionsSinceAd: Flow<Int> = store.data.map { it[COMPLETIONS_SINCE_AD] ?: 0 }
    suspend fun setCompletionsSinceAd(count: Int) { store.edit { it[COMPLETIONS_SINCE_AD] = count } }

    /** 끊긴 연속 기록을 지킨다 (어제 하루만 놓친 경우). 성공하면 true */
    suspend fun restoreStreak(todayIndex: Long): Boolean {
        var ok = false
        store.edit {
            val s = Streak(it[STREAK_CURRENT] ?: 0, it[STREAK_BEST] ?: 0, it[STREAK_LAST_DAY])
            if (s.canRestore(todayIndex)) {
                s.restored(todayIndex).lastDay?.let { day -> it[STREAK_LAST_DAY] = day }
                ok = true
            }
        }
        return ok
    }

    /** 기본(흑백) 퍼즐에서 칸을 칠하는 색 (ui.theme.InkOptions 의 순번) */
    val inkIndex: Flow<Int> = store.data.map { it[INK] ?: 0 }

    suspend fun setInk(index: Int) {
        store.edit { it[INK] = index }
    }

    /** 무한 모드: 이 크기에서 다음에 열 퍼즐 번호(seed)를 받고 하나 올린다 (1부터) */
    suspend fun takeEndlessSeed(size: Int): Long {
        var seed = 1L
        store.edit {
            val key = longPreferencesKey("endless_seed_$size")
            seed = it[key] ?: 1L
            it[key] = seed + 1
        }
        return seed
    }

    /** 무한 모드 퍼즐을 열었을 때 (다음 퍼즐로 넘어온 경우 포함): 다음 번호가 이 퍼즐 뒤가 되게 */
    suspend fun noteEndlessSeed(size: Int, seed: Long) {
        store.edit {
            val key = longPreferencesKey("endless_seed_$size")
            if ((it[key] ?: 1L) <= seed) it[key] = seed + 1
        }
    }

    /** 보상형 광고로 연 지난 데일리 (dayIndex) */
    val unlockedDays: Flow<Set<Long>> = store.data.map { p -> p[UNLOCKED_DAYS].orEmpty().mapNotNull { it.toLongOrNull() }.toSet() }

    suspend fun unlockDay(day: Long) {
        store.edit { it[UNLOCKED_DAYS] = it[UNLOCKED_DAYS].orEmpty() + day.toString() }
    }

    suspend fun markTutorialSeen() {
        store.edit { it[TUTORIAL_SEEN] = true }
    }

    /** 날짜가 바뀌었으면 무료 힌트를 채운다 (이미 그 이상이면 유지) */
    suspend fun refillHints(todayEpochDay: Long) {
        store.edit { refill(it, todayEpochDay) }
    }

    private fun refill(prefs: MutablePreferences, todayEpochDay: Long) {
        if (prefs[HINTS_REFILL_DAY] != todayEpochDay) {
            prefs[HINTS] = maxOf(prefs[HINTS] ?: DAILY_FREE_HINTS, DAILY_FREE_HINTS)
            prefs[HINTS_REFILL_DAY] = todayEpochDay
        }
    }

    /** 힌트 1개 사용 (앱을 켜 둔 채 날짜가 바뀌었으면 먼저 충전). 남은 게 없으면 false */
    suspend fun consumeHint(todayEpochDay: Long): Boolean {
        var ok = false
        store.edit {
            refill(it, todayEpochDay)
            val n = it[HINTS] ?: DAILY_FREE_HINTS
            if (n > 0) {
                it[HINTS] = n - 1
                ok = true
            }
        }
        return ok
    }

    suspend fun addHints(count: Int) {
        store.edit { it[HINTS] = ((it[HINTS] ?: DAILY_FREE_HINTS) + count).coerceAtMost(MAX_HINTS) }
    }

    suspend fun onDailyCleared(dayIndex: Long) {
        store.edit {
            val next = Streak(it[STREAK_CURRENT] ?: 0, it[STREAK_BEST] ?: 0, it[STREAK_LAST_DAY]).onDailyCleared(dayIndex)
            it[STREAK_CURRENT] = next.current
            it[STREAK_BEST] = next.best
            next.lastDay?.let { day -> it[STREAK_LAST_DAY] = day }
        }
    }

    companion object {
        const val DAILY_FREE_HINTS = 3
        const val REWARDED_HINTS = 3
        const val MAX_HINTS = 99

        private val HINTS = intPreferencesKey("hints")
        private val HINTS_REFILL_DAY = longPreferencesKey("hints_refill_day")
        private val STREAK_CURRENT = intPreferencesKey("streak_current")
        private val STREAK_BEST = intPreferencesKey("streak_best")
        private val STREAK_LAST_DAY = longPreferencesKey("streak_last_day")
        private val TUTORIAL_SEEN = booleanPreferencesKey("tutorial_seen")
        private val INK = intPreferencesKey("ink")
        private val LAST_SOURCE = stringPreferencesKey("last_source")
        private val LAST_ID = stringPreferencesKey("last_id")
        private val LAST_DAY = longPreferencesKey("last_day")
        private val UNLOCKED_DAYS = stringSetPreferencesKey("unlocked_days")
        private val SOUND = booleanPreferencesKey("sound")
        private val HAPTIC = booleanPreferencesKey("haptic")
        private val AUTO_CROSS = booleanPreferencesKey("auto_cross")
        private val SHOW_MISTAKES = booleanPreferencesKey("show_mistakes")
        private val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        private val REMINDER_ASKED = booleanPreferencesKey("reminder_asked")
        private val REVIEW_ASKED_DAY = longPreferencesKey("review_asked_day")
        private val COMPLETIONS_SINCE_AD = intPreferencesKey("completions_since_ad")
    }
}
