package com.hyunnyApps.nonogram.ui.home

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.hyunnyApps.nonogram.AppContainer
import com.hyunnyApps.nonogram.NonogramApplication
import com.hyunnyApps.nonogram.core.Grid
import com.hyunnyApps.nonogram.core.daily.DailyCalendar
import com.hyunnyApps.nonogram.core.format.DailyOut
import com.hyunnyApps.nonogram.core.format.IndexOut
import com.hyunnyApps.nonogram.core.format.Localized
import com.hyunnyApps.nonogram.core.format.PackSummary
import com.hyunnyApps.nonogram.core.format.PuzzleOut
import com.hyunnyApps.nonogram.core.game.MarkCodec
import com.hyunnyApps.nonogram.data.DAILY
import com.hyunnyApps.nonogram.data.PlayerRepository
import com.hyunnyApps.nonogram.data.RANDOM
import com.hyunnyApps.nonogram.data.STARTER
import com.hyunnyApps.nonogram.data.STARTER_IDS
import com.hyunnyApps.nonogram.data.STARTER_TITLE
import com.hyunnyApps.nonogram.data.randomPuzzleId
import com.hyunnyApps.nonogram.data.dailyProgressId
import com.hyunnyApps.nonogram.data.themeRank
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class DailyItem(
    val puzzle: PuzzleOut,
    /** 데일리 dayIndex (진행 저장 키·연속 기록 기준) */
    val day: Long,
    val date: LocalDate,
    val completed: Boolean,
    val inProgress: Boolean,
)

/** 홈의 "이어서 그리기" */
data class ContinueItem(
    val puzzle: PuzzleOut,
    val source: String,
    /** 데일리면 그 날의 dayIndex */
    val day: Long?,
    /** 팩 안 번호(1부터). 데일리면 0 */
    val number: Int,
    val packTitle: Localized?,
    /** 칠한 칸 / 정답 칸 (0~1) */
    val fraction: Float,
)

data class PackItem(val summary: PackSummary, val completed: Int)

data class ThemeSection(val theme: String, val title: Localized, val packs: List<PackItem>, val puzzleCount: Int)

data class HomeUiState(
    val loading: Boolean = true,
    /** 콘텐츠를 읽지 못함 → 다시 시도 */
    val error: Boolean = false,
    val daily: DailyItem? = null,
    val continueItem: ContinueItem? = null,
    val streak: Int = 0,
    /** 어제 하루 놓쳐서 끊긴(지킬 수 있는) 연속 기록. 없으면 null */
    val streakLost: Int? = null,
    val hints: Int = 0,
    val completedTotal: Int = 0,
    val totalPuzzles: Int = 0,
    val tutorialSeen: Boolean = true,
    /** 첫 완성 이후 한 번 "매일 알림 받을까요?" 카드 */
    val showReminderCard: Boolean = false,
    val kind: String = KIND_MONO,
    val sections: List<ThemeSection> = emptyList(),
)

const val KIND_MONO = "mono"
const val KIND_COLOR = "color"

