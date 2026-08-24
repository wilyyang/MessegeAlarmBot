package com.alarmbot.scheduler

import android.content.Context
import android.content.Intent
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.alarmbot.core.notification.AlarmBotNotificationListenerService
import com.alarmbot.util.logging.Logger

class MemberPointResetWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        Logger.e("[worker] MemberPointResetWorker work")
        val intent = Intent(AlarmBotNotificationListenerService.Actions.RESET_POINTS)
            .setPackage(applicationContext.packageName)
        applicationContext.sendBroadcast(intent)
        return Result.success()
    }
}

class MemberLikeWeeklyRankingWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        Logger.e("[worker] MemberLikeWeeklyRankingWorker work")
        val intent = Intent(AlarmBotNotificationListenerService.Actions.WEEKLY_RANKING)
            .setPackage(applicationContext.packageName)
        applicationContext.sendBroadcast(intent)
        return Result.success()
    }
}
