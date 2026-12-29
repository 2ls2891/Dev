package com.hyunnyApps.nonogram.ui.game

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.hyunnyApps.nonogram.AppContainer
import com.hyunnyApps.nonogram.NonogramApplication
import com.hyunnyApps.nonogram.ads.RewardedState
import com.hyunnyApps.nonogram.data.DAILY
import com.hyunnyApps.nonogram.data.PlayerRepository
import com.hyunnyApps.nonogram.data.PuzzleLink
import com.hyunnyApps.nonogram.data.PuzzleProgress
import com.hyunnyApps.nonogram.data.PuzzleRef
import com.hyunnyApps.nonogram.data.RANDOM
import com.hyunnyApps.nonogram.data.dailyProgressId
import com.hyunnyApps.nonogram.data.parseRandomPuzzleId
import com.hyunnyApps.nonogram.core.Clue
import com.hyunnyApps.nonogram.core.Grid
import com.hyunnyApps.nonogram.core.daily.DailyCalendar
import com.hyunnyApps.nonogram.core.format.PuzzleOut
import com.hyunnyApps.nonogram.core.game.GameSession
import com.hyunnyApps.nonogram.core.game.Hint
import com.hyunnyApps.nonogram.core.game.Mark
import com.hyunnyApps.nonogram.core.game.MarkCodec
import java.time.LocalDate

/**
 * 보드 그리기에 필요한 스냅샷. 같은 세션(generation)에서 version 이 같으면 내용도 같다.
 * 다시 풀기로 세션을 새로 만들면 version 이 0부터 다시 시작하므로 generation 도 비교한다.
 */
class BoardUi(
    val marks: IntArray,
    val generation: Int,
    val version: Long,
    val rowDone: BooleanArray,
    val colDone: BooleanArray,
    /** 실수 표시가 켜져 있으면 칸별 실수 여부, 꺼져 있으면 null */
    val mistakes: BooleanArray? = null,
    /** 드래그가 덮고 있는 칸 수 (드래그 중이 아니면 0) */
    val strokeLength: Int = 0,
) {
    override fun equals(other: Any?) = other is BoardUi && generation == other.generation && version == other.version &&
        (mistakes != null) == (other.mistakes != null) && strokeLength == other.strokeLength

    override fun hashCode() = (generation * 31 + version.hashCode()) * 31 + strokeLength
}

data class GameUiState(
    val loading: Boolean = true,
    val error: Boolean = false,
    val puzzle: PuzzleOut? = null,
    val source: String = "",
    /** 팩 안 번호(0부터) */
    val position: Int = 0,
    val dailyDate: LocalDate? = null,
    /** 데일리를 연 날이 오늘인지 (지난 퍼즐이면 제목에 날짜를 보여준다) */
    val isTodayDaily: Boolean = false,
    val rowClues: List<Clue> = emptyList(),
    val colClues: List<Clue> = emptyList(),
    val board: BoardUi? = null,
    /** 현재 도구: 색 번호(1..C) 또는 Mark.CROSS */
    val tool: Int = 1,
    val colorCount: Int = 1,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val hints: Int = 0,
    val hintsUsed: Int = 0,
    val lastHint: Hint? = null,
    /** 드래그 중인 칸 (해당 행·열 강조용). 없으면 -1 */
    val activeCell: Int = -1,
    /** 마지막으로 만진 칸 (줄 단서 띠에 그 행·열 단서를 크게 보여준다). 없으면 -1 */
    val focusCell: Int = -1,
    /** 아직 한 퍼즐도 완성하지 않은 사용자 → 안내 문구 표시 */
    val firstTimer: Boolean = false,
    val rewardOfferVisible: Boolean = false,
    val rewardedReady: Boolean = false,
    /** "막혔나요?" 창 (틀린 칸 찾기·정답 보기) */
    val stuckVisible: Boolean = false,
    /** 설정에서 틀린 칸을 항상 보여주는 중 (틀린 칸 찾기가 필요 없음) */
    val alwaysShowMistakes: Boolean = false,
    /** 정답 보기로 완성함 */
    val revealed: Boolean = false,
    val elapsedMs: Long = 0,
    val completed: Boolean = false,
    /** 이번에 막 완성했는지 (완성 연출은 이때만 재생, 다시 열면 바로 결과 화면) */
    val justCompleted: Boolean = false,
    /** 완성한 뒤 이어서 풀 퍼즐 (안 푼 퍼즐이 없으면 null) */
    val next: PuzzleLink? = null,
    /** 이 퍼즐의 최고 기록 (푼 적 없으면 null) */
    val bestMs: Long? = null,
    /** 방금 푼 기록이 최고 기록을 갱신했는지 */
    val newRecord: Boolean = false,
)

