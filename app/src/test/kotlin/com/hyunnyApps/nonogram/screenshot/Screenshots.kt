package com.hyunnyApps.nonogram.screenshot

import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithText
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.hyunnyApps.nonogram.NonogramApplication
import com.hyunnyApps.nonogram.R
import com.hyunnyApps.nonogram.core.Grid
import com.hyunnyApps.nonogram.core.daily.DailyCalendar
import com.hyunnyApps.nonogram.core.game.Mark
import com.hyunnyApps.nonogram.core.game.MarkCodec
import com.hyunnyApps.nonogram.data.DAILY
import com.hyunnyApps.nonogram.data.RANDOM
import com.hyunnyApps.nonogram.data.dailyProgressId
import com.hyunnyApps.nonogram.data.randomPuzzleId
import com.hyunnyApps.nonogram.data.PuzzleLink
import com.hyunnyApps.nonogram.data.PuzzleProgress
import com.hyunnyApps.nonogram.data.STARTER
import com.hyunnyApps.nonogram.data.STARTER_IDS
import com.hyunnyApps.nonogram.ui.components.PaperBackground
import com.hyunnyApps.nonogram.ui.components.RulesContent
import com.hyunnyApps.nonogram.ui.components.renderPicture
import com.hyunnyApps.nonogram.ui.gallery.GalleryScreen
import com.hyunnyApps.nonogram.ui.gallery.GalleryViewModel
import com.hyunnyApps.nonogram.ui.game.GameScreen
import com.hyunnyApps.nonogram.ui.game.GameViewModel
import com.hyunnyApps.nonogram.ui.home.HomeScreen
import com.hyunnyApps.nonogram.ui.home.HomeViewModel
import com.hyunnyApps.nonogram.ui.home.KIND_COLOR
import com.hyunnyApps.nonogram.ui.pack.PackScreen
import com.hyunnyApps.nonogram.ui.pack.PackViewModel
import com.hyunnyApps.nonogram.ui.settings.SettingsScreen
import com.hyunnyApps.nonogram.ui.stats.StatsScreen
import com.hyunnyApps.nonogram.ui.stats.StatsViewModel
import com.hyunnyApps.nonogram.ui.archive.ArchiveScreen
import com.hyunnyApps.nonogram.ui.archive.ArchiveViewModel
import com.hyunnyApps.nonogram.ui.theme.LocalNoteColors
import com.hyunnyApps.nonogram.ui.theme.NonogramTheme
import com.hyunnyApps.nonogram.ui.tutorial.TutorialScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.test.assertEquals

