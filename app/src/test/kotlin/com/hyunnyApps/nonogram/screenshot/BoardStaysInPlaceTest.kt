package com.hyunnyApps.nonogram.screenshot

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.onNodeWithText
import com.hyunnyApps.nonogram.data.STARTER
import com.hyunnyApps.nonogram.data.STARTER_IDS
import org.junit.Test
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * 첫 사용자 안내 메모가 첫 칸을 칠하는 순간 사라져도 보드·조작 버튼이 움직이지 않는다
 * (움직이면 드래그 중이거나 바로 다음에 누른 칸이 엉뚱한 칸이 된다).
 */
abstract class BoardStaysInPlace : ScreenshotBase() {
    /** 보드를 줄이지 않고도 메모가 들어가는 화면인지 */
    protected open val coachFits = true
    private val coach = "연속으로 칠할 칸 수"

    private fun positions(): List<Rect> {
        rule.waitForIdle()
        return listOf(
            rule.onNode(hasContentDescription("퍼즐 판", substring = true)).fetchSemanticsNode().boundsInRoot,
            rule.onNodeWithText("칠하기").fetchSemanticsNode().boundsInRoot,
        )
    }

    private fun coachShown() = rule.onNodeWithText(coach, substring = true).isDisplayed()

    @Test
    fun run() {
        val vm = game(STARTER_IDS.first(), STARTER)
        val before = positions()
        assertEquals(coachFits, coachShown())
        // 손을 떼기 전(드래그 중)부터 그대로
        vm.onStrokeStart(12)
        assertEquals(before, positions())
        assertEquals(false, coachShown())
        vm.onStrokeEnd()
        assertEquals(before, positions())
        // 되돌려 빈 판이 되면 메모가 같은 자리에 다시 나온다
        vm.undo()
        assertEquals(before, positions())
        assertEquals(coachFits, coachShown())
    }
}

class BoardStaysInPlacePhone : BoardStaysInPlace()

/** 높이가 모자라면 보드를 줄이는 대신 메모를 뺀다 */
@Config(qualifiers = "ko-rKR-w360dp-h560dp-xhdpi")
class BoardStaysInPlaceShortPhone : BoardStaysInPlace() {
    override val coachFits = false
}

/** 보드 옆에 조작부가 있는 배치 */
@Config(qualifiers = "ko-rKR-w1280dp-h800dp-land-xhdpi")
class BoardStaysInPlaceTablet : BoardStaysInPlace()
