package com.yoshi0311.sharedledger.service.autofill

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat

/**
 * 알림 리스너 감시.
 * 삼성 기기에서 최근 앱 목록에서 스와이프로 닫으면 리스너가 다시 붙지 않고
 * 앱을 직접 열 때까지 알림을 놓친다. 15분마다 재연결을 요청해 스스로 복구한다.
 */
object ListenerWatchdog {
    private const val JOB_ID = 1001

    /** 알림 접근이 허용돼 있으면 리스너 재연결 요청 (이미 연결돼 있으면 영향 없음) */
    fun rebindIfGranted(context: Context) {
        if (context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)) {
            NotificationListenerService.requestRebind(
                ComponentName(context, AppNotificationListenerService::class.java)
            )
        }
    }

    /** 15분 주기 재연결 작업 등록 (재부팅 후에도 유지). 이미 등록돼 있으면 그대로 둔다. */
    fun schedule(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        if (scheduler.getPendingJob(JOB_ID) != null) return
        scheduler.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(context, ListenerRebindJobService::class.java))
                .setPeriodic(15 * 60 * 1000L)   // 시스템 최소 주기
                .setPersisted(true)
                .build()
        )
    }
}

class ListenerRebindJobService : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        ListenerWatchdog.rebindIfGranted(this)
        return false   // 즉시 끝나는 작업
    }

    override fun onStopJob(params: JobParameters?): Boolean = false
}
