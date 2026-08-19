package com.message.alarmbot.service.engine

import android.content.Context
import com.message.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.message.alarmbot.storage.database.party.dao.PartyDatabaseDao
import com.message.alarmbot.storage.database.quiz.dao.QuizDatabaseDao
import com.message.alarmbot.storage.database.topic.dao.TopicDatabaseDao
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@EntryPoint
@InstallIn(SingletonComponent::class)
interface CommandProcessorEntryPoint {
    fun commandProcessor(): CommandProcessor
}

@Module
@InstallIn(SingletonComponent::class)
object CommandProcessorModule {
    @Singleton
    @Provides
    fun provideCommandProcessor(
        @ApplicationContext context : Context,
        memberDatabaseDao : MemberDatabaseDao,
        topicDatabaseDao : TopicDatabaseDao,
        quizDatabaseDao : QuizDatabaseDao,
        partyDatabaseDao: PartyDatabaseDao
    ) : CommandProcessor {
        return CommandProcessor(context, memberDatabaseDao, topicDatabaseDao, quizDatabaseDao, partyDatabaseDao)
    }
}
