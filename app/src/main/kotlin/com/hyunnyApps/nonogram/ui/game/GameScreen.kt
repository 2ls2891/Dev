package com.hyunnyApps.nonogram.ui.game

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import java.time.format.DateTimeFormatter
import androidx.compose.runtime.mutableIntStateOf
import com.hyunnyApps.nonogram.ui.components.Highlighted
import com.hyunnyApps.nonogram.ui.components.sharePicture
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hyunnyApps.nonogram.R
import com.hyunnyApps.nonogram.ui.components.TopSafeInsets
import com.hyunnyApps.nonogram.ads.InterstitialAdManager
import com.hyunnyApps.nonogram.ads.RewardedAdManager
import com.hyunnyApps.nonogram.review.ReviewPrompter
import com.hyunnyApps.nonogram.core.game.Mark
import com.hyunnyApps.nonogram.data.DAILY
import com.hyunnyApps.nonogram.data.RANDOM
import com.hyunnyApps.nonogram.data.PlayerRepository
import com.hyunnyApps.nonogram.data.PuzzleLink
import com.hyunnyApps.nonogram.feedback.Sfx
import com.hyunnyApps.nonogram.feedback.SoundManager
import com.hyunnyApps.nonogram.ui.components.LevelTag
import com.hyunnyApps.nonogram.ui.components.PaperCard
import com.hyunnyApps.nonogram.ui.components.PixelArt
import com.hyunnyApps.nonogram.ui.components.PixelIcon
import com.hyunnyApps.nonogram.ui.components.PixelIcons
import com.hyunnyApps.nonogram.ui.components.RulesContent
import com.hyunnyApps.nonogram.ui.components.Stamp
import com.hyunnyApps.nonogram.ui.components.StickerButton
import com.hyunnyApps.nonogram.ui.components.StickerStyle
import com.hyunnyApps.nonogram.ui.components.formatElapsed
import com.hyunnyApps.nonogram.ui.components.parseHexColor
import com.hyunnyApps.nonogram.ui.components.text
import com.hyunnyApps.nonogram.ui.theme.HandFont
import com.hyunnyApps.nonogram.ui.theme.LocalBoardColors
import com.hyunnyApps.nonogram.ui.theme.LocalNoteColors

private val hand18 get() = TextStyle(fontFamily = HandFont, fontSize = 18.sp, lineHeight = 20.sp)
private val hand22 get() = TextStyle(fontFamily = HandFont, fontSize = 22.sp, lineHeight = 24.sp)
private val toolText get() = TextStyle(fontFamily = HandFont, fontSize = 20.sp)

