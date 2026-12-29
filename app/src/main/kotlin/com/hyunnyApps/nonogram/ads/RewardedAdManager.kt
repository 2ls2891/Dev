package com.hyunnyApps.nonogram.ads

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class RewardedState { NOT_READY, LOADING, READY }

/**
 * 보상형 광고 (힌트 충전). 미리 한 개를 로드해 두고, 보여준 뒤에는 다음 광고를 다시 로드한다.
 * 로드한 지 1시간이 지난 광고는 앱으로 돌아올 때(또는 필요해질 때) 새로 받는다.
 * 로드 실패 시 30초 → 1분 → 2분 … (최대 5분) 간격으로 재시도한다.
 * 모든 메서드는 메인 스레드에서 호출한다.
 */
class RewardedAdManager(
    private val context: Context,
    private val ads: AdsManager,
    private val scope: CoroutineScope,
    /** 보상형도 전면을 덮으므로 다른 광고와 간격 규칙을 함께 쓴다 */
    private val policy: FullScreenAdPolicy,
    private val unitId: String = AdConfig.REWARDED_ID,
) {
    private var ad: RewardedAd? = null
    private var loadedAt = 0L
    private var retryJob: Job? = null
    private var failures = 0
    private val _state = MutableStateFlow(RewardedState.NOT_READY)
    val state: StateFlow<RewardedState> = _state.asStateFlow()

    init {
        scope.launch(Dispatchers.Main) {
            ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) = refreshIfExpired()
            })
            ads.ready.first { it }
            load()
        }
    }

    /** 오래된 광고를 띄우면 표시에 실패하거나 수익이 안 잡힌다 → 버리고 새로 받는다 */
    private fun refreshIfExpired() {
        if (ad == null || SystemClock.elapsedRealtime() - loadedAt <= EXPIRY_MS) return
        ad = null
        _state.value = RewardedState.NOT_READY
        load()
    }

    private fun load() {
        if (!ads.ready.value || _state.value != RewardedState.NOT_READY) return
        _state.value = RewardedState.LOADING
        RewardedAd.load(context, unitId, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
            override fun onAdLoaded(loaded: RewardedAd) {
                ad = loaded
                loadedAt = SystemClock.elapsedRealtime()
                failures = 0
                _state.value = RewardedState.READY
            }

            override fun onAdFailedToLoad(error: LoadAdError) {
                Log.w(TAG, "load failed: ${error.code} ${error.message}")
                ad = null
                _state.value = RewardedState.NOT_READY
                scheduleRetry()
            }
        })
    }

    private fun scheduleRetry() {
        retryJob?.cancel()
        val delayMs = (30_000L shl failures.coerceAtMost(4)).coerceAtMost(300_000L)
        failures++
        retryJob = scope.launch(Dispatchers.Main) {
            delay(delayMs)
            load()
        }
    }

    /** 광고가 필요해질 것 같을 때(예: 힌트 소진 안내를 띄울 때) 실패 대기 중이면 바로 다시 로드한다 */
    fun preload() {
        refreshIfExpired()
        if (_state.value == RewardedState.NOT_READY) {
            retryJob?.cancel()
            load()
        }
    }

    /**
     * 광고를 보여준다. 준비되지 않았으면 false (이때 로드를 재촉한다).
     * @param onRewarded 사용자가 끝까지 시청해 보상을 받을 때 1회 호출
     * @param onClosed 광고가 닫히거나 표시에 실패했을 때 호출
     */
    fun show(activity: Activity, onRewarded: () -> Unit, onClosed: () -> Unit = {}): Boolean {
        refreshIfExpired()
        val current = ad
        if (current == null) {
            preload()
            return false
        }
        ad = null
        _state.value = RewardedState.NOT_READY
        current.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                policy.onShowEnded()
                onClosed()
                load()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                Log.w(TAG, "show failed: ${error.code} ${error.message}")
                policy.onShowEnded()
                onClosed()
                load()
            }
        }
        policy.onShowStarted(FullScreenAdPolicy.Kind.REWARDED)
        current.show(activity) { onRewarded() }
        return true
    }

    private companion object {
        const val TAG = "RewardedAd"
        /** Google 권장: 보상형 광고는 로드 후 1시간 안에만 보여준다 */
        const val EXPIRY_MS = 60 * 60_000L
    }
}
