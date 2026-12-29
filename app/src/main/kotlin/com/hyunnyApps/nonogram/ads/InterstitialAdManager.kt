package com.hyunnyApps.nonogram.ads

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 전면 광고. 퍼즐을 완성하고 결과 화면을 떠날 때만, [FullScreenAdPolicy] 가 허락할 때 보여준다.
 * 미리 한 개를 로드해 두고(1시간 지나면 새로 로드), 준비가 안 됐으면 기다리지 않고 그냥 넘어간다.
 * 모든 메서드는 메인 스레드에서 호출한다.
 */
class InterstitialAdManager(
    private val context: Context,
    private val ads: AdsManager,
    private val policy: FullScreenAdPolicy,
    private val scope: CoroutineScope,
    /** 지금까지 푼 퍼즐 수 (처음 쓰는 사용자 보호용) */
    private val solvedCount: () -> Int,
    private val unitId: String = AdConfig.INTERSTITIAL_ID,
) {
    private var ad: InterstitialAd? = null
    private var loadedAt = 0L
    private var loading = false
    private var retryJob: Job? = null
    private var failures = 0

    init {
        scope.launch(Dispatchers.Main) {
            ads.ready.first { it }
            load()
        }
    }

    private fun load() {
        if (!ads.ready.value || loading || ad != null) return
        loading = true
        InterstitialAd.load(context, unitId, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(loaded: InterstitialAd) {
                loading = false
                ad = loaded
                loadedAt = SystemClock.elapsedRealtime()
                failures = 0
            }

            override fun onAdFailedToLoad(error: LoadAdError) {
                loading = false
                Log.w(TAG, "load failed: ${error.code} ${error.message}")
                retryJob?.cancel()
                val delayMs = (30_000L shl failures.coerceAtMost(4)).coerceAtMost(300_000L)
                failures++
                retryJob = scope.launch(Dispatchers.Main) {
                    delay(delayMs)
                    load()
                }
            }
        })
    }

    /** 퍼즐 하나를 완성할 때마다. 오래된 광고는 완성 연출이 나오는 동안 새로 받아 둔다 */
    fun onPuzzleCompleted() {
        policy.onPuzzleCompleted()
        refreshIfExpired()
    }

    private fun refreshIfExpired() {
        if (ad != null && SystemClock.elapsedRealtime() - loadedAt > EXPIRY_MS) {
            ad = null
            load()
        }
    }

    /**
     * 결과 화면을 떠난 직후(목록·다음 퍼즐로 이동한 뒤) 호출. 보여줄 때가 됐고 광고가 준비돼 있으면 그 위에 띄운다.
     * 이동을 먼저 하므로 광고가 닫히면 이미 목적지 화면이다
     * (닫힘 콜백에서 이동하면 그 사이 화면이 다시 만들어진 경우 이동이 사라진다).
     * 준비가 안 됐으면 아무것도 하지 않는다 (사용자를 기다리게 하지 않음).
     * @return 광고를 띄웠으면 true
     */
    fun showIfDue(activity: Activity?): Boolean {
        refreshIfExpired()
        val current = ad
        if (activity == null || current == null || !policy.canShowInterstitial(solvedCount())) {
            if (current == null) load()
            return false
        }
        ad = null
        current.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                policy.onShowEnded()
                load()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                Log.w(TAG, "show failed: ${error.code} ${error.message}")
                policy.onShowEnded()
                load()
            }
        }
        policy.onShowStarted(FullScreenAdPolicy.Kind.INTERSTITIAL)
        current.show(activity)
        return true
    }

    private companion object {
        const val TAG = "InterstitialAd"
        /** 로드한 지 오래된 광고는 노출 실패·무효 노출이 될 수 있어 새로 받는다 */
        const val EXPIRY_MS = 60 * 60_000L
    }
}