/** 이 크기 이상이거나 한 줄 단서가 이만큼 많으면 "큰 판" (줄 단서 띠·확대 버튼) */
private const val BIG_BOARD_SIZE = 20
private const val BIG_BOARD_CLUES = 8

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(
    rewarded: RewardedAdManager,
    interstitial: InterstitialAdManager,
    review: ReviewPrompter,
    sound: SoundManager,
    hapticEnabled: Boolean,
    onBack: () -> Unit,
    onOpenPuzzle: (source: String, puzzleId: String) -> Unit,
    viewModel: GameViewModel = viewModel(factory = GameViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val activity = LocalActivity.current
    val haptic = LocalHapticFeedback.current
    val hapticOn by rememberUpdatedState(hapticEnabled)
    var showRules by rememberSaveable { mutableStateOf(false) }

    // 줄 완성 형광펜 효과
    var flashRows by remember { mutableStateOf(emptySet<Int>()) }
    var flashCols by remember { mutableStateOf(emptySet<Int>()) }
    val flashAnim = remember { Animatable(1f) }
    var flashKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(flashKey) {
        if (flashKey > 0) {
            flashAnim.snapTo(0f)
            flashAnim.animateTo(1f, tween(700, easing = LinearEasing))
        }
    }

    // 소리·진동
    LaunchedEffect(viewModel) {
        viewModel.feedback.collect { f ->
            when (f) {
                is GameFeedback.Painted -> {
                    sound.play(if (f.cross) Sfx.CROSS else Sfx.PENCIL)
                    if (hapticOn) haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                }
                is GameFeedback.LinesDone -> {
                    sound.play(Sfx.LINE)
                    if (hapticOn) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    flashRows = f.rows.toSet()
                    flashCols = f.cols.toSet()
                    flashKey++
                }
                GameFeedback.Completed -> {
                    interstitial.onPuzzleCompleted()
                    sound.play(Sfx.COMPLETE)
                    if (hapticOn) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
        }
    }

    // 화면이 보일 때만 타이머가 흐르고, 가려질 때 저장한다
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onResume()
                Lifecycle.Event.ON_PAUSE -> viewModel.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val grantedText = pluralStringResource(R.plurals.reward_granted, PlayerRepository.REWARDED_HINTS, PlayerRepository.REWARDED_HINTS)
    val notReadyText = stringResource(R.string.reward_not_ready)
    val noMistakesText = stringResource(R.string.no_mistakes)
    val resources = LocalResources.current
    val snackbarScope = rememberCoroutineScope()
    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        val text = when (m) {
            is GameMessage.HintsGranted -> grantedText
            GameMessage.AdNotReady -> notReadyText
            GameMessage.NoMistakes -> noMistakesText
            is GameMessage.MistakesShown -> resources.getQuantityString(R.plurals.mistakes_shown, m.count, m.count)
        }
        // 메시지를 비우면 이 효과가 다시 시작되며 취소되므로, 표시는 화면 범위 코루틴에서 한다
        snackbarScope.launch { snackbar.showSnackbar(text) }
        viewModel.consumeMessage()
    }

    /** 보상형 광고: 다 본 뒤 광고가 닫히면 보상 (화면이 다시 보일 때 결과가 보이도록) */
    fun watchAd(onEarned: () -> Unit) {
        var earned = false
        val shown = activity != null && rewarded.show(activity, onRewarded = { earned = true }, onClosed = { if (earned) onEarned() })
        if (!shown) viewModel.onAdNotReady()
    }

    Box(Modifier.fillMaxSize().windowInsetsPadding(TopSafeInsets)) {
        Column(Modifier.fillMaxSize()) {
            GameTopBar(state, onBack, onStuck = viewModel::openStuck) { showRules = true }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = LocalNoteColors.current.ink)
                    state.error -> Text(stringResource(R.string.error_load), Modifier.align(Alignment.Center))
                    // 결과 화면을 떠날 때(목록으로·다음 퍼즐)가 전면 광고 자리: 먼저 이동하고, 빈도 규칙에 맞으면 그 위에 광고.
                    // 광고를 띄우지 않았을 때만 평점·리뷰 요청 (둘이 겹치지 않게)
                    state.completed -> CompletedContent(
                        state, sound, viewModel::restart,
                        onBack = {
                            onBack()
                            if (!interstitial.showIfDue(activity)) review.maybeAsk(activity)
                        },
                    ) { next ->
                        onOpenPuzzle(next.source, next.puzzleId)
                        if (!interstitial.showIfDue(activity)) review.maybeAsk(activity)
                    }
                    else -> PlayContent(
                        state, viewModel,
                        // 힌트가 없을 때(바로 1개 사용) 또는 미리 충전할 때 광고
                        onMoreHints = { useNow -> watchAd { viewModel.onRewardEarned(useNow) } },
                        flash = if (flashAnim.value < 1f) LineFlash(flashRows, flashCols, flashAnim.value) else null,
                    )
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    if (showRules) {
        ModalBottomSheet(onDismissRequest = { showRules = false }, containerColor = LocalNoteColors.current.card) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
                Text(stringResource(R.string.rules_title), style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(16.dp))
                RulesContent(includeColor = state.puzzle?.kind == "color")
            }
        }
    }

    if (state.rewardOfferVisible) {
        AlertDialog(
            onDismissRequest = viewModel::dismissRewardOffer,
            containerColor = LocalNoteColors.current.card,
            icon = { PixelIcon(PixelIcons.Bulb, size = 36.dp) },
            title = { Text(stringResource(R.string.reward_title), style = MaterialTheme.typography.headlineSmall) },
            text = { Text(pluralStringResource(R.plurals.reward_text, PlayerRepository.REWARDED_HINTS, PlayerRepository.REWARDED_HINTS)) },
            confirmButton = {
                // 광고가 준비된 뒤에만 누를 수 있다
                StickerButton(
                    stringResource(if (state.rewardedReady) R.string.reward_watch else R.string.reward_loading),
                    enabled = state.rewardedReady,
                    onClick = {
                        val shown = activity != null && rewarded.show(activity, onRewarded = viewModel::onRewardEarned)
                        viewModel.dismissRewardOffer()
                        if (!shown) viewModel.onAdNotReady()
                    },
                    height = 46.dp,
                    modifier = Modifier.width(170.dp),
                )
            },
            dismissButton = { TextButton(onClick = viewModel::dismissRewardOffer) { Text(stringResource(R.string.cancel), color = LocalNoteColors.current.inkSoft) } },
        )
    }

    if (state.stuckVisible) {
        AlertDialog(
            onDismissRequest = viewModel::dismissStuck,
            containerColor = LocalNoteColors.current.card,
            icon = { PixelIcon(PixelIcons.Magnifier, size = 36.dp) },
            title = { Text(stringResource(R.string.stuck_title), style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.stuck_text))
                    // 설정에서 틀린 칸을 항상 보여주는 중이면 필요 없다
                    if (!state.alwaysShowMistakes) {
                        StickerButton(
                            stringResource(R.string.stuck_check),
                            onClick = {
                                viewModel.dismissStuck()
                                // 틀린 칸이 없으면 광고 없이 알려준다
                                if (viewModel.hasMistakes()) watchAd(viewModel::onMistakeCheckEarned) else viewModel.onNoMistakes()
                            },
                            style = StickerStyle.Plain, icon = PixelIcons.Play, height = 46.dp, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    StickerButton(
                        stringResource(R.string.stuck_reveal),
                        onClick = {
                            viewModel.dismissStuck()
                            watchAd(viewModel::onRevealEarned)
                        },
                        icon = PixelIcons.Play, height = 46.dp, modifier = Modifier.fillMaxWidth(),
                    )
                    Text(stringResource(R.string.stuck_reveal_note), style = MaterialTheme.typography.bodySmall, color = LocalNoteColors.current.inkSoft)
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = viewModel::dismissStuck) { Text(stringResource(R.string.cancel), color = LocalNoteColors.current.inkSoft) } },
        )
    }
}

@Composable
private fun IconSpot(art: PixelArt, label: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = label, onClick = onClick), contentAlignment = Alignment.Center) {
        PixelIcon(art, size = 22.dp)
    }
}

