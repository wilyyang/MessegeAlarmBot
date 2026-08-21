package com.alarmbot.feature.topic

import com.alarmbot.engine.model.Command
import com.alarmbot.engine.model.Group1RoomTextResponse
import com.alarmbot.engine.model.Message
import com.alarmbot.feature.MessageHandler
import com.alarmbot.model.ChatRoomType
import com.alarmbot.model.Rank
import com.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.alarmbot.storage.database.topic.dao.TopicDatabaseDao
import com.alarmbot.storage.database.topic.model.TopicData
import com.alarmbot.storage.database.topic.model.TopicReplyData
import kotlinx.coroutines.channels.Channel

class TopicContent(
    override val commandChannel: Channel<Command>,
    private val topicDatabaseDao: TopicDatabaseDao,
    private val memberDatabaseDao: MemberDatabaseDao
) : MessageHandler {
    override val contentsName: String = "주제"

    override suspend fun request(message: Message) {
        if (message.type == ChatRoomType.GroupRoom1) {
            val user = memberDatabaseDao.getMember(message.userId).getOrNull(0)
            val isSuperAdmin = user?.isSuperAdmin ?: false
            val isAdmin = isSuperAdmin || user?.isAdmin ?: false
            val rank = if (user != null) Rank.getRankByName(user.rank) else Rank.Unemployed

            if (message is Message.Talk) {
                when {
                    message.text.startsWith("${TopicKeyword.KEYWORD}${TopicKeyword.ADD} ") -> {
                        if (rank.tier < 0) {
                            commandChannel.send(Group1RoomTextResponse(text = TopicMessages.insufficientTier(rank)))
                            return
                        }

                        val updateTime = System.currentTimeMillis()
                        val topicText = message.text.substringAfter(" ", missingDelimiterValue = "")

                        val key = topicDatabaseDao.insertTopic(TopicData(
                            updateTime = updateTime,
                            userKey = message.userId,
                            userName = message.userName,
                            topic = topicText
                        ))
                        commandChannel.send(Group1RoomTextResponse(text = TopicMessages.topicAdded(key)))
                    }

                    message.text.startsWith("${TopicKeyword.KEYWORD}${TopicKeyword.RECOMMEND}") -> {
                        if (rank.tier < 0) {
                            commandChannel.send(Group1RoomTextResponse(text = TopicMessages.insufficientTier(rank)))
                            return
                        }

                        val number = message.text.substringAfter(" ", missingDelimiterValue = "").toIntOrNull()
                        val topic = if (number == null) {
                            topicDatabaseDao.getRandomTopic()
                        } else {
                            topicDatabaseDao.getSelectTopic(number.toLong())
                        }

                        val recommendTopicText = topic?.let {
                            val authorName = memberDatabaseDao.getMember(it.userKey).getOrNull(0)?.latestName ?: "-"
                            val replyList = topicDatabaseDao.getSelectReplyList(it.idx)
                            val resolvedReplies = replyList.map { reply ->
                                reply to (memberDatabaseDao.getMember(reply.userKey).getOrNull(0)?.latestName ?: reply.userName)
                            }
                            TopicMessages.recommendation(it, authorName, TopicMessages.replies(resolvedReplies))
                        } ?: TopicMessages.NO_TOPICS
                        commandChannel.send(Group1RoomTextResponse(text = recommendTopicText))
                    }

                    message.text.startsWith("${TopicKeyword.KEYWORD}${TopicKeyword.RECOMMEND_LIST}") -> {
                        if (rank.tier < 0) {
                            commandChannel.send(Group1RoomTextResponse(text = TopicMessages.insufficientTier(rank)))
                            return
                        }

                        val page = message.text.substringAfter(" ", missingDelimiterValue = "").toIntOrNull()
                        if (page == null) {
                            return
                        } else {
                            val (start, end) = if (page == 0) 1 to 9 else page * 10 to page * 10 + 9

                            val topics = topicDatabaseDao.getSelectTopics(start.toLong(), end.toLong())
                            val topicsTexts = if (topics.isEmpty()) {
                                TopicMessages.NO_TOPICS
                            } else {
                                TopicMessages.topicListHeader(start, end) +
                                    topics.joinToString("\n\n") { topic ->
                                        val topicText = if (topic.topic.length <= TopicKeyword.BRIEF_MAX_LENGTH) {
                                            topic.topic
                                        } else {
                                            topic.topic.take(TopicKeyword.BRIEF_MAX_LENGTH) + "..."
                                        }
                                        TopicMessages.topicListEntry(topic.idx, topicText)
                                    }
                            }
                            commandChannel.send(Group1RoomTextResponse(text = topicsTexts))
                        }
                    }

                    message.text.startsWith("${TopicKeyword.KEYWORD}${TopicKeyword.DELETE} ") -> {
                        if (rank.tier < 4) {
                            commandChannel.send(Group1RoomTextResponse(text = TopicMessages.insufficientTier(rank)))
                            return
                        }

                        val replyNumber = message.text.substringAfter("-", "").toIntOrNull()
                        val topicNumber = if (replyNumber == null) {
                            message.text.substringAfter(" ", "").toIntOrNull()
                        } else {
                            message.text.substringAfter(" ", "").substringBefore("-", "").toIntOrNull()
                        }
                        val responseText = if (topicNumber == null) {
                            TopicMessages.DELETE_NUMBER_REQUIRED
                        } else {
                            if (replyNumber == null) {
                                val deleteNumber = topicDatabaseDao.deleteTopic(topicNumber.toLong())
                                topicDatabaseDao.deleteReplyLists(topicNumber.toLong())
                                if (deleteNumber > 0) {
                                    TopicMessages.topicDeleted(topicNumber)
                                } else {
                                    TopicMessages.NO_TOPIC_TO_DELETE
                                }
                            } else {
                                val deleteResult = topicDatabaseDao.deleteReplyTopicOrderNumber(topicNumber.toLong(), replyNumber - 1)
                                if (deleteResult > 0) {
                                    TopicMessages.replyDeleted(topicNumber, replyNumber)
                                } else {
                                    TopicMessages.NO_REPLY_TO_DELETE
                                }
                            }
                        }
                        commandChannel.send(Group1RoomTextResponse(text = responseText))
                    }

                    message.replyMessage?.startsWith(TopicKeyword.REPLY_PREFIX) == true -> {
                        if (rank.tier < 0) {
                            commandChannel.send(Group1RoomTextResponse(text = TopicMessages.insufficientTier(rank)))
                            return
                        }

                        val topicKey = message.replyMessage.substring(TopicKeyword.REPLY_PREFIX.length, message.replyMessage.indexOf('.')).toLongOrNull()
                        if (topicKey != null) {
                            topicDatabaseDao.insertReplyTopic(TopicReplyData(
                                topicKey = topicKey,
                                updateTime = System.currentTimeMillis(),
                                userKey = message.userId,
                                userName = message.userName,
                                reply = message.text
                            ))
                            commandChannel.send(Group1RoomTextResponse(text = TopicMessages.REPLY_ADDED))
                        }
                    }
                }
            }
        }
    }
}
