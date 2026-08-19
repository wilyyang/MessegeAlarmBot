package com.message.alarmbot.service.handler.bot

import com.google.ai.client.generativeai.type.Content
import com.google.ai.client.generativeai.type.content
import com.message.alarmbot.service.handler.MessageHandler
import com.message.alarmbot.service.handler.bot.AiBotConfig.BOT_ID
import com.message.alarmbot.service.handler.bot.AiBotConfig.CHAT_BOT_ID
import com.message.alarmbot.service.handler.bot.AiBotConfig.MESSAGE_TEXT_LIMIT
import com.message.alarmbot.service.handler.bot.AiBotConfig.REQUEST_POINT
import com.message.alarmbot.service.handler.bot.AiBotConfig.REQUEST_SUMMARY_POINT
import com.message.alarmbot.model.ChatRoomType
import com.message.alarmbot.model.FOLDING_TEXT
import com.message.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.message.alarmbot.service.engine.model.Command
import com.message.alarmbot.service.engine.model.Group1RoomTextResponse
import com.message.alarmbot.service.engine.model.Message
import com.message.alarmbot.diagnostics.logging.Logger
import kotlinx.coroutines.channels.Channel

class BotContent(
    override val commandChannel : Channel<Command>,
    private val memberDatabaseDao : MemberDatabaseDao
) : MessageHandler {
    override val contentsName : String = "봇"
    private val messageCache : MutableList<Content> = mutableListOf()

    override suspend fun request(message : Message) {
        val user = memberDatabaseDao.getMember(message.userId).getOrNull(0)
        if (message.type == ChatRoomType.GroupRoom1 && message is Message.Talk
            && message.userId != BOT_ID && message.userId != CHAT_BOT_ID && user != null
        ) {
            messageCache += content { role = ROLE_USER; text("#${user.latestName}# ${message.text.take(MESSAGE_TEXT_LIMIT)}") }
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
                    commandChannel.send(Group1RoomTextResponse("요약하려면 $REQUEST_SUMMARY_POINT 포인트가 필요합니다. (현재 포인트 : ${user.giftPoints})"))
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
                    commandChannel.send(Group1RoomTextResponse("질문하려면 $REQUEST_POINT 포인트가 필요합니다. (현재 포인트 : ${user.giftPoints})"))
                }
            }
        }
    }

    private suspend fun handleBotQuestion(question : String) : String? {
        try {
            val chat = generativeModel.startChat(
                history = listOf(systemPrompt) + messageCache
            )
            val response = chat.sendMessage(question)
            val replyText = response.text?.trim().orEmpty()

            if (replyText.isNotEmpty()) {
                messageCache += content { role = ROLE_MODEL; text(replyText) }
                return replyText
            }
        } catch (e : Exception) {
            Logger.e("[ai.error] ${e.message}")
        }
        return null
    }

    private suspend fun handleBotSummaryQuestion(question : String) : String? {
        try {
            val chat = generativeModel.startChat(
                history = listOf(summaryPrompt) + messageCache
            )
            val response = chat.sendMessage(question)
            val replyText = response.text?.trim().orEmpty()
            return replyText
        } catch (e : Exception) {
            Logger.e("[ai.error] ${e.message}")
        }
        return null
    }
}