@Composable
private fun GameTopBar(state: GameUiState, onBack: () -> Unit, onStuck: () -> Unit, onHelp: () -> Unit) {
    val note = LocalNoteColors.current
    val p = state.puzzle
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        IconSpot(PixelIcons.Back, stringResource(R.string.back), onBack)
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            if (p != null) {
                Text(
                    when {
                        state.completed -> p.title.text()
                        state.source == DAILY && !state.isTodayDaily && state.dailyDate != null ->
                            state.dailyDate.format(DateTimeFormatter.ofPattern(stringResource(R.string.date_pattern), LocalConfiguration.current.locales[0]))
                        state.source == DAILY -> stringResource(R.string.home_daily_title)
                        // 무한 모드는 이름이 "무한 모드 #번호" 라 미리 보여줘도 된다
                        state.source == RANDOM -> p.title.text()
                        else -> stringResource(R.string.game_puzzle_number, state.position + 1)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = note.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LevelTag(p.difficulty.level)
                    // 큰 글꼴·좁은 화면에서 "15×13"이 두 줄로 갈라지지 않게
                    Text(
                        stringResource(R.string.size_format, p.w, p.h), style = hand18, color = note.inkSoft, maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = hand18.fontSize, stepSize = 0.5.sp),
                    )
                }
            }
        }
        PixelIcon(PixelIcons.Clock, size = 18.dp, tint = note.inkSoft)
        Spacer(Modifier.width(4.dp))
        Text(formatElapsed(state.elapsedMs), style = hand22, color = note.ink)
        Spacer(Modifier.width(2.dp))
        if (p != null && !state.completed) IconSpot(PixelIcons.Magnifier, stringResource(R.string.stuck_title), onStuck)
        IconSpot(PixelIcons.Help, stringResource(R.string.help), onHelp)
    }
}

