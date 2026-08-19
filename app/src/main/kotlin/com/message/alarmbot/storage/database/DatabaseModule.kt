package com.message.alarmbot.storage.database

import android.content.Context
import com.message.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.message.alarmbot.storage.database.party.dao.PartyDatabaseDao
import com.message.alarmbot.storage.database.quiz.dao.QuizDatabaseDao
import com.message.alarmbot.storage.database.topic.dao.TopicDatabaseDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Singleton
    @Provides
    fun provideDatabase(
        @ApplicationContext context : Context
    ) = AlarmBotDatabase.create(context)

    @Singleton
    @Provides
    fun provideMemberDatabaseDao(databaseHelper : AlarmBotDatabase) : MemberDatabaseDao = databaseHelper.memberDatabaseDao()

    @Singleton
    @Provides
    fun provideTopicDatabaseDao(databaseHelper : AlarmBotDatabase) : TopicDatabaseDao = databaseHelper.topicDatabaseDao()

    @Singleton
    @Provides
    fun provideQuizDatabaseDao(databaseHelper : AlarmBotDatabase) : QuizDatabaseDao = databaseHelper.quizDatabaseDao()

    @Singleton
    @Provides
    fun providePartyDatabaseDao(databaseHelper : AlarmBotDatabase) : PartyDatabaseDao = databaseHelper.partyDatabaseDao()
}
