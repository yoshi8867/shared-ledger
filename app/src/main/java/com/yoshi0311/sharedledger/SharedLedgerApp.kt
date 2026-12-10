package com.yoshi0311.sharedledger

import android.app.Application
import com.yoshi0311.sharedledger.auth.NaverSignInHelper
import com.yoshi0311.sharedledger.service.autofill.ListenerWatchdog
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class SharedLedgerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NaverSignInHelper.initialize(this)
        // 화면 없이 프로세스만 떠도 리스너를 다시 붙이고, 주기 감시 작업을 등록한다
        ListenerWatchdog.rebindIfGranted(this)
        ListenerWatchdog.schedule(this)
    }
}