@Composable
private fun PlayContent(state: GameUiState, viewModel: GameViewModel, onMoreHints: (useNow: Boolean) -> Unit, flash: LineFlash?) {
    val puzzle = state.puzzle ?: return
    val board = state.board ?: return
    val boardColors = LocalBoardColors.current
    val isColor = puzzle.kind == "color"
    val palette = remember(puzzle.id) { puzzle.palette.map(::parseHexColor) }
    // 큰 판: 단서가 작아지므로 현재 줄 단서 띠와 확대/전체 보기 버튼을 보여준다
    val big = remember(puzzle.id) {
        maxOf(puzzle.w, puzzle.h) >= BIG_BOARD_SIZE ||
            maxOf(state.rowClues.maxOfOrNull { it.size } ?: 0, state.colClues.maxOfOrNull { it.size } ?: 0) >= BIG_BOARD_CLUES
    }
    var zoomToggle by rememberSaveable(puzzle.id) { mutableIntStateOf(0) }
    var zoomed by remember(puzzle.id) { mutableStateOf(false) }
    val description = stringResource(R.string.board_description, puzzle.w, puzzle.h)
    val lineBar: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            LineClueBar(
                cell = state.focusCell,
                columns = puzzle.w,
                rowClues = state.rowClues,
                colClues = state.colClues,
                rowDone = board.rowDone,
                colDone = board.colDone,
                palette = palette,
                isColor = isColor,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            StickerButton(
                stringResource(if (zoomed) R.string.zoom_fit else R.string.zoom_in), { zoomToggle++ },
                style = StickerStyle.Plain, height = 40.dp, textStyle = hand18,
                modifier = Modifier.width(104.dp),
            )
        }
    }
    val boardView: @Composable (Modifier) -> Unit = { modifier ->
        BoardView(
            puzzleKey = puzzle.id,
            columns = puzzle.w,
            rows = puzzle.h,
            rowClues = state.rowClues,
            colClues = state.colClues,
            board = board,
            palette = palette,
            isColor = isColor,
            highlight = state.lastHint,
            // 큰 판은 손을 뗀 뒤에도 마지막 칸의 행·열을 강조해 위 단서 띠와 이어지게 한다
            activeCell = if (state.activeCell >= 0 || !big) state.activeCell else state.focusCell,
            enabled = !state.completed,
            onStrokeStart = viewModel::onStrokeStart,
            onStrokeMove = viewModel::onStrokeMove,
            onStrokeEnd = viewModel::onStrokeEnd,
            onStrokeCancel = viewModel::onStrokeCancel,
            modifier = modifier,
            flash = flash,
            zoomToggle = zoomToggle,
            description = description,
            onZoomedChange = { zoomed = it },
            maxClueFraction = if (big) BoardGeometry.BIG_BOARD_CLUE_FRACTION else BoardGeometry.MAX_CLUE_FRACTION,
        )
    }
    val toolbar: @Composable (Modifier, Boolean) -> Unit = { modifier, wrapColors ->
        GameToolbar(
            tool = state.tool,
            colors = if (isColor) palette else listOf(boardColors.monoFill),
            isColor = isColor,
            canUndo = state.canUndo,
            canRedo = state.canRedo,
            hints = state.hints,
            onTool = viewModel::selectTool,
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            onHint = viewModel::requestHint,
            onMoreHints = onMoreHints,
            modifier = modifier,
            wrapColors = wrapColors,
        )
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val panelWidth = GameLayout.sidePanelWidth(maxWidth)
        if (GameLayout.useSidePanel(maxWidth, maxHeight)) {
            // 가로로 넓은 화면: 보드 | 조작부
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    boardView(Modifier.weight(1f, fill = false).fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 12.dp))
                }
                SidePanel(panelWidth) {
                    if (big) lineBar(Modifier.fillMaxWidth())
                    Column {
                        StatusStrip(board, Modifier.fillMaxWidth())
                        CoachNote(state, board, Modifier.padding(top = 10.dp))
                    }
                    toolbar(Modifier.fillMaxWidth(), true)
                }
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                // 보드 + 진행 상황을 남는 공간의 가운데에 둔다
                BoardWithNote(
                    Modifier.weight(1f).fillMaxWidth(),
                    note = { CoachNote(state, board, Modifier.widthIn(max = GameLayout.ControlsMaxWidth).fillMaxWidth().padding(horizontal = 20.dp).padding(top = 10.dp)) },
                ) {
                    if (big) lineBar(Modifier.widthIn(max = GameLayout.ControlsMaxWidth).fillMaxWidth().padding(horizontal = 16.dp))
                    boardView(Modifier.weight(1f, fill = false).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp))
                    StatusStrip(board, Modifier.widthIn(max = GameLayout.ControlsMaxWidth).fillMaxWidth().padding(horizontal = 20.dp))
                }
                toolbar(Modifier.widthIn(max = GameLayout.ControlsMaxWidth).fillMaxWidth().padding(horizontal = 16.dp), false)
                // 하단 배너와 조작 버튼 사이 여백 (오클릭 방지)
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