private data class PlayerSnapshot(
    val hints: Int,
    val streak: com.hyunnyApps.nonogram.core.daily.Streak,
    val tutorialSeen: Boolean,
    val reminderAsked: Boolean,
    val reminderOn: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val container: AppContainer) : ViewModel() {
    private val kind = MutableStateFlow(KIND_MONO)
    private val content = MutableStateFlow<Result<Triple<IndexOut, DailyOut, PackSummary>>?>(null)
    /** 화면이 다시 보일 때마다 갱신 → 앱을 켜 둔 채 날짜가 바뀌어도 오늘의 퍼즐이 바뀐다 */
    private val today = MutableStateFlow(container.today())

    private val player = combine(
        container.player.hints,
        container.player.streak,
        container.player.tutorialSeen,
        container.player.reminderAsked,
        container.player.reminderHour,
    ) { h, s, t, asked, hour -> PlayerSnapshot(h, s, t, asked, hour != null) }

    /** 마지막으로 연 퍼즐 → 아직 안 끝났으면 이어하기 카드 */
    private val continueItem = combine(container.player.lastPlayed, container.progress.statuses) { last, statuses -> last to statuses }
        .mapLatest { (last, statuses) ->
            val (source, id, day) = last ?: return@mapLatest null
            val key = if (source == DAILY && day != null) dailyProgressId(day) else id
            val status = statuses[key] ?: return@mapLatest null
            if (status.completed) return@mapLatest null
            runCatching {
                val ref = container.content.puzzle(source, id)
                val grid = Grid.fromRows(ref.puzzle.rows)
                val saved = container.progress.load(key)
                val marks = saved?.let { MarkCodec.decode(it.marks, grid.width * grid.height, maxOf(1, grid.colorCount)) }
                val target = grid.filledCount().coerceAtLeast(1)
                val filled = marks?.indices?.count { marks[it] > 0 && marks[it] == grid.cells[it] } ?: 0
                val packTitle = when (source) {
                    DAILY -> null
                    // 무한 모드: "무한 모드 #번호" 를 그대로
                    RANDOM -> ref.puzzle.title
                    STARTER -> STARTER_TITLE
                    else -> container.content.index().packs.firstOrNull { it.id == source }?.title
                }
                val number = if (source == DAILY || source == RANDOM) 0 else ref.position + 1
                ContinueItem(ref.puzzle, source, day, number, packTitle, filled.toFloat() / target)
            }.getOrNull()
        }

    val state: StateFlow<HomeUiState> = combine(
        combine(content, today, ::Pair), kind, container.progress.statuses, player, continueItem,
    ) { (result, today), kind, statuses, p, cont ->
        if (result == null) return@combine HomeUiState(loading = true, kind = kind)
        val (index, daily, starter) = result.getOrNull() ?: return@combine HomeUiState(loading = false, error = true, kind = kind)
        val todayIndex = DailyCalendar.dayIndex(LocalDate.parse(daily.epoch), today)
        val dailyPuzzle = daily.puzzles[DailyCalendar.puzzlePosition(todayIndex, daily.puzzles.size)]
        val dailyStatus = statuses[dailyProgressId(todayIndex)]
        val completedByPack = statuses.values.filter { it.everSolved }.groupingBy { it.source }.eachCount()
        val completedTotal = statuses.values.count { it.everSolved }
        // 입문 노트는 다른 팩 퍼즐의 모음이라 전체 퍼즐 수에는 더하지 않는다
        val starterSection = ThemeSection(STARTER, starter.title, listOf(PackItem(starter, STARTER_IDS.count { statuses[it]?.everSolved == true })), starter.count)
        val sections = index.packs
            .filter { it.kind == kind }
            .groupBy { it.theme }
            .toList()
            .sortedBy { (theme, _) -> themeRank(theme) }
            .map { (theme, packs) ->
                ThemeSection(
                    theme = theme,
                    title = packs.first().themeTitle,
                    packs = packs.sortedBy { it.volume }.map { PackItem(it, completedByPack[it.id] ?: 0) },
                    puzzleCount = packs.sumOf { it.count },
                )
            }
        HomeUiState(
            loading = false,
            daily = DailyItem(dailyPuzzle, todayIndex, today, dailyStatus?.completed == true, dailyStatus != null && !dailyStatus.completed),
            // 오늘의 데일리는 위 카드에서 이어할 수 있으므로 이어하기 카드에서 뺀다
            continueItem = cont?.takeIf { it.day != todayIndex },
            streak = p.streak.displayed(todayIndex),
            streakLost = if (p.streak.canRestore(todayIndex)) p.streak.current else null,
            hints = p.hints,
            completedTotal = completedTotal,
            totalPuzzles = index.packs.sumOf { it.count } + index.daily.days,
            tutorialSeen = p.tutorialSeen,
            showReminderCard = completedTotal >= 1 && !p.reminderAsked && !p.reminderOn,
            kind = kind,
            sections = if (kind == KIND_MONO) listOf(starterSection) + sections else sections,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            content.value = runCatching {
                val starter = container.content.starterSummary()
                Triple(container.content.index(), container.content.daily(), starter)
            }
                .onFailure { Log.e("HomeViewModel", "content load failed", it) }
        }
    }

    fun retry() {
        content.value = null
        load()
    }

    /** 화면이 보일 때마다: 날짜 갱신, 날짜가 바뀌었으면 무료 힌트 충전 */
    fun onResume() {
        val now = container.today()
        today.value = now
        viewModelScope.launch { container.player.refillHints(now.toEpochDay()) }
    }

    /** 무한 모드 시작: 이 크기의 다음 퍼즐 id 를 받아 연다 */
    fun startEndless(size: Int, open: (puzzleId: String) -> Unit) {
        viewModelScope.launch { open(randomPuzzleId(size, container.player.takeEndlessSeed(size))) }
    }

    fun selectKind(k: String) {
        kind.value = k
    }

    /** 보상형 광고 시청 완료 후 호출 */
    fun restoreStreak() {
        val daily = content.value?.getOrNull()?.second ?: return
        val todayIndex = DailyCalendar.dayIndex(LocalDate.parse(daily.epoch), container.today())
        container.appScope.launch { container.player.restoreStreak(todayIndex) }
    }

    /** 홈에서 힌트 충전 광고를 다 봤을 때 */
    fun onHintsEarned() {
        container.appScope.launch { container.player.addHints(PlayerRepository.REWARDED_HINTS) }
    }

    fun dismissReminderCard() {
        viewModelScope.launch { container.player.markReminderAsked() }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { HomeViewModel((this[APPLICATION_KEY] as NonogramApplication).container) }
        }
    }
}
