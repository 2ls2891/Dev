package com.hyunnyApps.nonogram

import android.app.Application
import com.hyunnyApps.nonogram.reminder.DailyReminder

class NonogramApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // 다른 앱에 오래 있다가 돌아올 때의 앱 오프닝 광고
        container.appOpen.register()
        DailyReminder.createChannel(this)
    }
}
