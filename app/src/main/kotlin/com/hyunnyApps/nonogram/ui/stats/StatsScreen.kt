package com.hyunnyApps.nonogram.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hyunnyApps.nonogram.R
import com.hyunnyApps.nonogram.ui.components.Adaptive
import com.hyunnyApps.nonogram.ui.components.NoteTopBar
import com.hyunnyApps.nonogram.ui.components.PaperCard
import com.hyunnyApps.nonogram.ui.components.PixelArt
import com.hyunnyApps.nonogram.ui.components.PixelIcon
import com.hyunnyApps.nonogram.ui.components.PixelIcons
import com.hyunnyApps.nonogram.ui.components.TopSafeInsets
import com.hyunnyApps.nonogram.ui.components.formatElapsed
import com.hyunnyApps.nonogram.ui.theme.HandFont
import com.hyunnyApps.nonogram.ui.theme.LocalNoteColors

private val hand18 get() = TextStyle(fontFamily = HandFont, fontSize = 18.sp, lineHeight = 20.sp)
private val hand24 get() = TextStyle(fontFamily = HandFont, fontSize = 24.sp, lineHeight = 26.sp)

/** 기록: 푼 퍼즐 수, 연속 기록, 시간 */
@Composable
fun StatsScreen(onBack: () -> Unit, viewModel: StatsViewModel = viewModel(factory = StatsViewModel.Factory)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val note = LocalNoteColors.current
    Column(Modifier.fillMaxSize().windowInsetsPadding(TopSafeInsets)) {
        NoteTopBar(stringResource(R.string.stats_title), onBack)
        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = note.ink) }
            return@Column
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = Adaptive.sidePadding(maxWidth), vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // 배지
                PaperCard(rotation = 0.2f, tape = true) {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            stringResource(R.string.badges_title, state.badges.count { it.unlocked }, state.badges.size),
                            style = MaterialTheme.typography.titleLarge, color = note.ink,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            state.badges.forEach { BadgeTile(it) }
                        }
                    }
                }
                PaperCard(rotation = -0.4f) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        ProgressLine(stringResource(R.string.mode_mono_title), state.monoSolved, state.monoTotal)
                        ProgressLine(stringResource(R.string.mode_color_title), state.colorSolved, state.colorTotal)
                    }
                }
                PaperCard(rotation = 0.3f) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        StatRow(PixelIcons.Check, stringResource(R.string.stats_daily_solved), stringResource(R.string.stat_count, state.dailySolved))
                        HorizontalDivider(color = note.paperLineStrong)
                        StatRow(PixelIcons.Infinity, stringResource(R.string.stats_endless_solved), stringResource(R.string.stat_count, state.endlessSolved))
                        HorizontalDivider(color = note.paperLineStrong)
                        StatRow(PixelIcons.Flame, stringResource(R.string.stats_current_streak), stringResource(R.string.stat_days, state.currentStreak))
                        HorizontalDivider(color = note.paperLineStrong)
                        StatRow(PixelIcons.Flame, stringResource(R.string.stats_best_streak), stringResource(R.string.stat_days, state.bestStreak))
                        HorizontalDivider(color = note.paperLineStrong)
                        StatRow(PixelIcons.Clock, stringResource(R.string.stats_average_time), state.averageMs?.let(::formatElapsed) ?: "–")
                        HorizontalDivider(color = note.paperLineStrong)
                        StatRow(PixelIcons.Clock, stringResource(R.string.stats_fastest_time), state.fastestMs?.let(::formatElapsed) ?: "–")
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressLine(title: String, solved: Int, total: Int) {
    val note = LocalNoteColors.current
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = note.ink, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.pack_progress, solved, total), style = hand18, color = note.inkSoft)
        }
        // 색연필로 그은 진행 막대
        val fraction = if (total == 0) 0f else solved.toFloat() / total
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            val y = size.height / 2
            drawLine(note.paperLineStrong, Offset(0f, y), Offset(size.width, y), 4.dp.toPx(), cap = StrokeCap.Round)
            if (fraction > 0f) drawLine(note.redPencil, Offset(0f, y), Offset(size.width * fraction, y), 4.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun StatRow(icon: PixelArt, label: String, value: String) {
    val note = LocalNoteColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        PixelIcon(icon, size = 22.dp)
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.titleLarge, color = note.ink, modifier = Modifier.weight(1f))
        Text(value, style = hand24, color = note.ink)
    }
}

@Composable
private fun badgeTitle(b: Badge): String = when (b.kind) {
    BadgeKind.FIRST -> stringResource(R.string.badge_first)
    BadgeKind.SOLVED -> stringResource(R.string.badge_solved, b.goal)
    BadgeKind.DAILY -> stringResource(R.string.badge_daily, b.goal)
    BadgeKind.STREAK -> stringResource(R.string.badge_streak, b.goal)
    BadgeKind.COLOR -> stringResource(R.string.badge_color, b.goal)
    BadgeKind.BIG -> stringResource(R.string.badge_big, Achievements.BIG_SIZE)
    BadgeKind.PACK -> stringResource(R.string.badge_pack)
    BadgeKind.ENDLESS -> stringResource(R.string.badge_endless, b.goal)
}

private fun badgeIcon(kind: BadgeKind): PixelArt = when (kind) {
    BadgeKind.FIRST, BadgeKind.SOLVED, BadgeKind.BIG -> PixelIcons.Frame
    BadgeKind.DAILY -> PixelIcons.Calendar
    BadgeKind.STREAK -> PixelIcons.Flame
    BadgeKind.COLOR -> PixelIcons.Bulb
    BadgeKind.PACK -> PixelIcons.Check
    BadgeKind.ENDLESS -> PixelIcons.Infinity
}

/** 배지 한 칸: 받은 배지는 색, 아직이면 흐리게 + 진행도 */
@Composable
private fun BadgeTile(b: Badge) {
    val note = LocalNoteColors.current
    val title = badgeTitle(b)
    val progress = "${b.progress.coerceAtMost(b.goal)} / ${b.goal}"
    Column(
        Modifier.width(96.dp).clip(RoundedCornerShape(10.dp))
            .background(if (b.unlocked) note.highlighter.copy(alpha = 0.35f) else note.paper)
            .padding(vertical = 10.dp, horizontal = 6.dp)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PixelIcon(badgeIcon(b.kind), size = 30.dp, modifier = Modifier.alpha(if (b.unlocked) 1f else 0.3f))
        Text(title, style = hand18, color = if (b.unlocked) note.ink else note.inkSoft, textAlign = TextAlign.Center, maxLines = 2)
        if (!b.unlocked) Text(progress, style = MaterialTheme.typography.labelSmall, color = note.inkSoft)
    }
}
