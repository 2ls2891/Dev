package com.hyunnyApps.nonogram.ads

import android.os.SystemClock

/**
 * 전면·앱 오프닝·보상형 광고가 겹치거나 너무 잦지 않도록 하는 빈도 규칙 (순수 계산, 단위 테스트 가능).
 * 간격 기록은 앱이 살아 있는 동안만 기억하고, 완성 횟수는 [onCountChanged] 로 저장해 앱을 새로 켜도 이어진다
 * (한 번에 한두 판만 하는 사용자도 완성 [INTERSTITIAL_EVERY]판마다 한 번이 되도록).
 *
 * 전면 광고
 *  - 퍼즐을 완성하고 결과 화면에서 "다음 퍼즐"·"목록으로"를 누를 때만 (자연스러운 쉬는 지점)
 *  - 완성 [INTERSTITIAL_EVERY]판마다 한 번
 * 앱 오프닝 광고
 *  - [APP_OPEN_MIN_BACKGROUND_MS] 이상 다른 앱에 있다가 돌아올 때만 (잠깐 전환할 때는 안 띄움)
 *  - [APP_OPEN_MIN_GAP_MS] 에 한 번까지
 * 공통
 *  - 퍼즐을 [NEW_USER_GRACE]개 풀기 전(처음 쓰는 사용자)에는 띄우지 않는다
 *  - 어떤 전면형 광고(보상형 포함)든 끝난 뒤 [MIN_GAP_MS] 안에는 띄우지 않는다
 *  - 다른 전면형 광고가 떠 있는 동안에는 띄우지 않는다
 */
class FullScreenAdPolicy(
    private val now: () -> Long = SystemClock::elapsedRealtime,
    /** 마지막 전면 광고 이후 완성 횟수가 바뀔 때마다 (저장용) */
    private val onCountChanged: (Int) -> Unit = {},
) {
    /** 지금 전면형 광고(전면·앱 오프닝·보상형)가 화면을 덮고 있는지 */
    var showing = false
        private set

    private var lastFullScreenAt: Long? = null
    private var lastAppOpenAt: Long? = null
    private var completionsSinceInterstitial = 0

    /** 지난 실행에서 저장한 완성 횟수를 이어받는다 (그 사이 완성한 판은 더한다) */
    fun restoreCompletions(saved: Int) {
        completionsSinceInterstitial += saved
    }

    fun onPuzzleCompleted() {
        completionsSinceInterstitial++
        onCountChanged(completionsSinceInterstitial)
    }

    fun canShowInterstitial(totalSolved: Int): Boolean =
        !showing && totalSolved >= NEW_USER_GRACE && completionsSinceInterstitial >= INTERSTITIAL_EVERY && gapPassed()

    fun canShowAppOpen(backgroundMs: Long, totalSolved: Int): Boolean =
        !showing && totalSolved >= NEW_USER_GRACE && backgroundMs >= APP_OPEN_MIN_BACKGROUND_MS && gapPassed() &&
            lastAppOpenAt.let { it == null || now() - it >= APP_OPEN_MIN_GAP_MS }

    /** 광고가 화면에 나타남 */
    fun onShowStarted(kind: Kind) {
        showing = true
        when (kind) {
            Kind.INTERSTITIAL -> {
                completionsSinceInterstitial = 0
                onCountChanged(0)
            }
            Kind.APP_OPEN -> lastAppOpenAt = now()
            Kind.REWARDED -> Unit
        }
    }

    /** 광고가 닫힘 (또는 표시 실패) */
    fun onShowEnded() {
        showing = false
        lastFullScreenAt = now()
    }

    private fun gapPassed() = lastFullScreenAt.let { it == null || now() - it >= MIN_GAP_MS }

    enum class Kind { INTERSTITIAL, APP_OPEN, REWARDED }

    companion object {
        const val NEW_USER_GRACE = 3
        const val INTERSTITIAL_EVERY = 3
        const val MIN_GAP_MS = 3 * 60_000L
        const val APP_OPEN_MIN_BACKGROUND_MS = 30 * 60_000L
        const val APP_OPEN_MIN_GAP_MS = 60 * 60_000L
    }
}