/** 옆 배치의 오른쪽 패널. 높이가 모자라면 스크롤, 남으면 세로 가운데 */
@Composable
private fun SidePanel(width: Dp, content: @Composable () -> Unit) {
    Box(Modifier.width(width).fillMaxHeight(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { content() }
    }
}

/**
 * 보드 묶음 아래에 안내 메모를 붙여 함께 세로 가운데에 둔다.
 * 보드를 줄여야만 메모가 들어가는 작은 화면에서는 메모를 놓지 않는다.
 */
@Composable
private fun BoardWithNote(modifier: Modifier, note: @Composable () -> Unit, board: @Composable ColumnScope.() -> Unit) {
    Layout(
        contents = listOf({ Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, content = board) }, note),
        modifier = modifier,
    ) { (boardParts, noteParts), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val b = boardParts.first().measure(loose)
        val n = noteParts.firstOrNull()?.measure(loose.copy(maxHeight = Constraints.Infinity))?.takeIf { b.height + it.height <= constraints.maxHeight }
        layout(constraints.maxWidth, constraints.maxHeight) {
            val top = (constraints.maxHeight - b.height - (n?.height ?: 0)) / 2
            b.placeRelative((constraints.maxWidth - b.width) / 2, top)
            n?.placeRelative((constraints.maxWidth - n.width) / 2, top + b.height)
        }
    }
}

@Composable
private fun StatusStrip(board: BoardUi, modifier: Modifier) {
    val total = board.rowDone.size + board.colDone.size
    val done = board.rowDone.count { it } + board.colDone.count { it }
    Text(
        stringResource(R.string.game_lines_done, done, total),
        style = hand18,
        color = LocalNoteColors.current.inkSoft,
        textAlign = TextAlign.End,
        modifier = modifier,
    )
}

/**
 * 첫 사용자 안내 메모. 빈 판에서만 보인다.
 * 칠하기 시작해 사라진 뒤에도 자리는 남긴다 → 드래그하는 중에 보드·버튼이 움직여 엉뚱한 칸을 누르지 않게.
 */
@Composable
private fun CoachNote(state: GameUiState, board: BoardUi, modifier: Modifier) {
    val empty = board.marks.none { it != 0 }
    // 칠하던 판을 이어서 열었으면 처음부터 자리를 두지 않는다 (다시 풀기를 하면 새로 판단)
    val startedEmpty = remember(state.puzzle?.id, board.generation) { empty }
    if (!state.firstTimer || !startedEmpty) return
    val note = LocalNoteColors.current
    PaperCard(
        modifier = if (empty) modifier else modifier.alpha(0f).clearAndSetSemantics {},
        tape = true, rotation = -0.8f, color = Color(0xFFFFF7CC).takeIf { note.ink.luminanceIsDark() } ?: note.card,
    ) {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                AnnotatedString.fromHtml(stringResource(R.string.game_coach)),
                style = MaterialTheme.typography.bodyMedium,
                color = if (note.ink.luminanceIsDark()) Color(0xFF26304F) else note.ink,
            )
            val p = state.puzzle
            if (p != null && maxOf(p.w, p.h) >= 20) {
                Text(stringResource(R.string.game_coach_zoom), style = MaterialTheme.typography.bodySmall, color = note.inkSoft)
            }
        }
    }
}

