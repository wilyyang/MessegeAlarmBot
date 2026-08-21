package com.alarmbot.feature.point

import com.alarmbot.engine.model.Command
import com.alarmbot.engine.model.Group1RoomTextResponse
import com.alarmbot.engine.model.Message
import com.alarmbot.engine.usecase.UseCasePoint
import com.alarmbot.feature.MessageHandler
import com.alarmbot.model.ChatRoomType
import com.alarmbot.storage.database.member.dao.MemberDatabaseDao
import kotlinx.coroutines.channels.Channel

class PointContent(
    override val commandChannel: Channel<Command>,
    private val memberDatabaseDao: MemberDatabaseDao,
    private val useCasePoint: UseCasePoint
) : MessageHandler {
    override val contentsName: String = "포인트"

    override suspend fun request(message: Message) {
        if (message.type == ChatRoomType.GroupRoom1 && message is Message.Talk) {
            when (message.text) {
                PointKeyword.RANKING -> sendOverallRanking()
                PointKeyword.RANKING_WEEKLY -> sendWeeklyRanking()
                else -> if (message.text.startsWith(PointKeyword.LIKE_PREFIX) ||
                    message.text.startsWith(PointKeyword.DISLIKE_PREFIX)
                ) {
                    givePoint(message)
                }
            }
        }
    }

    private suspend fun sendOverallRanking() {
        val (likes, dislikes) = useCasePoint.getTop10MembersByLikesAndDislikes()
        commandChannel.send(Group1RoomTextResponse(PointMessages.overallRanking(likes, dislikes)))
    }

    private suspend fun sendWeeklyRanking() {
        val (likesWeekly, dislikesWeekly) = useCasePoint.getTop10MembersByLikesAndDislikesWeekly()
        commandChannel.send(Group1RoomTextResponse(PointMessages.weeklyRanking(likesWeekly, dislikesWeekly)))
    }

    private suspend fun givePoint(message: Message.Talk) {
        val user = memberDatabaseDao.getMember(message.userId).getOrNull(0)
        val targetId = message.mentionIds.getOrNull(0)
        if (user == null || targetId == null) return

        if (user.userId == targetId) {
            commandChannel.send(Group1RoomTextResponse(PointMessages.SELF_TARGET_ERROR))
            return
        }

        val point = parseLikeCommand(message.text) ?: return
        val isLike = message.text.startsWith(PointKeyword.LIKE_PREFIX)
        val isLikeText = if (isLike) PointKeyword.LIKE_LABEL else PointKeyword.DISLIKE_LABEL
        val target = if (isLike) {
            useCasePoint.giveLikePoint(user, point, targetId)
        } else {
            useCasePoint.giveDislikePoint(user, point, targetId)
        }

        if (target != null) {
            val newRank = useCasePoint.updateMemberRank(target)
            commandChannel.send(
                Group1RoomTextResponse(
                    PointMessages.likeGiven(
                        giverName = user.latestName,
                        targetName = target.latestName,
                        isLikeText = isLikeText,
                        point = point,
                        currentScore = if (isLike) target.likes else target.dislikes,
                        previousRankName = target.rank,
                        newRank = newRank
                    )
                )
            )
        } else {
            commandChannel.send(Group1RoomTextResponse(PointMessages.noPointOrTarget(user.latestName, user.giftPoints)))
        }
    }

    private fun parseLikeCommand(input: String): Long? {
        val parts = input.split(" ").filter { it.isNotBlank() }
        return if (parts.size < 2) null else {
            val point = parts[1].toLongOrNull()
            if (point == null) {
                10
            } else {
                if (point <= 0 || point > 10000) {
                    null
                } else {
                    point
                }
            }
        }
    }
}
