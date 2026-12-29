package com.hyunnyApps.nonogram

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.hyunnyApps.nonogram.ads.AdsManager
import com.hyunnyApps.nonogram.ads.AppOpenAdManager
import com.hyunnyApps.nonogram.ads.FullScreenAdPolicy
import com.hyunnyApps.nonogram.ads.InterstitialAdManager
import com.hyunnyApps.nonogram.ads.ConsentManager
import com.hyunnyApps.nonogram.ads.RewardedAdManager
import com.hyunnyApps.nonogram.data.ContentRepository
import com.hyunnyApps.nonogram.data.PlayerRepository
import com.hyunnyApps.nonogram.data.ProgressRepository
import com.hyunnyApps.nonogram.feedback.SoundManager
import com.hyunnyApps.nonogram.review.ReviewPrompter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

/** 앱 수명 동안 하나씩만 존재하는 객체들 (수동 DI). ViewModel 팩토리가 여기서 의존성을 꺼낸다. */
class AppContainer(app: Application) {
    /** 화면이 사라져도 끝나야 하는 작업(저장 등)용 */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val content = ContentRepository(app.assets)
    val progress = ProgressRepository(app.filesDir, appScope)
    val player = PlayerRepository(app)

    val consent = ConsentManager(app)
    val ads = AdsManager(app, consent, appScope)
    /** 전면형 광고(전면·앱 오프닝·보상형) 빈도 규칙 */
    val adPolicy = FullScreenAdPolicy(onCountChanged = { n -> appScope.launch { player.setCompletionsSinceAd(n) } }).also { policy ->
        appScope.launch(Dispatchers.Main) { policy.restoreCompletions(player.completionsSinceAd.first()) }
    }
    private val solvedCount = { progress.statuses.value.values.count { it.everSolved } }
    val rewarded = RewardedAdManager(app, ads, appScope, adPolicy)
    val interstitial = InterstitialAdManager(app, ads, adPolicy, appScope, solvedCount)
    val appOpen = AppOpenAdManager(app, ads, adPolicy, appScope, solvedCount)
    val review = ReviewPrompter(app, player, appScope, solvedCount) { today() }

    val sound = SoundManager(app).also { s ->
        appScope.launch { player.soundOn.collect { s.enabled = it } }
    }

    /** 테스트에서 바꿀 수 있도록 오늘 날짜 공급자를 한 곳에 둔다 */
    var today: () -> LocalDate = { LocalDate.now() }
}