/** 잉크색이 어두우면(라이트 모드) true */
private fun Color.luminanceIsDark(): Boolean = (0.299f * red + 0.587f * green + 0.114f * blue) < 0.5f

@Composable
private fun GameToolbar(
    tool: Int,
    colors: List<Color>,
    isColor: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    hints: Int,
    onTool: (Int) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onHint: () -> Unit,
    /** 광고 보고 힌트 받기 (true: 받은 힌트 하나를 바로 사용) */
    onMoreHints: (useNow: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    /** true: 색이 많으면 줄바꿈 (좁은 옆 패널), false: 한 줄 가로 스크롤 */
    wrapColors: Boolean = false,
) {
    val note = LocalNoteColors.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (isColor) {
            // 컬러 퍼즐: 색연필 고르기 + 빈칸 표시
            val swatches: @Composable () -> Unit = {
                colors.forEachIndexed { i, color ->
                    val selected = tool == i + 1
                    Box(
                        Modifier.size(48.dp)
                            .offset(y = if (selected) (-4).dp else 0.dp)
                            .clip(CircleShape)
                            .border(if (selected) 3.dp else 2.dp, note.ink, CircleShape)
                            .clickable(onClickLabel = stringResource(R.string.game_tool_fill)) { onTool(i + 1) }
                            .padding(5.dp).clip(CircleShape).background(color),
                    )
                }
                StickerButton(
                    stringResource(R.string.game_tool_cross), { onTool(Mark.CROSS) },
                    style = if (tool == Mark.CROSS) StickerStyle.Highlight else StickerStyle.Plain,
                    selected = tool == Mark.CROSS, icon = PixelIcons.Cross, height = 46.dp, textStyle = toolText,
                    modifier = Modifier.width(140.dp),
                )
            }
            if (wrapColors) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), itemVerticalAlignment = Alignment.CenterVertically) { swatches() }
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { swatches() }
            }
        } else {
            // 흑백 퍼즐: 칠하기 / 빈칸 표시 (고른 쪽은 형광펜 + 눌린 상태)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StickerButton(
                    stringResource(R.string.game_tool_fill), { onTool(1) },
                    style = if (tool == 1) StickerStyle.Highlight else StickerStyle.Plain,
                    selected = tool == 1, icon = PixelIcons.Square, height = 50.dp, textStyle = toolText,
                    modifier = Modifier.weight(1f),
                )
                StickerButton(
                    stringResource(R.string.game_tool_cross), { onTool(Mark.CROSS) },
                    style = if (tool == Mark.CROSS) StickerStyle.Highlight else StickerStyle.Plain,
                    selected = tool == Mark.CROSS, icon = PixelIcons.Cross, height = 50.dp, textStyle = toolText,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        // 폭이 좁으면(폴드 커버 등) 힌트는 숫자만. 휴대폰 폭에서는 되돌리기·다시 하기를 아이콘만 두어
        // 힌트·광고 충전 버튼 글자가 잘리지 않게 한다 (태블릿 등 넓으면 글자까지)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val narrow = maxWidth < 340.dp
            val compact = maxWidth < 480.dp
            val undoWeight = if (compact) 0.7f else 1f
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StickerButton(stringResource(R.string.game_undo), onUndo, style = StickerStyle.Plain, icon = PixelIcons.Undo, enabled = canUndo, height = 44.dp, textStyle = toolText, iconOnly = compact, modifier = Modifier.weight(undoWeight))
                StickerButton(stringResource(R.string.game_redo), onRedo, style = StickerStyle.Plain, icon = PixelIcons.Redo, enabled = canRedo, height = 44.dp, textStyle = toolText, iconOnly = compact, modifier = Modifier.weight(undoWeight))
                val reward = PlayerRepository.REWARDED_HINTS
                val moreLabel = pluralStringResource(R.plurals.hint_more_desc, reward, reward)
                if (hints > 0) {
                    val hintLabel = stringResource(R.string.game_hint) + " $hints"
                    StickerButton(
                        if (narrow) "$hints" else hintLabel, onHint,
                        style = StickerStyle.Plain, icon = PixelIcons.Bulb, height = 44.dp, textStyle = toolText,
                        modifier = Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = hintLabel },
                    )
                }
                // 힌트가 없으면 이 버튼 하나(광고 보고 받아 바로 사용), 있으면 옆에 미리 충전 버튼
                StickerButton(
                    if (hints == 0 && !narrow) stringResource(R.string.game_hint) + " +$reward" else "+$reward", { onMoreHints(hints == 0) },
                    style = if (hints == 0) StickerStyle.Highlight else StickerStyle.Plain, icon = PixelIcons.Play, height = 44.dp, textStyle = toolText,
                    enabled = hints < PlayerRepository.MAX_HINTS,
                    modifier = Modifier.weight(if (hints == 0) 2f else 1f).semantics(mergeDescendants = true) { contentDescription = moreLabel },
                )
            }
        }
    }
}

