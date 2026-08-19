package com.message.alarmbot.service.scheduler.quiz

import android.content.Context
import android.content.Intent
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.message.alarmbot.service.AlarmBotNotificationListenerService
import com.message.alarmbot.diagnostics.logging.Logger

class QuizStartWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        Logger.e("[worker] QuizStartWorker work")
        val intent = Intent(AlarmBotNotificationListenerService.Actions.QUIZ_START)
            .setPackage(applicationContext.packageName)
        applicationContext.sendBroadcast(intent)
        return Result.success()
    }
}

class QuizEndWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        Logger.e("[worker] QuizEndWorker work")
        val intent = Intent(AlarmBotNotificationListenerService.Actions.QUIZ_END)
            .setPackage(applicationContext.packageName)
        applicationContext.sendBroadcast(intent)
        return Result.success()
    }
}
