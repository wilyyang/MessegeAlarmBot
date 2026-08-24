package com.alarmbot.engine

import android.app.Notification
import android.app.Person
import android.content.Context
import com.alarmbot.model.ChatRoomKey
import com.alarmbot.engine.model.Command
import com.alarmbot.engine.usecase.UseCaseParty
import com.alarmbot.engine.usecase.UseCasePoint
import com.alarmbot.feature.MessageHandler
import com.alarmbot.feature.bot.BotContent
import com.alarmbot.feature.common.CommonContent
import com.alarmbot.feature.mafia.MafiaGameContent
import com.alarmbot.feature.party.PartyContent
import com.alarmbot.feature.point.PointContent
import com.alarmbot.feature.quiz.QuizContent
import com.alarmbot.feature.topic.TopicContent
import com.alarmbot.feature.media.MediaContent
import com.alarmbot.core.kakao.ChatLogsObserver
import com.alarmbot.core.kakao.ChatMembersObserver
import com.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.alarmbot.storage.database.party.dao.PartyDatabaseDao
import com.alarmbot.storage.database.quiz.dao.QuizDatabaseDao
import com.alarmbot.storage.database.topic.dao.TopicDatabaseDao
import com.alarmbot.util.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/**
 * Wires independent bot components together.
 *
 * Business rules live in handlers/use-cases; notification routing, Kakao event
 * persistence, member synchronization and command execution are delegated to
 * focused collaborators so this class remains an easy-to-read lifecycle map.
 */
class CommandProcessor(
    applicationContext: Context,
    memberDatabaseDao: MemberDatabaseDao,
    topicDatabaseDao: TopicDatabaseDao,
    quizDatabaseDao: QuizDatabaseDao,
    partyDatabaseDao: PartyDatabaseDao
) {
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val commands = Channel<Command>()
    private val replyActions = ChatReplyActionRegistry(applicationContext)
    private val membersObserver = ChatMembersObserver()

    private val pointUseCase = UseCasePoint(memberDatabaseDao = memberDatabaseDao)
    private val partyUseCase = UseCaseParty(
        partyDatabaseDao = partyDatabaseDao,
        memberDatabaseDao = memberDatabaseDao
    )
    private val quizHandler = QuizContent(commands, quizDatabaseDao, memberDatabaseDao)
    private val handlers: List<MessageHandler> = listOf(
        CommonContent(commands, memberDatabaseDao, partyDatabaseDao),
        quizHandler,
        BotContent(commands, memberDatabaseDao),
        PointContent(commands, memberDatabaseDao, pointUseCase),
        TopicContent(commands, topicDatabaseDao, memberDatabaseDao),
        PartyContent(commands, memberDatabaseDao, partyUseCase),
        MediaContent(commands, applicationContext),
        MafiaGameContent(commands, scope)
    )

    private val memberSynchronizer = MemberSynchronizer(
        memberDatabaseDao = memberDatabaseDao,
        onCommand = commands::send
    )
    private val messageEventProcessor = MessageEventProcessor(
        memberDatabaseDao = memberDatabaseDao,
        handlers = handlers,
        onCommand = commands::send
    )
    private val commandExecutor = CommandExecutor(
        context = applicationContext,
        replyActions = replyActions,
        pointUseCase = pointUseCase,
        quizHandler = quizHandler,
        membersObserver = membersObserver
    )

    init {
        observeMembers()
        observeMessages(memberDatabaseDao)
        consumeCommands()
    }

    fun deliverNotification(
        chatRoomKey: ChatRoomKey,
        @Suppress("UNUSED_PARAMETER") user: Person,
        action: Notification.Action,
        @Suppress("UNUSED_PARAMETER") text: String
    ) {
        replyActions.register(chatRoomKey, action)
    }

    fun sendCommand(command: Command) {
        scope.launch { commands.send(command) }
    }

    private fun observeMembers() {
        scope.launch {
            membersObserver.observeChatMembers().collect(memberSynchronizer::synchronize)
        }
    }

    private fun observeMessages(memberDatabaseDao: MemberDatabaseDao) {
        scope.launch {
            while (true) {
                try {
                    val observer = ChatLogsObserver { userId ->
                        memberDatabaseDao.getMemberName(userId).firstOrNull()
                            ?: membersObserver.getChatMember(userId)?.nickName
                            ?: UNKNOWN_MEMBER_NAME
                    }
                    observer.observeChatLogs().collect(messageEventProcessor::process)
                } catch (error: Throwable) {
                    Logger.e(
                        "[kakao.db] 메시지 감시 재시도: ${error::class.simpleName}: ${error.message}"
                    )
                    delay(3000.milliseconds)
                }
            }
        }
    }

    private fun consumeCommands() {
        scope.launch {
            for (command in commands) {
                commandExecutor.execute(command)
                delay(command.delayMilliSeconds.milliseconds)
            }
        }
    }

    private companion object {
        const val UNKNOWN_MEMBER_NAME = "알수없음"
    }
}
