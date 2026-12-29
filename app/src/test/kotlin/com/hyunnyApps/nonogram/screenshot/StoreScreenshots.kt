package com.hyunnyApps.nonogram.screenshot

import com.hyunnyApps.nonogram.core.Grid
import com.hyunnyApps.nonogram.core.game.MarkCodec
import com.hyunnyApps.nonogram.data.DAILY
import com.hyunnyApps.nonogram.data.PuzzleProgress
import com.hyunnyApps.nonogram.ui.game.GameViewModel
import kotlinx.coroutines.runBlocking
import com.hyunnyApps.nonogram.ui.gallery.GalleryScreen
import com.hyunnyApps.nonogram.ui.gallery.GalleryViewModel
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * Play 스토어 스크린샷용 원본 화면 (광고 배너 자리 없음, 언어별). 결과: build/store-raw(-tablet)/<언어>/
 * 꾸민 최종 이미지는 scripts/make_store_assets.py 가 만든다.
 * ./gradlew :app:testDebugUnitTest --tests '*Store*'
 */
abstract class StoreShot : ScreenshotBase() {
    override val bannerSlot = false
    protected abstract val lang: String
    /** 원본 폴더 (휴대폰: store-raw, 태블릿: store-raw-tablet) */
    protected open val raw = "store-raw"
    protected fun path(name: String) = "../../build/$raw/$lang/$name"

    /** 빈 판 + 걸린 시간을 미리 저장 (타이머가 00:00 으로 보이지 않게) */
    protected fun preset(source: String, id: String, elapsedMs: Long) = runBlocking {
        val p = container.content.pack(source).puzzles.first { it.id == id }
        container.progress.save(id, source, PuzzleProgress(p.w, p.h, MarkCodec.encode(IntArray(p.w * p.h)), elapsedMs = elapsedMs))
    }

    /** 위쪽 rows 줄의 색칸만 정답대로 칠한다 (✕ 없이 그림이 드러나는 모습) */
    protected fun paintRows(vm: GameViewModel, rows: Int) {
        val grid = Grid.fromRows(vm.state.value.puzzle!!.rows)
        for (i in 0 until grid.width * rows) if (grid.cells[i] != 0) {
            vm.selectTool(grid.cells[i]); vm.onStrokeStart(i); vm.onStrokeEnd()
        }
        vm.selectTool(1)
    }
}

abstract class StoreColor : StoreShot() {
    @Test
    fun run() {
        preset("color-nature-2", "fe-fox-c15", 168_000)
        val vm = game("fe-fox-c15", source = "color-nature-2")
        paintRows(vm, 9)
        capture(path("1_color"))
    }
}

abstract class StoreDone : StoreShot() {
    @Test
    fun run() {
        preset("color-nature-3", "fe-tiger_face-c15", 252_000)
        val vm = game("fe-tiger_face-c15", source = "color-nature-3")
        solve(vm)
        rule.waitUntil(10_000) { vm.state.value.completed }
        rule.mainClock.advanceTimeBy(4_000)
        capture(path("2_done"))
    }
}

abstract class StoreHome : StoreShot() {
    @Test
    fun run() {
        homeReturning(path("3_home"))
    }
}

abstract class StoreGallery : StoreShot() {
    @Test
    fun run() {
        markCompleted(DAILY, 3)
        markCompleted("mono-nature-1", 9)
        markCompleted("color-food-1", 6)
        val vm = GalleryViewModel(container)
        show { GalleryScreen({}, { _, _ -> }, { _, _ -> }, vm) }
        rule.waitUntil(60_000) { !vm.state.value.loading && vm.state.value.collected > 0 }
        capture(path("4_gallery"))
    }
}

abstract class StoreBig : StoreShot() {
    @Test
    fun run() {
        preset("color-travel-3", "fe-desert_island-c15", 95_000)
        val vm = game("fe-desert_island-c15", source = "color-travel-3", dark = true)
        paintRows(vm, 10)
        capture(path("5_dark"))
    }
}

abstract class StoreTutorial : StoreShot() {
    @Test
    fun run() {
        tutorialPractice(path("6_tutorial"))
    }
}

@Config(qualifiers = "en-rUS-w393dp-h852dp-xxhdpi") class StoreColorEn : StoreColor() { override val lang = "en" }
@Config(qualifiers = "ko-rKR-w393dp-h852dp-xxhdpi") class StoreColorKo : StoreColor() { override val lang = "ko" }
@Config(qualifiers = "ja-rJP-w393dp-h852dp-xxhdpi") class StoreColorJa : StoreColor() { override val lang = "ja" }
@Config(qualifiers = "b+zh+Hant+TW-w393dp-h852dp-xxhdpi") class StoreColorZh : StoreColor() { override val lang = "zh" }

@Config(qualifiers = "en-rUS-w393dp-h852dp-xxhdpi") class StoreDoneEn : StoreDone() { override val lang = "en" }
@Config(qualifiers = "ko-rKR-w393dp-h852dp-xxhdpi") class StoreDoneKo : StoreDone() { override val lang = "ko" }
@Config(qualifiers = "ja-rJP-w393dp-h852dp-xxhdpi") class StoreDoneJa : StoreDone() { override val lang = "ja" }
@Config(qualifiers = "b+zh+Hant+TW-w393dp-h852dp-xxhdpi") class StoreDoneZh : StoreDone() { override val lang = "zh" }

@Config(qualifiers = "en-rUS-w393dp-h852dp-xxhdpi") class StoreHomeEn : StoreHome() { override val lang = "en" }
@Config(qualifiers = "ko-rKR-w393dp-h852dp-xxhdpi") class StoreHomeKo : StoreHome() { override val lang = "ko" }
@Config(qualifiers = "ja-rJP-w393dp-h852dp-xxhdpi") class StoreHomeJa : StoreHome() { override val lang = "ja" }
@Config(qualifiers = "b+zh+Hant+TW-w393dp-h852dp-xxhdpi") class StoreHomeZh : StoreHome() { override val lang = "zh" }

