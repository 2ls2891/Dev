package com.hyunnyApps.nonogram.ads

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.appopen.AppOpenAd
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 앱 오프닝 광고. 다른 앱에 오래 있다가([FullScreenAdPolicy.APP_OPEN_MIN_BACKGROUND_MS]) 돌아올 때만 보여준다.
 *  - 앱을 처음 켤 때(콜드 스타트)는 보여주지 않는다: 동의 양식·첫 화면과 겹치고, 광고 로드를 기다리게 되므로
 *  - 돌아온 순간 광고가 준비돼 있을 때만 보여준다 (기다리게 하지 않음). 로드한 지 4시간이 지난 광고는 버린다
 * [register] 는 Application.onCreate 에서 한 번 호출한다.
 */
class AppOpenAdManager(
    private val app: Application,
    private val ads: AdsManager,
    private val policy: FullScreenAdPolicy,
    private val scope: CoroutineScope,
    /** 지금까지 푼 퍼즐 수 (처음 쓰는 사용자 보호용) */
    private val solvedCount: () -> Int,
    private val unitId: String = AdConfig.APP_OPEN_ID,
) : DefaultLifecycleObserver, Application.ActivityLifecycleCallbacks {
    private var ad: AppOpenAd? = null
    private var loadedAt = 0L
    private var loading = false
    private var retryJob: Job? = null
    private var failures = 0
    private var backgroundSince: Long? = null
    private var currentActivity: Activity? = null
    private val main = Handler(Looper.getMainLooper())

    fun register() {
        app.registerActivityLifecycleCallbacks(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        scope.launch(Dispatchers.Main) {
            ads.ready.first { it }
            load()
        }
    }

    private fun load() {
        if (!ads.ready.value || loading || ad != null) return
        loading = true
        AppOpenAd.load(app, unitId, AdRequest.Builder().build(), object : AppOpenAd.AppOpenAdLoadCallback() {
            override fun onAdLoaded(loaded: AppOpenAd) {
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

    // ---- 앱 전체가 화면에서 사라짐 / 돌아옴 ----

    override fun onStop(owner: LifecycleOwner) {
        backgroundSince = SystemClock.elapsedRealtime()
    }

    override fun onStart(owner: LifecycleOwner) {
        // 콜드 스타트에는 backgroundSince 가 없다 → 보여주지 않음
        val since = backgroundSince ?: return
        backgroundSince = null
        val away = SystemClock.elapsedRealtime() - since
        // 화면(액티비티)이 다시 시작된 뒤에 띄운다
        main.post { showIfDue(away) }
    }

    private fun showIfDue(away: Long) {
        if (ad != null && SystemClock.elapsedRealtime() - loadedAt > EXPIRY_MS) ad = null
        val current = ad
        val activity = currentActivity
        if (current == null) {
            load()
            return
        }
        if (activity == null || !policy.canShowAppOpen(away, solvedCount())) return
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
        policy.onShowStarted(FullScreenAdPolicy.Kind.APP_OPEN)
        current.show(activity)
    }

    // ---- 지금 화면에 있는 액티비티 (광고 액티비티는 제외) ----

    override fun onActivityStarted(activity: Activity) {
        if (!activity.javaClass.name.startsWith("com.google.android.gms.ads")) currentActivity = activity
    }

    override fun onActivityDestroyed(activity: Activity) {
        if (currentActivity === activity) currentActivity = null
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    private companion object {
        const val TAG = "AppOpenAd"
        /** Google 권장: 앱 오프닝 광고는 로드 후 4시간 안에만 보여준다 */
        const val EXPIRY_MS = 4 * 60 * 60_000L
    }
}
