package com.hyunnyApps.nonogram.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyunnyApps.nonogram.R
import com.hyunnyApps.nonogram.core.Clue
import com.hyunnyApps.nonogram.ui.theme.HandFont
import com.hyunnyApps.nonogram.ui.theme.LocalNoteColors

private val labelStyle get() = TextStyle(fontFamily = HandFont, fontSize = 18.sp, lineHeight = 20.sp)
private val numberStyle get() = TextStyle(fontFamily = HandFont, fontSize = 24.sp, lineHeight = 26.sp)

/**
 * 큰 판에서 보드 옆 단서가 작아 읽기 힘들 때, 마지막으로 만진 칸의 행·열 단서를 크게 보여주는 띠.
 * 높이는 항상 같다 (칸을 옮길 때마다 보드가 위아래로 움직이지 않게).
 */
@Composable
fun LineClueBar(
    cell: Int,
    columns: Int,
    rowClues: List<Clue>,
    colClues: List<Clue>,
    rowDone: BooleanArray,
    colDone: BooleanArray,
    palette: List<Color>,
    isColor: Boolean,
    modifier: Modifier = Modifier,
) {
    val note = LocalNoteColors.current
    Column(modifier.height(76.dp), verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
        if (cell < 0) {
            Text(stringResource(R.string.line_bar_hint), style = MaterialTheme.typography.bodyMedium, color = note.inkSoft)
            return@Column
        }
        val r = cell / columns
        val c = cell % columns
        ClueLine(stringResource(R.string.line_bar_row, r + 1), rowClues[r], rowDone.getOrElse(r) { false }, palette, isColor)
        ClueLine(stringResource(R.string.line_bar_col, c + 1), colClues[c], colDone.getOrElse(c) { false }, palette, isColor)
    }
}

@Composable
private fun ClueLine(label: String, clue: Clue, done: Boolean, palette: List<Color>, isColor: Boolean) {
    val note = LocalNoteColors.current
    val spoken = label + ": " + if (clue.isEmpty()) "0" else clue.joinToString(", ") { it.length.toString() }
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = labelStyle, color = note.inkSoft, modifier = Modifier.width(64.dp))
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()).alpha(if (done) 0.45f else 1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val items = if (clue.isEmpty()) listOf(0 to 0) else clue.map { it.color to it.length }
            for ((color, length) in items) {
                val bg = if (isColor && length > 0) palette.getOrElse(color - 1) { note.ink } else null
                Box(
                    Modifier
                        .defaultMinSize(minWidth = 30.dp)
                        .then(if (bg != null) Modifier.background(bg, RoundedCornerShape(6.dp)) else Modifier)
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        length.toString(),
                        style = numberStyle.copy(textDecoration = if (done) TextDecoration.LineThrough else null),
                        color = when {
                            bg != null -> if (bg.luminance() > 0.5f) Color.Black else Color.White
                            else -> note.ink
                        },
                    )
                }
            }
        }
    }
}