/**
 * 실제 콘텐츠·ViewModel로 화면을 렌더링해 docs/screenshots 에 저장한다 (디자인 검토용).
 * 시나리오마다 클래스를 나눈다 → forkEvery=1 로 JVM 이 분리되어 Robolectric 테스트끼리 간섭하지 않는다.
 * ./gradlew :app:testDebugUnitTest
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-rKR-w393dp-h852dp-xhdpi")
abstract class ScreenshotBase {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    protected val container get() = ApplicationProvider.getApplicationContext<NonogramApplication>().container
    protected val out = System.getProperty("roborazzi.output.dir") ?: "build/screenshots"
    /** 하단 광고 배너 자리를 그릴지 (스토어 스크린샷에서는 뺀다) */
    protected open val bannerSlot = true

    /** 실제 앱처럼 모눈종이 배경 + 하단 광고 배너 자리 */
    protected fun show(dark: Boolean = false, ink: Int = 0, content: @Composable () -> Unit) {
        rule.setContent {
            NonogramTheme(dark = dark, inkIndex = ink) {
                CompositionLocalProvider(LocalContentColor provides LocalNoteColors.current.ink) {
                    PaperBackground(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(1f)) { content() }
                            if (bannerSlot) {
                                HorizontalDivider(color = LocalNoteColors.current.ink.copy(alpha = 0.15f))
                                // 실제 배너와 같은 크기(320×50)
                                Box(Modifier.fillMaxWidth().height(50.dp), contentAlignment = Alignment.Center) {
                                    Box(Modifier.width(320.dp).fillMaxHeight().background(Color(0x22888888)), contentAlignment = Alignment.Center) {
                                        Text("광고 배너 320×50", color = Color.Gray)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    protected fun capture(name: String) {
        java.io.File("$out/$name.png").parentFile?.mkdirs()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/$name.png")
    }

    protected fun home(dark: Boolean = false, setup: (HomeViewModel) -> Unit = {}): HomeViewModel {
        val vm = HomeViewModel(container)
        setup(vm)
        show(dark) {
            HomeScreen(
                container.rewarded, container.player,
                onOpenPuzzle = { _, _ -> }, onOpenDaily = { _, _ -> }, onOpenPack = {}, onOpenSettings = {},
                onOpenTutorial = {}, onOpenGallery = {}, onOpenStats = {}, onOpenArchive = {}, viewModel = vm,
            )
        }
        // 콘텐츠 파싱이 IO 에서 끝난 뒤의 Main 재개를 처리하도록 메인 루퍼를 직접 비운다 (game() 과 같은 이유)
        rule.waitUntil(60_000) { shadowOf(Looper.getMainLooper()).idle(); !vm.state.value.loading }
        return vm
    }

    protected fun game(id: String, source: String = "mono-nature-1", ink: Int = 0, dark: Boolean = false): GameViewModel {
        val vm = GameViewModel(SavedStateHandle(mapOf(GameViewModel.ARG_SOURCE to source, GameViewModel.ARG_PUZZLE_ID to id)), container)
        show(dark = dark, ink = ink) { GameScreen(container.rewarded, container.interstitial, container.review, container.sound, true, {}, { _, _ -> }, vm) }
        // IO 에서 돌아오는 Main 재개가 테스트 대기 루프에서 가끔 처리되지 않아 메인 루퍼를 직접 비운다
        rule.waitUntil(60_000) { shadowOf(Looper.getMainLooper()).idle(); !vm.state.value.loading }
        // 실제처럼 빈 판이 먼저 그려진 뒤에 칠하기 시작한다 (안내 메모 자리가 실행마다 달라지지 않게)
        rule.waitForIdle()
        return vm
    }

    /** 정답대로 칠해서 완성시킨다 */
    protected fun solve(vm: GameViewModel) {
        val grid = Grid.fromRows(vm.state.value.puzzle!!.rows)
        for (i in grid.cells.indices) if (grid.cells[i] != 0) {
            vm.selectTool(grid.cells[i]); vm.onStrokeStart(i); vm.onStrokeEnd()
        }
    }

    /** 위쪽 rows 줄을 정답대로 칠하고 나머지 칸은 ✕ */
    protected fun fillRows(vm: GameViewModel, rows: Int) {
        val grid = Grid.fromRows(vm.state.value.puzzle!!.rows)
        for (i in 0 until grid.width * rows) {
            vm.selectTool(if (grid.cells[i] != 0) 1 else Mark.CROSS)
            vm.onStrokeStart(i); vm.onStrokeEnd()
        }
        vm.selectTool(1)
    }

    /** 돌아온 사용자: 튜토리얼 봄, 퍼즐 몇 개 완성, 하나는 반쯤 칠함, 어제 하루 놓쳐 5일 기록이 끊김 */
    protected fun prepareReturningUser() {
        runBlocking {
            val p = container.player
            p.markTutorialSeen()
            val daily = container.content.daily()
            val todayIndex = DailyCalendar.dayIndex(LocalDate.parse(daily.epoch), container.today())
            // 5일 연속 → 어제 놓침
            for (d in (todayIndex - 6)..(todayIndex - 2)) p.onDailyCleared(d)
            val pack = container.content.pack("mono-food-1")
            val target = pack.puzzles[4]
            val grid = Grid.fromRows(target.rows)
            val marks = IntArray(grid.cells.size) { i -> if (i < grid.cells.size * 6 / 10) grid.cells[i] else 0 }
            container.progress.save(target.id, pack.id, PuzzleProgress(grid.width, grid.height, MarkCodec.encode(marks)))
            p.setLastPlayed(pack.id, target.id, null)
            container.player.streak.first()
        }
        markCompleted("mono-nature-1", 7)
    }

    protected fun homeReturning(name: String) {
        prepareReturningUser()
        val vm = home()
        rule.waitUntil(60_000) { vm.state.value.continueItem != null }
        capture(name)
    }

    protected fun gamePlaying(name: String, id: String = "fe-dog-m15", source: String = "mono-nature-1") {
        val vm = game(id, source)
        fillRows(vm, 6)
        capture(name)
    }

    protected fun gameCompleted(name: String) {
        val vm = game("fe-dog-m15")
        solve(vm)
        rule.waitUntil(10_000) { vm.state.value.completed }
        rule.mainClock.advanceTimeBy(4_000)
        capture(name)
    }

    protected fun tutorialPractice(name: String) {
        show { TutorialScreen(onMarkSeen = {}, onDone = {}, initialStep = 5) }
        capture(name)
    }

    protected fun pack(name: String) {
        markCompleted("mono-nature-1", 4)
        val vm = PackViewModel(SavedStateHandle(mapOf(PackViewModel.ARG_PACK_ID to "mono-nature-1")), container)
        show { PackScreen({}, { _, _ -> }, vm) }
        rule.waitUntil(60_000) { !vm.state.value.loading && vm.state.value.completed == 4 }
        capture(name)
    }

    /** 컬렉션 화면용: 퍼즐 몇 개를 완성한 상태로 저장 */
    protected fun markCompleted(source: String, count: Int) = runBlocking {
        if (source == DAILY) {
            // 데일리는 날짜별 키로 저장된다 (0일차부터 count 일)
            val daily = container.content.daily().puzzles
            for (day in 0 until count) {
                val p = daily[day]
                container.progress.save(dailyProgressId(day.toLong()), DAILY, PuzzleProgress(p.w, p.h, "", completed = true))
            }
            return@runBlocking
        }
        container.content.pack(source).puzzles.take(count).forEach { p ->
            container.progress.save(p.id, source, PuzzleProgress(p.w, p.h, "", completed = true))
        }
    }
}

class HomeFirstRunScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        home()
        capture("01_home_first_run")
    }
}

class HomeReturningScreenshot : ScreenshotBase() {
    @Test
    fun run() = homeReturning("02_home_returning")
}

class HomeColorDarkScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        runBlocking { container.player.markTutorialSeen() }
        home(dark = true) { it.selectKind(KIND_COLOR) }
        capture("03_home_color_dark")
    }
}

class PackScreenshot : ScreenshotBase() {
    @Test
    fun run() = pack("04_pack")
}

class GameFirstTimeScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        game("fe-dog-m15")
        capture("05_game_first_time")
    }
}

class GamePlayingScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        val vm = game("fe-dog-m15")
        fillRows(vm, 6)
        val grid = Grid.fromRows(vm.state.value.puzzle!!.rows)
        vm.onStrokeStart(8 * grid.width + 3) // 드래그 중 (행·열 강조)
        capture("06_game_playing")
    }
}

class GameLineFlashScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        val vm = game("fe-dog-m15")
        rule.mainClock.autoAdvance = false
        fillRows(vm, 5)
        rule.mainClock.advanceTimeBy(250) // 형광펜이 지나가는 중
        rule.onRoot().captureRoboImage("$out/07_game_line_flash.png")
    }
}

class GameColorScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        val vm = game("fe-cherries-c20", source = "color-food-1")
        fillRows(vm, 4)
        capture("08_game_color")
    }
}

class RevealMidScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        val vm = game("fe-dog-m15")
        rule.mainClock.autoAdvance = false
        solve(vm)
        rule.mainClock.advanceTimeBy(1_100)
        rule.onRoot().captureRoboImage("$out/09_reveal_mid.png")
    }
}

class GameCompletedScreenshot : ScreenshotBase() {
    @Test
    fun run() = gameCompleted("10_game_completed_stamp")
}

/** 오늘의 퍼즐을 풀고 나서도 "다음 퍼즐"로 이어진다 */
class DailyCompletedScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        val epoch = runBlocking { LocalDate.parse(container.content.daily().epoch) }
        container.today = { epoch }
        val vm = game(runBlocking { container.content.daily().puzzles[0].id }, source = DAILY)
        rule.waitUntil(60_000) { shadowOf(Looper.getMainLooper()).idle(); vm.state.value.next != null }
        solve(vm)
        rule.waitUntil(10_000) { vm.state.value.completed }
        rule.mainClock.advanceTimeBy(4_000)
        capture("27_daily_completed")
    }
}

