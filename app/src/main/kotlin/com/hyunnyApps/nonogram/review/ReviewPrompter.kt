package com.hyunnyApps.nonogram.review

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.play.core.review.ReviewManagerFactory
import com.hyunnyApps.nonogram.data.PlayerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Google Play 앱 내 평점·리뷰 요청.
 *  - 퍼즐을 [MIN_SOLVED]개 이상 푼 뒤, 결과 화면을 떠날 때(그때 전면 광고를 띄우지 않은 경우만) 요청한다
 *  - 한 번 요청하면 [MIN_GAP_DAYS]일 동안 다시 묻지 않는다
 *  - 창을 실제로 띄울지는 Play 가 정한다(할당량, 이미 리뷰함 등). 띄웠는지·별점은 앱이 알 수 없다
 *  - Play 스토어에서 설치한 앱에서만 창이 뜬다 (디버그·adb 설치에서는 아무 일도 없음)
 * 모든 메서드는 메인 스레드에서 호출한다.
 */
class ReviewPrompter(
    context: Context,
    private val player: PlayerRepository,
    private val scope: CoroutineScope,
    /** 지금까지 푼 퍼즐 수 */
    private val solvedCount: () -> Int,
    private val today: () -> LocalDate,
) {
    private val manager = ReviewManagerFactory.create(context)
    private var asking = false

    fun maybeAsk(activity: Activity?) {
        if (activity == null || asking || solvedCount() < MIN_SOLVED) return
        asking = true
        scope.launch(Dispatchers.Main) {
            val day = today().toEpochDay()
            val last = player.reviewAskedDay.first()
            if (last != null && day - last < MIN_GAP_DAYS) {
                asking = false
                return@launch
            }
            manager.requestReviewFlow().addOnCompleteListener { request ->
                if (!request.isSuccessful || activity.isFinishing || activity.isDestroyed) {
                    // Play 스토어가 없거나 오래된 기기 등: 조용히 넘어간다
                    if (!request.isSuccessful) Log.w(TAG, "review request failed", request.exception)
                    asking = false
                    return@addOnCompleteListener
                }
                scope.launch { player.setReviewAskedDay(day) }
                manager.launchReviewFlow(activity, request.result).addOnCompleteListener { asking = false }
            }
        }
    }

    private companion object {
        const val TAG = "Review"
        const val MIN_SOLVED = 5
        const val MIN_GAP_DAYS = 60L
    }
}