@Config(qualifiers = "en-rUS-w393dp-h852dp-xxhdpi") class StoreGalleryEn : StoreGallery() { override val lang = "en" }
@Config(qualifiers = "ko-rKR-w393dp-h852dp-xxhdpi") class StoreGalleryKo : StoreGallery() { override val lang = "ko" }
@Config(qualifiers = "ja-rJP-w393dp-h852dp-xxhdpi") class StoreGalleryJa : StoreGallery() { override val lang = "ja" }
@Config(qualifiers = "b+zh+Hant+TW-w393dp-h852dp-xxhdpi") class StoreGalleryZh : StoreGallery() { override val lang = "zh" }

@Config(qualifiers = "en-rUS-w393dp-h852dp-xxhdpi") class StoreBigEn : StoreBig() { override val lang = "en" }
@Config(qualifiers = "ko-rKR-w393dp-h852dp-xxhdpi") class StoreBigKo : StoreBig() { override val lang = "ko" }
@Config(qualifiers = "ja-rJP-w393dp-h852dp-xxhdpi") class StoreBigJa : StoreBig() { override val lang = "ja" }
@Config(qualifiers = "b+zh+Hant+TW-w393dp-h852dp-xxhdpi") class StoreBigZh : StoreBig() { override val lang = "zh" }

@Config(qualifiers = "en-rUS-w393dp-h852dp-xxhdpi") class StoreTutorialEn : StoreTutorial() { override val lang = "en" }
@Config(qualifiers = "ko-rKR-w393dp-h852dp-xxhdpi") class StoreTutorialKo : StoreTutorial() { override val lang = "ko" }
@Config(qualifiers = "ja-rJP-w393dp-h852dp-xxhdpi") class StoreTutorialJa : StoreTutorial() { override val lang = "ja" }
@Config(qualifiers = "b+zh+Hant+TW-w393dp-h852dp-xxhdpi") class StoreTutorialZh : StoreTutorial() { override val lang = "zh" }

// 태블릿 가로 (1280×800dp → 2560×1600px)
@Config(qualifiers = "en-rUS-w1280dp-h800dp-land-xhdpi") class StoreColorTabEn : StoreColor() { override val lang = "en"; override val raw = "store-raw-tablet" }
@Config(qualifiers = "ko-rKR-w1280dp-h800dp-land-xhdpi") class StoreColorTabKo : StoreColor() { override val lang = "ko"; override val raw = "store-raw-tablet" }
@Config(qualifiers = "ja-rJP-w1280dp-h800dp-land-xhdpi") class StoreColorTabJa : StoreColor() { override val lang = "ja"; override val raw = "store-raw-tablet" }
@Config(qualifiers = "b+zh+Hant+TW-w1280dp-h800dp-land-xhdpi") class StoreColorTabZh : StoreColor() { override val lang = "zh"; override val raw = "store-raw-tablet" }
@Config(qualifiers = "en-rUS-w1280dp-h800dp-land-xhdpi") class StoreDoneTabEn : StoreDone() { override val lang = "en"; override val raw = "store-raw-tablet" }
@Config(qualifiers = "ko-rKR-w1280dp-h800dp-land-xhdpi") class StoreDoneTabKo : StoreDone() { override val lang = "ko"; override val raw = "store-raw-tablet" }
@Config(qualifiers = "ja-rJP-w1280dp-h800dp-land-xhdpi") class StoreDoneTabJa : StoreDone() { override val lang = "ja"; override val raw = "store-raw-tablet" }
@Config(qualifiers = "b+zh+Hant+TW-w1280dp-h800dp-land-xhdpi") class StoreDoneTabZh : StoreDone() { override val lang = "zh"; override val raw = "store-raw-tablet" }
@Config(qualifiers = "en-rUS-w1280dp-h800dp-land-xhdpi") class StoreHomeTabEn : StoreHome() { override val lang = "en"; override val raw = "store-raw-tablet" }
@Config(qualifiers = "ko-rKR-w1280dp-h800dp-land-xhdpi") class StoreHomeTabKo : StoreHome() { override val lang = "ko"; override val raw = "store-raw-tablet" }
@Config(qualifiers = "ja-rJP-w1280dp-h800dp-land-xhdpi") class StoreHomeTabJa : StoreHome() { override val lang = "ja"; override val raw = "store-raw-tablet" }
@Config(qualifiers = "b+zh+Hant+TW-w1280dp-h800dp-land-xhdpi") class StoreHomeTabZh : StoreHome() { override val lang = "zh"; override val raw = "store-raw-tablet" }
@Config(qualifiers = "en-rUS-w1280dp-h800dp-land-xhdpi") class StoreGalleryTabEn : StoreGallery() { override val lang = "en"; override val raw = "store-raw-tablet" }
@Config(qualifiers = "ko-rKR-w1280dp-h800dp-land-xhdpi") class StoreGalleryTabKo : StoreGallery() { override val lang = "ko"; override val raw = "store-raw-tablet" }
@Config(qualifiers = "ja-rJP-w1280dp-h800dp-land-xhdpi") class StoreGalleryTabJa : StoreGallery() { override val lang = "ja"; override val raw = "store-raw-tablet" }
@Config(qualifiers = "b+zh+Hant+TW-w1280dp-h800dp-land-xhdpi") class StoreGalleryTabZh : StoreGallery() { override val lang = "zh"; override val raw = "store-raw-tablet" }
