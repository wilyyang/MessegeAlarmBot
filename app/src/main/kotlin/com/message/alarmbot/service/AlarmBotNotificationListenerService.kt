package com.message.alarmbot.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.message.alarmbot.diagnostics.logging.Logger
import com.message.alarmbot.service.engine.CommandProcessor
import com.message.alarmbot.service.engine.CommandProcessorEntryPoint
import com.message.alarmbot.service.engine.model.Command
import com.message.alarmbot.service.engine.model.LikeWeeklyRanking
import com.message.alarmbot.service.engine.model.MacroKakaoTalkRoomNews
import com.message.alarmbot.service.engine.model.QuizEnd
import com.message.alarmbot.service.engine.model.QuizStart
import com.message.alarmbot.service.engine.model.ResetMemberPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AlarmBotNotificationListenerService : NotificationListenerService() {
    private lateinit var commandProcessor: CommandProcessor
    private lateinit var workScheduler: BotWorkScheduler
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val notificationParser = KakaoNotificationParser()

    private val scheduledCommands by lazy {
        listOf(
            ScheduledCommand(Actions.RESET_POINTS, ResetMemberPoint, reschedule = workScheduler::schedulePointReset),
            ScheduledCommand(Actions.WEEKLY_RANKING, LikeWeeklyRanking, reschedule = workScheduler::scheduleWeeklyRanking),
            ScheduledCommand(Actions.DAILY_NEWS, MacroKakaoTalkRoomNews, reschedule = workScheduler::scheduleDailyNews),
            ScheduledCommand(Actions.QUIZ_START, QuizStart, reschedule = workScheduler::scheduleQuizEnd),
            ScheduledCommand(Actions.QUIZ_END, QuizEnd, reschedule = workScheduler::scheduleQuizStart)
        )
    }

    override fun onCreate() {
        super.onCreate()
        Logger.i("알림 리스너 서비스를 시작합니다.")
        commandProcessor = EntryPointAccessors
            .fromApplication(applicationContext, CommandProcessorEntryPoint::class.java)
            .commandProcessor()
        workScheduler = BotWorkScheduler(this)
        startAsForegroundService()
        registerCommandReceivers()
        workScheduler.scheduleInitialWork()
    }

    override fun onDestroy() {
        Logger.w("알림 리스너 서비스를 종료합니다.")
        scheduledCommands.forEach { unregisterReceiver(it.receiver) }
        serviceScope.cancel()
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        val reply = notificationParser.parse(sbn) ?: return
        serviceScope.launch {
            commandProcessor.deliverNotification(
                chatRoomKey = reply.room,
                user = reply.sender,
                action = reply.action,
                text = reply.text
            )
        }
    }

    private fun registerCommandReceivers() {
        scheduledCommands.forEach { scheduled ->
            scheduled.receiver = CommandReceiver {
                commandProcessor.sendCommand(scheduled.command)
                scheduled.reschedule()
            }
            registerReceiver(
                scheduled.receiver,
                IntentFilter(scheduled.action),
                RECEIVER_NOT_EXPORTED
            )
        }
    }

    private fun startAsForegroundService() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                Foreground.CHANNEL_ID,
                Foreground.CHANNEL_TITLE,
                NotificationManager.IMPORTANCE_HIGH
            )
        )
        val notification = NotificationCompat.Builder(this, Foreground.CHANNEL_ID)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(false)
            .setOngoing(true)
            .setContentTitle(Foreground.CHANNEL_TITLE)
            .setContentText(Foreground.CONTENT_TEXT)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        startForeground(Foreground.SERVICE_ID, notification)
    }

    private data class ScheduledCommand(
        val action: String,
        val command: Command,
        val reschedule: () -> Unit,
        var receiver: BroadcastReceiver = CommandReceiver {}
    )

    private class CommandReceiver(private val onReceive: () -> Unit) : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = onReceive()
    }

    object Actions {
        const val RESET_POINTS = "com.message.alarmbot.RESET_POINTS"
        const val WEEKLY_RANKING = "com.message.alarmbot.LIKE_WEEKLY_RANKING"
        const val DAILY_NEWS = "com.message.alarmbot.DAILY_NEWS"
        const val QUIZ_START = "com.message.alarmbot.QUIZ_START"
        const val QUIZ_END = "com.message.alarmbot.QUIZ_END"
    }

    private object Foreground {
        const val CHANNEL_ID = "com.message.alarmbot.NotificationGroup"
        const val CHANNEL_TITLE = "AlarmBot"
        const val CONTENT_TEXT = "AlarmBot notification listener is running."
        const val SERVICE_ID = 18_541
    }
}
