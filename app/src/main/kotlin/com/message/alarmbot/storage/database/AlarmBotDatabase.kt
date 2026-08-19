package com.message.alarmbot.storage.database

import android.content.Context
import android.os.Environment
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.message.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.message.alarmbot.storage.database.member.model.*
import com.message.alarmbot.storage.database.party.dao.PartyDatabaseDao
import com.message.alarmbot.storage.database.party.model.PartyData
import com.message.alarmbot.storage.database.party.model.PartyLog
import com.message.alarmbot.storage.database.party.model.PartyRule
import com.message.alarmbot.storage.database.quiz.dao.QuizDatabaseDao
import com.message.alarmbot.storage.database.quiz.model.QuizData
import com.message.alarmbot.storage.database.topic.dao.TopicDatabaseDao
import com.message.alarmbot.storage.database.topic.model.TopicData
import com.message.alarmbot.storage.database.topic.model.TopicReplyData
import java.io.File

@Database(
    version = 1,
    exportSchema = true,
    entities = [
        MemberData::class,
        NicknameData::class,
        AdminLogData::class,
        ChatProfileData::class,
        DeleteTalkData::class,
        EnterData::class,
        KickData::class,
        SanctionData::class,
        LikeData::class,
        DislikeData::class,
        PartyChangeData::class,

        TopicData::class,
        TopicReplyData::class,

        QuizData::class,

        PartyData::class,
        PartyRule::class,
        PartyLog::class,
    ]
)
abstract class AlarmBotDatabase : RoomDatabase() {
    abstract fun memberDatabaseDao() : MemberDatabaseDao
    abstract fun topicDatabaseDao() : TopicDatabaseDao
    abstract fun quizDatabaseDao() : QuizDatabaseDao
    abstract fun partyDatabaseDao() : PartyDatabaseDao


    companion object {

        @Volatile
        private var instance : AlarmBotDatabase? = null

        fun create(contextApplication : Context) : AlarmBotDatabase {
            return instance ?: synchronized(this) {
                val externalPath = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "ChatBot/chatbot.db")
                val databaseHelper = Room.databaseBuilder(
                    contextApplication,
                    AlarmBotDatabase::class.java,
                    externalPath.absolutePath
                )
                .build()

                instance = databaseHelper
                databaseHelper
            }
        }

    }
}
