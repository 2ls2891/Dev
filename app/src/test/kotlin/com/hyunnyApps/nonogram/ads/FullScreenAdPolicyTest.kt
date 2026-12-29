package com.hyunnyApps.nonogram.ads

import com.hyunnyApps.nonogram.ads.FullScreenAdPolicy.Companion.APP_OPEN_MIN_BACKGROUND_MS
import com.hyunnyApps.nonogram.ads.FullScreenAdPolicy.Companion.APP_OPEN_MIN_GAP_MS
import com.hyunnyApps.nonogram.ads.FullScreenAdPolicy.Companion.MIN_GAP_MS
import com.hyunnyApps.nonogram.ads.FullScreenAdPolicy.Kind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FullScreenAdPolicyTest {
    private var clock = 1_000_000L
    private val policy = FullScreenAdPolicy({ clock })

    private fun complete(n: Int) = repeat(n) { policy.onPuzzleCompleted() }

    private fun show(kind: Kind) {
        policy.onShowStarted(kind)
        policy.onShowEnded()
    }

    @Test
    fun interstitialEveryThirdCompletion() {
        complete(2)
        assertFalse(policy.canShowInterstitial(totalSolved = 10))
        complete(1)
        assertTrue(policy.canShowInterstitial(totalSolved = 10))
        show(Kind.INTERSTITIAL)
        // 횟수가 다시 0부터, 간격도 막 지남
        clock += MIN_GAP_MS
        complete(2)
        assertFalse(policy.canShowInterstitial(totalSolved = 10))
        complete(1)
        assertTrue(policy.canShowInterstitial(totalSolved = 10))
    }

    /** 하루 한 판씩만 풀고 앱을 꺼도 3판째에는 광고 차례가 된다 */
    @Test
    fun completionsCarryOverAppRestarts() {
        var saved = 0
        repeat(3) { launch ->
            val p = FullScreenAdPolicy({ clock }) { saved = it }.apply { restoreCompletions(saved) }
            p.onPuzzleCompleted()
            assertEquals(launch == 2, p.canShowInterstitial(totalSolved = 10))
        }
        val p = FullScreenAdPolicy({ clock }) { saved = it }.apply { restoreCompletions(saved) }
        p.onShowStarted(Kind.INTERSTITIAL)
        assertEquals(0, saved)
    }

    @Test
    fun newUsersSeeNoFullScreenAds() {
        complete(5)
        assertFalse(policy.canShowInterstitial(totalSolved = 2))
        assertFalse(policy.canShowAppOpen(APP_OPEN_MIN_BACKGROUND_MS, totalSolved = 2))
        assertTrue(policy.canShowInterstitial(totalSolved = 3))
    }

    @Test
    fun minimumGapAfterAnyFullScreenAdIncludingRewarded() {
        complete(3)
        show(Kind.REWARDED)
        assertFalse(policy.canShowInterstitial(totalSolved = 10))
        clock += MIN_GAP_MS - 1
        assertFalse(policy.canShowInterstitial(totalSolved = 10))
        clock += 1
        assertTrue(policy.canShowInterstitial(totalSolved = 10))
    }

    @Test
    fun nothingWhileAnotherAdIsShowing() {
        complete(3)
        policy.onShowStarted(Kind.REWARDED)
        assertFalse(policy.canShowInterstitial(totalSolved = 10))
        assertFalse(policy.canShowAppOpen(APP_OPEN_MIN_BACKGROUND_MS, totalSolved = 10))
    }

    @Test
    fun appOpenOnlyAfterLongBackgroundAndHourlyCap() {
        assertFalse(policy.canShowAppOpen(APP_OPEN_MIN_BACKGROUND_MS - 1, totalSolved = 10))
        assertTrue(policy.canShowAppOpen(APP_OPEN_MIN_BACKGROUND_MS, totalSolved = 10))
        show(Kind.APP_OPEN)
        clock += MIN_GAP_MS
        assertFalse(policy.canShowAppOpen(APP_OPEN_MIN_BACKGROUND_MS, totalSolved = 10))
        clock += APP_OPEN_MIN_GAP_MS
        assertTrue(policy.canShowAppOpen(APP_OPEN_MIN_BACKGROUND_MS, totalSolved = 10))
    }
}
