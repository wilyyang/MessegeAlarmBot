package com.message.alarmbot.service

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.message.alarmbot.diagnostics.logging.Logger
import com.message.alarmbot.service.scheduler.member.MemberLikeWeeklyRankingWorker
import com.message.alarmbot.service.scheduler.member.MemberPointResetWorker
import com.message.alarmbot.service.scheduler.news.DailyNewsWorker
import com.message.alarmbot.service.scheduler.quiz.QuizEndWorker
import com.message.alarmbot.service.scheduler.quiz.QuizStartWorker
import java.util.Calendar
import java.util.concurrent.TimeUnit

class BotWorkScheduler(context: Context) {
    private val workManager = WorkManager.getInstance(context)

    fun scheduleInitialWork() {
        schedulePointReset()
        scheduleWeeklyRanking()
        scheduleDailyNews()
        scheduleQuizStart()
    }

    fun schedulePointReset() = enqueue<MemberPointResetWorker>(
        WorkNames.POINT_RESET,
        ScheduleClock.delayToDaily(hour = 6),
        "point.reset"
    )

    fun scheduleWeeklyRanking() = enqueue<MemberLikeWeeklyRankingWorker>(
        WorkNames.WEEKLY_RANKING,
        ScheduleClock.delayToWeekly(Calendar.FRIDAY, hour = 20),
        "weekly.ranking"
    )

    fun scheduleDailyNews() = enqueue<DailyNewsWorker>(
        WorkNames.DAILY_NEWS,
        ScheduleClock.delayToDaily(hour = 19),
        "daily.news"
    )

    fun scheduleQuizStart() = enqueue<QuizStartWorker>(
        WorkNames.QUIZ_START,
        ScheduleClock.delayToMinuteSlot(listOf(5, 25, 45)),
        "quiz.start"
    )

    fun scheduleQuizEnd() = enqueue<QuizEndWorker>(
        WorkNames.QUIZ_END,
        ScheduleClock.delayToMinuteSlot(listOf(15, 35, 55)),
        "quiz.end"
    )

    private inline fun <reified T : ListenableWorker> enqueue(
        uniqueName: String,
        delayMillis: Long,
        logName: String
    ) {
        Logger.i("[time.$logName] delay=${TimeUnit.MILLISECONDS.toMinutes(delayMillis)}m")
        val request = OneTimeWorkRequestBuilder<T>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniqueWork(uniqueName, ExistingWorkPolicy.REPLACE, request)
    }

    private object WorkNames {
        const val POINT_RESET = "MemberPointResetWorker"
        const val WEEKLY_RANKING = "MemberLikeWeeklyRankingWorker"
        const val DAILY_NEWS = "DailyNewsWorker"
        const val QUIZ_START = "QuizStartWorker"
        const val QUIZ_END = "QuizEndWorker"
    }
}

private object ScheduleClock {
    fun delayToDaily(hour: Int, minute: Int = 0): Long = delayUntil {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        if (before(Calendar.getInstance())) add(Calendar.DAY_OF_YEAR, 1)
    }

    fun delayToWeekly(dayOfWeek: Int, hour: Int): Long = delayUntil {
        set(Calendar.DAY_OF_WEEK, dayOfWeek)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 0)
        if (before(Calendar.getInstance())) add(Calendar.WEEK_OF_YEAR, 1)
    }

    fun delayToMinuteSlot(slots: List<Int>): Long {
        require(slots.isNotEmpty())
        return delayUntil {
            val currentMinute = get(Calendar.MINUTE)
            val nextMinute = slots.firstOrNull { currentMinute < it } ?: run {
                add(Calendar.HOUR_OF_DAY, 1)
                slots.first()
            }
            set(Calendar.MINUTE, nextMinute)
        }
    }

    private fun delayUntil(configure: Calendar.() -> Unit): Long {
        val now = Calendar.getInstance()
        val next = Calendar.getInstance().apply {
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            configure()
        }
        return next.timeInMillis - now.timeInMillis
    }
}
