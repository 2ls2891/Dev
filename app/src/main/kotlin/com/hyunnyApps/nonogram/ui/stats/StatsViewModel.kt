package com.hyunnyApps.nonogram.ui.stats

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.hyunnyApps.nonogram.AppContainer
import com.hyunnyApps.nonogram.NonogramApplication
import com.hyunnyApps.nonogram.data.DAILY
import com.hyunnyApps.nonogram.data.RANDOM
import com.hyunnyApps.nonogram.core.daily.DailyCalendar
import com.hyunnyApps.nonogram.core.format.IndexOut
import com.hyunnyApps.nonogram.ui.home.KIND_COLOR
import com.hyunnyApps.nonogram.ui.home.KIND_MONO
import java.time.LocalDate

data class StatsUiState(
    val loading: Boolean = true,
    val monoSolved: Int = 0,
    val monoTotal: Int = 0,
    val colorSolved: Int = 0,
    val colorTotal: Int = 0,
    val dailySolved: Int = 0,
    val endlessSolved: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    /** 푼 퍼즐들의 최고 기록 평균 / 가장 빠른 기록 (푼 게 없으면 null) */
    val averageMs: Long? = null,
    val fastestMs: Long? = null,
    val badges: List<Badge> = emptyList(),
)

/** 기록 화면: 진행 요약(statuses)과 연속 기록에서 계산한다 */
class StatsViewModel(container: AppContainer) : ViewModel() {
    private val index = MutableStateFlow<IndexOut?>(null)
    private var epoch: LocalDate? = null

    val state: StateFlow<StatsUiState> = combine(index, container.progress.statuses, container.player.streak) { index, statuses, streak ->
        if (index == null) return@combine StatsUiState()
        val kindOf = index.packs.associate { it.id to it.kind }
        val solved = statuses.values.filter { it.everSolved }
        val times = solved.mapNotNull { it.bestMs }
        val todayIndex = epoch?.let { DailyCalendar.dayIndex(it, container.today()) } ?: 0
        StatsUiState(
            loading = false,
            monoSolved = solved.count { kindOf[it.source] == KIND_MONO },
            monoTotal = index.packs.filter { it.kind == KIND_MONO }.sumOf { it.count },
            colorSolved = solved.count { kindOf[it.source] == KIND_COLOR },
            colorTotal = index.packs.filter { it.kind == KIND_COLOR }.sumOf { it.count },
            dailySolved = solved.count { it.source == DAILY },
            endlessSolved = solved.count { it.source == RANDOM },
            currentStreak = streak.displayed(todayIndex),
            bestStreak = streak.best,
            averageMs = if (times.isEmpty()) null else times.sum() / times.size,
            fastestMs = times.minOrNull(),
            badges = Achievements.evaluate(statuses, streak.best, index.packs.associate { it.id to it.count }, kindOf),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    init {
        viewModelScope.launch {
            try {
                epoch = LocalDate.parse(container.content.daily().epoch)
                index.value = container.content.index()
            } catch (e: Exception) {
                Log.e("StatsViewModel", "content load failed", e)
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { StatsViewModel((this[APPLICATION_KEY] as NonogramApplication).container) }
        }
    }
}
