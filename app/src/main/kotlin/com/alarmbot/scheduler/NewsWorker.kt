package com.alarmbot.scheduler

import android.content.Context
import android.content.Intent
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.alarmbot.notification.AlarmBotNotificationListenerService
import com.alarmbot.diagnostics.logging.Logger

class DailyNewsWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        Logger.e("[worker] DailyNewsWorker work")
        val intent = Intent(AlarmBotNotificationListenerService.Actions.DAILY_NEWS)
            .setPackage(applicationContext.packageName)
        applicationContext.sendBroadcast(intent)
        return Result.success()
    }
}