@Composable
private fun CompletedContent(state: GameUiState, sound: SoundManager, onRestart: () -> Unit, onBack: () -> Unit, onNext: (PuzzleLink) -> Unit) {
    val puzzle = state.puzzle ?: return
    val board = state.board
    val note = LocalNoteColors.current
    val haptic = LocalHapticFeedback.current
    var confirmRestart by rememberSaveable { mutableStateOf(false) }
    // 막 완성했으면 색 입히기 연출 → 도장 쾅 → 결과 패널. 다시 열었으면 바로 결과
    val animate = state.justCompleted
    val progress = remember(puzzle.id) { Animatable(if (animate) 0f else 1f) }
    val stampScale = remember(puzzle.id) { Animatable(if (animate) 0f else 1f) }
    var panelVisible by rememberSaveable(puzzle.id) { mutableStateOf(!animate) }
    LaunchedEffect(puzzle.id, animate) {
        if (animate && progress.value < 1f) {
            progress.animateTo(1f, tween(durationMillis = 2000, easing = LinearEasing))
            sound.play(Sfx.STAMP)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            stampScale.snapTo(1.8f)
            stampScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        }
        stampScale.snapTo(1f)
        panelVisible = true
    }
    val leftSlots = remember(state.rowClues) { state.rowClues.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1 }
    val topSlots = remember(state.colClues) { state.colClues.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1 }

    // 색 입히기 무대: 흐려지는 원래 보드 + 그림 + 도장
    val stage: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier) {
            // 연출 초반: 풀던 보드(단서·격자·✕)를 그대로 깔고 흐리게 사라지게 한다
            val boardAlpha = 1f - segment(progress.value, 0f, 0.25f)
            if (board != null && boardAlpha > 0f) {
                BoardView(
                    puzzleKey = puzzle.id + "-reveal",
                    columns = puzzle.w,
                    rows = puzzle.h,
                    rowClues = state.rowClues,
                    colClues = state.colClues,
                    board = board,
                    palette = puzzle.palette.map(::parseHexColor),
                    isColor = puzzle.kind == "color",
                    highlight = null,
                    activeCell = -1,
                    enabled = false,
                    onStrokeStart = {}, onStrokeMove = {}, onStrokeEnd = {}, onStrokeCancel = {},
                    modifier = Modifier.fillMaxWidth().alpha(boardAlpha),
                    // 완성 그림은 처음 배치(1배)에서 시작해야 연출 위치가 맞는다
                    autoZoom = false,
                )
            }
            RevealBoard(puzzle, leftSlots, topSlots, progress.value, Modifier.fillMaxSize())
            if (stampScale.value > 0f) {
                Stamp(
                    stringResource(R.string.stamp_text),
                    Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 4.dp).scale(stampScale.value),
                    size = 104.dp,
                )
            }
        }
    }
    // 결과: 제목, 기록, 버튼
    val panel: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(puzzle.title.text(), style = MaterialTheme.typography.headlineMedium, color = note.ink, textAlign = TextAlign.Center)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ResultItem(PixelIcons.Clock, stringResource(R.string.game_time), formatElapsed(state.elapsedMs))
                ResultItem(PixelIcons.Bulb, stringResource(R.string.game_hints_label), state.hintsUsed.toString())
                if (!state.newRecord) state.bestMs?.let { ResultItem(PixelIcons.Check, stringResource(R.string.game_best), formatElapsed(it)) }
            }
            if (state.newRecord) Highlighted(stringResource(R.string.game_new_record), hand22)
            if (state.revealed) Text(stringResource(R.string.game_revealed), style = hand18, color = note.inkSoft)
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StickerButton(stringResource(R.string.game_back_to_list), onBack, style = StickerStyle.Plain, modifier = Modifier.weight(1f))
                state.next?.let { next ->
                    StickerButton(stringResource(R.string.game_next), { onNext(next) }, icon = PixelIcons.Play, modifier = Modifier.weight(1f))
                }
            }
            val context = LocalContext.current
            val shareText = stringResource(R.string.share_text, puzzle.title.text(), formatElapsed(state.elapsedMs))
            val shareChooser = stringResource(R.string.share_chooser)
            val appName = stringResource(R.string.app_name)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { sharePicture(context, puzzle.reveal, shareText, shareChooser, appName) }) {
                    PixelIcon(PixelIcons.Share, size = 18.dp, tint = note.inkSoft)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.game_share), color = note.inkSoft)
                }
                TextButton(onClick = { confirmRestart = true }) { Text(stringResource(R.string.game_restart), color = note.inkSoft) }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val panelWidth = GameLayout.sidePanelWidth(maxWidth)
        if (GameLayout.useSidePanel(maxWidth, maxHeight)) {
            // 가로로 넓은 화면: 그림 | 결과. 결과 자리는 처음부터 비워 둬서 연출 도중 그림이 움직이지 않는다
            Row(Modifier.fillMaxSize()) {
                stage(Modifier.weight(1f).fillMaxHeight().padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 12.dp))
                SidePanel(panelWidth) {
                    AnimatedVisibility(panelVisible, enter = fadeIn(tween(450))) { panel(Modifier.fillMaxWidth()) }
                }
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                stage(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp))
                AnimatedVisibility(panelVisible, enter = expandVertically(tween(450)) + fadeIn(tween(450))) {
                    // 버튼은 패널 위쪽에 두고 아래 여백을 넉넉히 → 하단 배너와 거리 확보
                    // 큰 글꼴에서도 그림이 보이도록 결과는 화면 높이의 절반까지만, 넘치면 스크롤
                    panel(
                        Modifier.widthIn(max = GameLayout.ControlsMaxWidth).fillMaxWidth().heightIn(max = this@BoxWithConstraints.maxHeight * 0.5f)
                            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 20.dp),
                    )
                }
            }
        }
    }
    if (confirmRestart) {
        AlertDialog(
            onDismissRequest = { confirmRestart = false },
            containerColor = note.card,
            text = { Text(stringResource(R.string.game_restart_confirm)) },
            confirmButton = { TextButton(onClick = { confirmRestart = false; onRestart() }) { Text(stringResource(R.string.ok), color = note.redPencil) } },
            dismissButton = { TextButton(onClick = { confirmRestart = false }) { Text(stringResource(R.string.cancel), color = note.inkSoft) } },
        )
    }
}

@Composable
private fun ResultItem(icon: PixelArt, label: String, value: String) {
    val note = LocalNoteColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        PixelIcon(icon, size = 20.dp, tint = note.inkSoft)
        Spacer(Modifier.width(6.dp))
        Text("$label ", style = hand18, color = note.inkSoft)
        Text(value, style = hand22, color = note.ink)
    }
}