/** 입문 노트 목록 (앞의 5개는 원래 팩에서 푼 상태) */
class StarterNotebookScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        runBlocking {
            STARTER_IDS.take(5).forEach { id ->
                val ref = container.content.puzzle(STARTER, id)
                container.progress.save(id, ref.home, PuzzleProgress(ref.puzzle.w, ref.puzzle.h, "", completed = true))
            }
        }
        val vm = PackViewModel(SavedStateHandle(mapOf(PackViewModel.ARG_PACK_ID to STARTER)), container)
        show { PackScreen({}, { _, _ -> }, vm) }
        rule.waitUntil(60_000) { shadowOf(Looper.getMainLooper()).idle(); !vm.state.value.loading && vm.state.value.completed == 5 }
        capture("29_starter_notebook")
    }
}

/** 입문 노트에서 풀면 진행은 원래 팩으로 저장되고, 다음 퍼즐은 노트 안에서 이어진다 */
class StarterCompletedScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        val (first, second) = STARTER_IDS.toList()
        val vm = game(first, STARTER)
        rule.waitUntil(60_000) { shadowOf(Looper.getMainLooper()).idle(); vm.state.value.next != null }
        assertEquals(PuzzleLink(STARTER, second), vm.state.value.next)
        solve(vm)
        rule.waitUntil(10_000) { container.progress.statuses.value[first]?.completed == true }
        assertEquals("mono-food-1", container.progress.statuses.value[first]?.source)
        rule.mainClock.advanceTimeBy(4_000)
        capture("30_starter_completed")
    }
}

/** 공유되는 그림: 아래에 앱 이름 */
class SharePictureScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        val picture = runBlocking { container.content.puzzle("color-nature-2", "fe-fox-c15").puzzle.reveal }
        val name = ApplicationProvider.getApplicationContext<NonogramApplication>().getString(R.string.app_name)
        renderPicture(picture, name).captureRoboImage("$out/28_share_picture.png")
    }
}

class GameIndigoScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        val vm = game("fe-dog-m15", ink = 1)
        fillRows(vm, 9)
        capture("11_game_ink_indigo")
    }
}

class TutorialIntroScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        show { TutorialScreen(onMarkSeen = {}, onDone = {}) }
        capture("12_tutorial_intro")
    }
}

class TutorialRule2Screenshot : ScreenshotBase() {
    @Test
    fun run() {
        show { TutorialScreen(onMarkSeen = {}, onDone = {}, initialStep = 2) }
        capture("13_tutorial_rule2")
    }
}

class TutorialPracticeScreenshot : ScreenshotBase() {
    @Test
    fun run() = tutorialPractice("14_tutorial_practice")
}

class RulesScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        show { Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) { RulesContent(includeColor = true) } }
        capture("15_rules")
    }
}

class GalleryScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        markCompleted(DAILY, 3)
        markCompleted("mono-nature-1", 9)
        markCompleted("color-food-1", 6)
        val vm = GalleryViewModel(container)
        show { GalleryScreen({}, { _, _ -> }, { _, _ -> }, vm) }
        rule.waitUntil(60_000) { !vm.state.value.loading && vm.state.value.collected > 0 }
        capture("16_gallery")
    }
}

class GalleryEmptyScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        val vm = GalleryViewModel(container)
        show { GalleryScreen({}, { _, _ -> }, { _, _ -> }, vm) }
        rule.waitUntil(60_000) { !vm.state.value.loading }
        capture("17_gallery_empty")
    }
}

class SettingsScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        runBlocking { container.player.setInk(1); container.player.setReminderHour(19) }
        show(ink = 1) { SettingsScreen(container.consent, container.player, {}, {}, {}, {}) }
        capture("18_settings")
    }
}

/** 큰 판: 확대된 채로 시작 + 마지막으로 만진 칸의 줄 단서 띠 (단서 12묶음, 상한 최대치) */
class GameBigBoardScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        val vm = game("fe-ghost-c25", source = "color-faces-1")
        fillRows(vm, 3)
        val w = vm.state.value.puzzle!!.w
        vm.onStrokeStart(5 * w + 4)
        vm.onStrokeEnd()
        capture("19_game_big_board")
    }
}

class StatsScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        markCompleted("mono-nature-1", 9)
        markCompleted("color-food-1", 4)
        markCompleted(DAILY, 3)
        val vm = StatsViewModel(container)
        show { StatsScreen({}, vm) }
        rule.waitUntil(60_000) { shadowOf(Looper.getMainLooper()).idle(); !vm.state.value.loading }
        capture("20_stats")
    }
}

class ArchiveScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        // 데일리 시작 후 열흘째라고 가정 (그 전에는 지난 퍼즐이 없다)
        val epoch = runBlocking { LocalDate.parse(container.content.daily().epoch) }
        container.today = { epoch.plusDays(20) } // 최근 7일은 무료, 그 전은 잠김
        markCompleted(DAILY, 3)
        val vm = ArchiveViewModel(container)
        show { ArchiveScreen(container.rewarded, {}, { _, _ -> }, vm) }
        rule.waitUntil(60_000) { shadowOf(Looper.getMainLooper()).idle(); !vm.state.value.loading }
        capture("21_archive")
    }
}

/** 일본어: 손글씨 글꼴 Klee One (font-ja) */
@Config(qualifiers = "ja-rJP-w393dp-h852dp-xhdpi")
class HomeJapaneseScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        homeReturning("22_home_ja")
    }
}

/** 중국어 번체: 손글씨 글꼴 Iansui (font-b+zh+Hant) */
@Config(qualifiers = "b+zh+Hant+TW-w393dp-h852dp-xhdpi")
class GameChineseTraditionalScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        val vm = game("fe-dog-m15")
        fillRows(vm, 6)
        capture("23_game_zh_hant")
    }
}

/** 무한 모드: 무작위 15×15 (seed 1) */
class GameEndlessScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        val vm = game(randomPuzzleId(15, 1), source = RANDOM)
        fillRows(vm, 4)
        capture("24_game_endless")
    }
}

/** 게임 방법: 화면 사용법 단계 */
class TutorialControlsScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        show { TutorialScreen(onMarkSeen = {}, onDone = {}, initialStep = 4) }
        capture("25_tutorial_controls")
    }
}

/** 게임 방법 마지막: 연습 정답 보기 → 실제 퍼즐 예시와 완성 그림 */
class TutorialDoneScreenshot : ScreenshotBase() {
    @Test
    fun run() {
        show { TutorialScreen(onMarkSeen = {}, onDone = {}, initialStep = 5) }
        rule.onNodeWithText("정답 보기").performClick()
        rule.waitForIdle()
        capture("26_tutorial_done_example")
    }
}