/** 소리·진동·반짝임 등 화면 연출용 일회성 이벤트 */
sealed interface GameFeedback {
    /** 칸을 칠하거나 ✕ 표시함 */
    data class Painted(val cross: Boolean) : GameFeedback
    /** 이번 조작으로 새로 맞춘 줄 */
    data class LinesDone(val rows: List<Int>, val cols: List<Int>) : GameFeedback
    data object Completed : GameFeedback
}

sealed interface GameMessage {
    data class HintsGranted(val count: Int) : GameMessage
    data object AdNotReady : GameMessage
    data object NoMistakes : GameMessage
    data class MistakesShown(val count: Int) : GameMessage
}

/**
 * 게임 화면 ViewModel.
 * 규칙은 전부 core 의 GameSession 이 담당하고, 여기서는 상태 노출·저장·타이머·힌트/광고 흐름만 조율한다.
 */
class GameViewModel(
    savedState: SavedStateHandle,
    private val container: AppContainer,
    private val now: () -> Long = SystemClock::elapsedRealtime,
) : ViewModel() {
    private val source: String = checkNotNull(savedState[ARG_SOURCE])
    private val puzzleId: String = checkNotNull(savedState[ARG_PUZZLE_ID])
    /** 데일리를 연 날의 dayIndex (없으면 오늘) */
    private val argDay: Long = savedState[ARG_DAY] ?: NO_DAY

    /** 진행 저장 키: 팩 퍼즐은 퍼즐 id, 데일리는 날짜별 키 (load 에서 확정) */
    private var progressId: String = puzzleId
    /** 데일리면 이 판의 dayIndex */
    private var dailyDay: Long? = null

    private val _state = MutableStateFlow(GameUiState(source = source))
    val state: StateFlow<GameUiState> = _state.asStateFlow()

    private val _feedback = MutableSharedFlow<GameFeedback>(extraBufferCapacity = 32)
    val feedback: SharedFlow<GameFeedback> = _feedback.asSharedFlow()

    // 새로 맞춘 줄 판별용 (직전 조작 후 상태)
    private var doneRows = BooleanArray(0)
    private var doneCols = BooleanArray(0)

    private val _message = MutableStateFlow<GameMessage?>(null)
    /** 한 번 보여주고 consumeMessage() 로 지운다 */
    val message: StateFlow<GameMessage?> = _message.asStateFlow()

    private var session: GameSession? = null
    /** 세션을 새로 만들 때마다 증가 (BoardUi 비교용) */
    private var generation = 0
    private var ref: PuzzleRef? = null
    private var hintJob: Job? = null

    // 설정
    private var autoCross = true
    private var showMistakes = false

    // 타이머: 화면이 보이는 동안만 흐른다
    private var resumed = false
    private var accumulatedMs = 0L
    private var runningSince: Long? = null
    private var tickerJob: Job? = null

    // 저장
    private var saveJob: Job? = null
    private var savedVersion = 0L
    private var hasSavedProgress = false
    private var completedAtMs: Long? = null

    // 막혔을 때 (보상형 광고)
    /** 틀린 칸 찾기를 한 순간 틀려 있던 칸. 고치면 표시가 사라지고, 그 뒤 새로 틀린 칸은 표시하지 않는다 */
    private var checkedMistakes: BooleanArray? = null
    private var revealed = false

    init {
        viewModelScope.launch { load() }
        viewModelScope.launch { container.player.hints.collect { n -> _state.update { it.copy(hints = n) } } }
        viewModelScope.launch {
            container.progress.statuses.collect { st -> _state.update { it.copy(firstTimer = st.values.none { s -> s.everSolved }) } }
        }
        // 화면의 힌트 개수가 날짜 변경 전 값으로 남지 않도록 들어올 때 충전
        viewModelScope.launch { container.player.refillHints(container.today().toEpochDay()) }
        viewModelScope.launch {
            container.player.autoCross.collect { on ->
                autoCross = on
                session?.autoCross = on
            }
        }
        viewModelScope.launch {
            container.player.showMistakes.collect { on ->
                val changed = showMistakes != on
                showMistakes = on
                _state.update { it.copy(alwaysShowMistakes = on) }
                if (changed) publishBoard()
            }
        }
        viewModelScope.launch {
            container.rewarded.state.collect { s -> _state.update { it.copy(rewardedReady = s == RewardedState.READY) } }
        }
    }

    private suspend fun load() {
        try {
            val r = container.content.puzzle(source, puzzleId)
            var dailyDate: LocalDate? = null
            var isToday = false
            if (source == DAILY) {
                val epoch = LocalDate.parse(container.content.daily().epoch)
                val todayIndex = DailyCalendar.dayIndex(epoch, container.today())
                val day = argDay.takeIf { it != NO_DAY } ?: todayIndex
                dailyDay = day
                dailyDate = epoch.plusDays(day)
                isToday = day == todayIndex
                progressId = dailyProgressId(day)
            }
            val grid = Grid.fromRows(r.puzzle.rows)
            val saved = container.progress.load(progressId)?.takeIf { it.w == grid.width && it.h == grid.height }
            val marks = saved?.let { MarkCodec.decode(it.marks, grid.width * grid.height, maxOf(1, grid.colorCount)) }
            val s = GameSession(grid, marks).also { it.autoCross = autoCross }
            ref = r
            session = s
            accumulatedMs = saved?.elapsedMs ?: 0
            hasSavedProgress = saved != null
            completedAtMs = saved?.completedAtMs
            revealed = saved?.revealed == true
            savedVersion = s.version
            _state.update {
                it.copy(
                    loading = false,
                    puzzle = r.puzzle,
                    position = r.position,
                    dailyDate = dailyDate,
                    isTodayDaily = isToday,
                    bestMs = container.progress.statuses.value[progressId]?.bestMs,
                    rowClues = s.rowClues,
                    colClues = s.colClues,
                    colorCount = s.colorCount,
                    hintsUsed = saved?.hintsUsed ?: 0,
                    completed = saved?.completed == true,
                    revealed = revealed,
                    elapsedMs = accumulatedMs,
                )
            }
            publishBoard()
            snapshotDoneLines()
            if (resumed) startTimer()
            container.appScope.launch {
                container.player.setLastPlayed(source, puzzleId, dailyDay)
                parseRandomPuzzleId(puzzleId)?.takeIf { source == RANDOM }?.let { (size, seed) -> container.player.noteEndlessSeed(size, seed) }
            }
            // 다른 팩을 읽을 수도 있으므로 판을 먼저 보여준 뒤 찾는다. 못 찾아도 게임은 그대로 할 수 있다
            val next = runCatching { container.content.nextPuzzle(r, container.progress.loadedStatuses()) }
                .onFailure { Log.w(TAG, "next puzzle", it) }.getOrNull()
            _state.update { it.copy(next = next) }
        } catch (e: Exception) {
            Log.e(TAG, "load failed: $source/$puzzleId", e)
            _state.update { it.copy(loading = false, error = true) }
        }
    }

    private fun publishBoard() {
        val s = session ?: return
        _state.update {
            it.copy(
                board = BoardUi(
                    s.marksSnapshot(),
                    generation,
                    s.version,
                    BooleanArray(s.height) { r -> s.isRowSatisfied(r) },
                    BooleanArray(s.width) { c -> s.isColSatisfied(c) },
                    mistakesToShow(s),
                    s.strokeLength,
                ),
                canUndo = s.canUndo,
                canRedo = s.canRedo,
            )
        }
    }

    private fun mistakesToShow(s: GameSession): BooleanArray? {
        val checked = checkedMistakes
        return when {
            showMistakes -> BooleanArray(s.width * s.height) { i -> s.isMistake(i) }
            checked != null -> BooleanArray(s.width * s.height) { i -> checked[i] && s.isMistake(i) }
            else -> null
        }
    }

    // ---- 입력 ----

    private fun editable(): GameSession? = session?.takeIf { !_state.value.completed }

    fun selectTool(tool: Int) {
        val s = session ?: return
        if (tool == Mark.CROSS || tool in 1..s.colorCount) _state.update { it.copy(tool = tool) }
    }

    fun onStrokeStart(index: Int) {
        val s = editable() ?: return
        val before = s.markAt(index)
        s.beginStroke(index, _state.value.tool)
        _state.update { it.copy(activeCell = index, focusCell = index) }
        publishBoard()
        if (s.markAt(index) != before) _feedback.tryEmit(GameFeedback.Painted(s.markAt(index) == Mark.CROSS))
    }

    fun onStrokeMove(index: Int) {
        val s = editable() ?: return
        if (!s.isStroking) return
        val before = s.version
        s.extendStroke(index)
        if (_state.value.activeCell != index) _state.update { it.copy(activeCell = index, focusCell = index) }
        if (s.version != before) {
            publishBoard()
            _feedback.tryEmit(GameFeedback.Painted(_state.value.tool == Mark.CROSS))
        }
    }

    fun onStrokeEnd() {
        val s = editable() ?: return
        _state.update { it.copy(activeCell = -1) }
        if (s.endStroke()) afterChange() else publishBoard()
    }

    fun onStrokeCancel() {
        val s = session ?: return
        s.cancelStroke()
        _state.update { it.copy(activeCell = -1) }
        publishBoard()
    }

    fun undo() {
        if (editable()?.undo() == true) afterChange()
    }

    fun redo() {
        if (editable()?.redo() == true) afterChange()
    }

    private fun afterChange() {
        _state.update { it.copy(lastHint = null) }
        publishBoard()
        emitNewLines()
        checkCompleted()
        scheduleSave()
    }

    private fun snapshotDoneLines() {
        val b = _state.value.board ?: return
        doneRows = b.rowDone.copyOf()
        doneCols = b.colDone.copyOf()
    }

    /** 직전 조작으로 새로 맞춘 줄이 있으면 알린다 (완성 순간은 완성 연출이 대신한다) */
    private fun emitNewLines() {
        val b = _state.value.board ?: return
        val rows = b.rowDone.indices.filter { b.rowDone[it] && !doneRows.getOrElse(it) { false } }
        val cols = b.colDone.indices.filter { b.colDone[it] && !doneCols.getOrElse(it) { false } }
        snapshotDoneLines()
        if ((rows.isNotEmpty() || cols.isNotEmpty()) && session?.isSolved() != true) {
            _feedback.tryEmit(GameFeedback.LinesDone(rows, cols))
        }
    }

    // ---- 힌트 / 보상형 광고 ----

    fun requestHint() {
        val s = editable() ?: return
        if (hintJob?.isActive == true) return
        // 남은 칸이 없을 만큼 다 풀린 상태면 힌트를 쓰지 않는다
        if (s.findHint() == null) return
        hintJob = viewModelScope.launch {
            if (!container.player.consumeHint(container.today().toEpochDay())) {
                container.rewarded.preload()
                _state.update { it.copy(rewardOfferVisible = true) }
                return@launch
            }
            // 힌트를 차감하는 동안 판이 바뀌었을 수 있으므로 다시 찾는다. 없으면 돌려준다
            val hint = s.takeIf { it === session && !_state.value.completed }?.findHint()
            if (hint == null) {
                container.appScope.launch { container.player.addHints(1) }
                return@launch
            }
            s.setMark(hint.index, hint.mark)
            _state.update { it.copy(lastHint = hint, hintsUsed = it.hintsUsed + 1) }
            publishBoard()
            emitNewLines()
            checkCompleted()
            scheduleSave()
        }
    }

    fun dismissRewardOffer() = _state.update { it.copy(rewardOfferVisible = false) }

    /**
     * 광고 시청 완료 콜백 (화면에서 RewardedAdManager.show 의 onRewarded 로 연결)
     * @param useNow 힌트가 없어서 광고를 본 경우 받은 힌트 하나를 바로 쓴다 (미리 충전할 때는 false)
     */
    fun onRewardEarned(useNow: Boolean = true) {
        val grant = container.appScope.launch { container.player.addHints(PlayerRepository.REWARDED_HINTS) }
        _state.update { it.copy(rewardOfferVisible = false) }
        _message.value = GameMessage.HintsGranted(PlayerRepository.REWARDED_HINTS)
        if (!useNow) return
        viewModelScope.launch {
            grant.join()
            requestHint()
        }
    }

    // ---- 막혔을 때: 틀린 칸 찾기 / 정답 보기 (보상형 광고) ----

    fun openStuck() {
        if (editable() == null) return
        container.rewarded.preload()
        _state.update { it.copy(stuckVisible = true) }
    }

    fun dismissStuck() = _state.update { it.copy(stuckVisible = false) }

    /** 지금 틀린 칸이 있는지. 없으면 광고 없이 바로 알려준다 */
    fun hasMistakes(): Boolean {
        val s = editable() ?: return false
        return (0 until s.width * s.height).any(s::isMistake)
    }

    fun onNoMistakes() {
        _message.value = GameMessage.NoMistakes
    }

    fun onMistakeCheckEarned() {
        val s = editable() ?: return
        val checked = BooleanArray(s.width * s.height) { i -> s.isMistake(i) }
        checkedMistakes = checked
        publishBoard()
        _message.value = GameMessage.MistakesShown(checked.count { it })
    }

    /** 정답대로 채우고 완성한다. 최고 기록·연속 기록에는 넣지 않는다 */
    fun onRevealEarned() {
        val s = editable() ?: return
        val marks = s.marksSnapshot()
        for (i in marks.indices) {
            val answer = s.solution.cells[i]
            val mark = marks[i]
            if (answer != 0 && mark != answer) s.setMark(i, answer)
            else if (answer == 0 && mark > 0) s.setMark(i, Mark.CROSS)
        }
        revealed = true
        _state.update { it.copy(revealed = true) }
        publishBoard()
        checkCompleted()
    }

    fun onAdNotReady() {
        _message.value = GameMessage.AdNotReady
    }

    fun consumeMessage() {
        _message.value = null
    }

    // ---- 완료 ----

    private fun checkCompleted() {
        val s = session ?: return
        if (_state.value.completed || !s.isSolved()) return
        stopTimer()
        completedAtMs = System.currentTimeMillis()
        val elapsed = accumulatedMs
        val prevBest = container.progress.statuses.value[progressId]?.bestMs
        // 정답 보기로 완성한 판은 기록에 넣지 않는다
        val counts = !revealed
        _state.update {
            it.copy(
                completed = true, justCompleted = true, lastHint = null, activeCell = -1, elapsedMs = elapsed,
                bestMs = if (counts) minOf(prevBest ?: Long.MAX_VALUE, elapsed) else prevBest,
                newRecord = counts && prevBest != null && elapsed < prevBest,
            )
        }
        _feedback.tryEmit(GameFeedback.Completed)
        val day = dailyDay
        if (day != null && counts) {
            container.appScope.launch {
                val todayIndex = DailyCalendar.dayIndex(LocalDate.parse(container.content.daily().epoch), container.today())
                // 오늘의 데일리를 푼 경우에만 연속 기록에 반영
                if (day == todayIndex) container.player.onDailyCleared(todayIndex)
            }
        }
        saveNow()
    }

    fun restart() {
        val r = ref ?: return
        val fresh = GameSession(Grid.fromRows(r.puzzle.rows)).also { it.autoCross = autoCross }
        // 예약된 저장이 지운 뒤에 옛 내용을 다시 쓰지 않도록 취소
        saveJob?.cancel()
        session = fresh
        generation++
        accumulatedMs = 0
        savedVersion = fresh.version
        completedAtMs = null
        revealed = false
        checkedMistakes = null
        _state.update { it.copy(completed = false, justCompleted = false, revealed = false, elapsedMs = 0, hintsUsed = 0, lastHint = null, newRecord = false, focusCell = -1) }
        publishBoard()
        snapshotDoneLines()
        if (resumed) startTimer()
        container.appScope.launch { container.progress.reset(progressId) }
        hasSavedProgress = false
    }

    // ---- 생명주기 / 타이머 ----

    fun onResume() {
        resumed = true
        startTimer()
    }

    fun onPause() {
        resumed = false
        stopTimer()
        saveNow()
    }

    private fun startTimer() {
        if (session == null || _state.value.completed || runningSince != null) return
        runningSince = now()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                _state.update { it.copy(elapsedMs = currentElapsed()) }
                delay(1000)
            }
        }
    }

    private fun stopTimer() {
        runningSince?.let { accumulatedMs += now() - it }
        runningSince = null
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun currentElapsed() = accumulatedMs + (runningSince?.let { now() - it } ?: 0)

    // ---- 저장 ----

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(400)
            saveNow()
        }
    }

    /** 앱 범위 코루틴에서 저장 → 화면이 닫혀도 끝까지 쓴다 */
    private fun saveNow() {
        val s = session ?: return
        val st = _state.value
        // 아무 것도 안 하고 나간 퍼즐은 파일을 만들지 않는다
        if (s.version == savedVersion && !hasSavedProgress) return
        savedVersion = s.version
        hasSavedProgress = true
        val progress = PuzzleProgress(
            w = s.width,
            h = s.height,
            marks = MarkCodec.encode(s.marksSnapshot()),
            elapsedMs = currentElapsed(),
            hintsUsed = st.hintsUsed,
            completed = st.completed,
            completedAtMs = completedAtMs,
            revealed = revealed,
        )
        val id = progressId
        val home = ref?.home ?: source
        container.appScope.launch { container.progress.save(id, home, progress) }
    }

    override fun onCleared() {
        stopTimer()
        saveNow()
    }

    companion object {
        const val ARG_SOURCE = "source"
        const val ARG_PUZZLE_ID = "puzzleId"
        const val ARG_DAY = "day"
        /** 데일리가 아니거나 날짜를 넘기지 않음 */
        const val NO_DAY = Long.MIN_VALUE
        private const val TAG = "GameViewModel"

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as NonogramApplication
                GameViewModel(createSavedStateHandle(), app.container)
            }
        }
    }
}
