package com.alarmbot.feature.bot

import com.alarmbot.feature.MessageHandler
import com.alarmbot.feature.bot.AiBotConfig.BOT_ID
import com.alarmbot.feature.bot.AiBotConfig.CHAT_BOT_ID
import com.alarmbot.feature.bot.AiBotConfig.MESSAGE_TEXT_LIMIT
import com.alarmbot.feature.bot.AiBotConfig.REQUEST_POINT
import com.alarmbot.feature.bot.AiBotConfig.REQUEST_SUMMARY_POINT
import com.alarmbot.model.ChatRoomType
import com.alarmbot.model.FOLDING_TEXT
import com.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.alarmbot.engine.model.Command
import com.alarmbot.engine.model.Group1RoomTextResponse
import com.alarmbot.engine.model.Message
import com.alarmbot.util.logging.Logger
import kotlinx.coroutines.channels.Channel

class BotContent(
    override val commandChannel : Channel<Command>,
    private val memberDatabaseDao : MemberDatabaseDao
) : MessageHandler {
    override val contentsName : String = "봇"
    private val messageCache : MutableList<ChatTurn> = mutableListOf()

    override suspend fun request(message : Message) {
        val user = memberDatabaseDao.getMember(message.userId).getOrNull(0)
        if (message.type == ChatRoomType.GroupRoom1 && message is Message.Talk
            && message.userId != BOT_ID && message.userId != CHAT_BOT_ID && user != null
        ) {
            messageCache += ChatTurn(AiBotConfig.ROLE_USER, "#${user.latestName}# ${message.text.take(MESSAGE_TEXT_LIMIT)}")
            while (messageCache.size > AiBotConfig.MAX_MESSAGE_SIZE) {
                messageCache.removeAt(0)
            }

            if (message.text.startsWith(AiBotConfig.BOT_SUMMARY_START_PREFIX) &&
                message.text.length <= MESSAGE_TEXT_LIMIT
            ) {
                if (user.giftPoints >= REQUEST_SUMMARY_POINT) {
                    val response = handleBotSummaryQuestion("#${user.latestName}# ${message.text}")
                    if (response != null) {
                        memberDatabaseDao.updateMemberGiftPoints(user.userId, user.giftPoints - REQUEST_SUMMARY_POINT)
                        commandChannel.send(Group1RoomTextResponse("[요약]${FOLDING_TEXT}\n$response"))
                    }
                } else {
                    commandChannel.send(Group1RoomTextResponse(BotMessages.needSummaryPoints(REQUEST_SUMMARY_POINT, user.giftPoints)))
                }
            } else if (message.text.startsWith(AiBotConfig.BOT_START_PREFIX) && message.text.length < AiBotConfig.REQUEST_TEXT_LIMIT
            ) {
                if (user.giftPoints >= REQUEST_POINT) {
                    val question = message.text.substring(AiBotConfig.BOT_START_PREFIX.length).trim()
                    if (question.isBlank()) return

                    val response = handleBotQuestion("#${user.latestName}# $question")
                    if (response != null) {
                        memberDatabaseDao.updateMemberGiftPoints(user.userId, user.giftPoints - REQUEST_POINT)
                        commandChannel.send(Group1RoomTextResponse(response))
                    }
                } else {
                    commandChannel.send(Group1RoomTextResponse(BotMessages.needQuestionPoints(REQUEST_POINT, user.giftPoints)))
                }
            }
        }
    }

    private suspend fun handleBotQuestion(question : String) : String? {
        try {
            val replyText = GeminiClient.generate(
                BotMessages.systemPrompt,
                messageCache + ChatTurn(AiBotConfig.ROLE_USER, question)
            ).orEmpty()

            if (replyText.isNotEmpty()) {
                messageCache += ChatTurn(AiBotConfig.ROLE_MODEL, replyText)
                return replyText
            }
        } catch (e : Exception) {
            Logger.e("[ai.error] ${e.message}")
        }
        return null
    }

    private suspend fun handleBotSummaryQuestion(question : String) : String? {
        try {
            return GeminiClient.generate(
                BotMessages.summaryPrompt,
                messageCache + ChatTurn(AiBotConfig.ROLE_USER, question)
            )
        } catch (e : Exception) {
            Logger.e("[ai.error] ${e.message}")
        }
        return null
    }
}