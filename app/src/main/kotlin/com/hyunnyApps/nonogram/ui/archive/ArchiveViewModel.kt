package com.hyunnyApps.nonogram.ui.archive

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
import com.hyunnyApps.nonogram.data.dailyProgressId
import com.hyunnyApps.nonogram.core.daily.DailyCalendar
import com.hyunnyApps.nonogram.core.format.DailyOut
import com.hyunnyApps.nonogram.core.format.PuzzleOut
import java.time.LocalDate

data class ArchiveDay(
    val day: Long,
    val date: LocalDate,
    val puzzle: PuzzleOut,
    val solved: Boolean,
    val inProgress: Boolean,
    /** 보상형 광고를 봐야 열리는 날 */
    val locked: Boolean,
)

data class ArchiveUiState(
    val loading: Boolean = true,
    val error: Boolean = false,
    val days: List<ArchiveDay> = emptyList(),
)

/**
 * 지난 데일리 목록 (어제부터 최근 [MAX_DAYS]일, 시작일 이전은 없음).
 * 최근 [FREE_DAYS]일은 무료, 그 전 날은 보상형 광고를 한 번 보면 영구히 열린다 (이미 시작했거나 푼 날은 열려 있음).
 * 지난 퍼즐을 풀어도 연속 기록에는 반영되지 않는다 (오늘의 퍼즐만 반영).
 */
class ArchiveViewModel(private val container: AppContainer) : ViewModel() {
    private val daily = MutableStateFlow<Result<DailyOut>?>(null)

    val state: StateFlow<ArchiveUiState> = combine(daily, container.progress.statuses, container.player.unlockedDays) { result, statuses, unlocked ->
        if (result == null) return@combine ArchiveUiState()
        val d = result.getOrNull() ?: return@combine ArchiveUiState(loading = false, error = true)
        val epoch = LocalDate.parse(d.epoch)
        val todayIndex = DailyCalendar.dayIndex(epoch, container.today())
        val first = maxOf(0L, todayIndex - MAX_DAYS)
        val days = (todayIndex - 1 downTo first).map { day ->
            val st = statuses[dailyProgressId(day)]
            ArchiveDay(
                day = day,
                date = epoch.plusDays(day),
                puzzle = d.puzzles[DailyCalendar.puzzlePosition(day, d.puzzles.size)],
                solved = st?.everSolved == true,
                inProgress = st != null && !st.completed,
                locked = todayIndex - day > FREE_DAYS && st == null && day !in unlocked,
            )
        }
        ArchiveUiState(loading = false, days = days)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArchiveUiState())

    init {
        viewModelScope.launch {
            daily.value = runCatching { container.content.daily() }.onFailure { Log.e("ArchiveViewModel", "daily load failed", it) }
        }
    }

    /** 보상형 광고 시청 완료 후 호출 */
    fun unlock(day: Long) {
        container.appScope.launch { container.player.unlockDay(day) }
    }

    companion object {
        const val MAX_DAYS = 60L
        const val FREE_DAYS = 7L

        val Factory = viewModelFactory {
            initializer { ArchiveViewModel((this[APPLICATION_KEY] as NonogramApplication).container) }
        }
    }
}
