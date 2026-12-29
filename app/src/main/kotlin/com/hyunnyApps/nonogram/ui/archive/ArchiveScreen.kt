package com.hyunnyApps.nonogram.ui.archive

import androidx.activity.compose.LocalActivity
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.hyunnyApps.nonogram.ads.RewardedAdManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hyunnyApps.nonogram.R
import com.hyunnyApps.nonogram.ui.components.LevelTag
import com.hyunnyApps.nonogram.ui.components.NoteTopBar
import com.hyunnyApps.nonogram.ui.components.PaperCard
import com.hyunnyApps.nonogram.ui.components.PixelIcon
import com.hyunnyApps.nonogram.ui.components.PixelIcons
import com.hyunnyApps.nonogram.ui.components.PixelPicture
import com.hyunnyApps.nonogram.ui.components.TopSafeInsets
import com.hyunnyApps.nonogram.ui.theme.HandFont
import com.hyunnyApps.nonogram.ui.theme.LocalNoteColors
import java.time.format.DateTimeFormatter

private val hand18 get() = TextStyle(fontFamily = HandFont, fontSize = 18.sp, lineHeight = 20.sp)
private val hand40 get() = TextStyle(fontFamily = HandFont, fontSize = 40.sp)

/** 지난 오늘의 퍼즐 (최근 60일). 풀어도 연속 기록에는 들어가지 않는다 */
@Composable
fun ArchiveScreen(
    rewarded: RewardedAdManager,
    onBack: () -> Unit,
    onOpenDaily: (puzzleId: String, day: Long) -> Unit,
    viewModel: ArchiveViewModel = viewModel(factory = ArchiveViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val note = LocalNoteColors.current
    val activity = LocalActivity.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val unlockedText = stringResource(R.string.archive_unlocked)
    val notReadyText = stringResource(R.string.reward_not_ready)
    // 잠긴 날: 보상형 광고를 끝까지 보면 열린다 (광고가 닫힌 뒤 사용자가 다시 눌러 들어간다)
    val unlock: (ArchiveDay) -> Unit = { d ->
        val shown = activity != null && rewarded.show(activity, onRewarded = {
            viewModel.unlock(d.day)
            scope.launch { snackbar.showSnackbar(unlockedText) }
        })
        if (!shown) scope.launch { snackbar.showSnackbar(notReadyText) }
    }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(TopSafeInsets)) {
        NoteTopBar(stringResource(R.string.archive_title), onBack) {
            Text(stringResource(R.string.archive_note), style = MaterialTheme.typography.bodySmall, color = note.inkSoft)
        }
        Box(Modifier.fillMaxSize()) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = note.ink)
                state.error -> Text(stringResource(R.string.error_load), Modifier.align(Alignment.Center), color = note.ink)
                state.days.isEmpty() -> Column(
                    Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PixelIcon(PixelIcons.Calendar, size = 64.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(R.string.archive_empty), style = MaterialTheme.typography.titleLarge, color = note.ink, textAlign = TextAlign.Center)
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.days, key = { it.day }) { d ->
                        ArchiveRow(d) { if (d.locked) unlock(d) else onOpenDaily(d.puzzle.id, d.day) }
                    }
                }
            }
        }
    }
    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun ArchiveRow(d: ArchiveDay, onClick: () -> Unit) {
    val note = LocalNoteColors.current
    val locale = LocalConfiguration.current.locales[0]
    val date = d.date.format(DateTimeFormatter.ofPattern(stringResource(R.string.date_pattern), locale))
    PaperCard(rotation = ((d.day % 3) - 1) * 0.4f, onClick = onClick) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                when {
                    d.solved -> PixelPicture(d.puzzle.reveal, Modifier.fillMaxSize())
                    d.locked -> PixelIcon(PixelIcons.Lock, size = 34.dp)
                    else -> Text(if (d.inProgress) "…" else "?", style = hand40, color = note.redPencil)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(date, style = MaterialTheme.typography.titleLarge, color = note.ink)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LevelTag(d.puzzle.difficulty.level)
                    Text(stringResource(R.string.size_format, d.puzzle.w, d.puzzle.h), style = hand18, color = note.inkSoft)
                }
            }
            Text(
                stringResource(
                    when {
                        d.solved -> R.string.home_daily_done
                        d.inProgress -> R.string.home_daily_continue
                        d.locked -> R.string.archive_watch_to_open
                        else -> R.string.home_daily_start
                    }
                ),
                style = hand18,
                color = note.redPencil,
                textAlign = TextAlign.End,
                // 긴 문구(광고 보고 열기)는 줄바꿈해서 날짜 자리를 남긴다
                modifier = Modifier.widthIn(max = 76.dp),
            )
        }
    }
}
