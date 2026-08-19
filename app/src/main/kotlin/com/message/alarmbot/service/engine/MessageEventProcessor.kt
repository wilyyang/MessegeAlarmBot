package com.message.alarmbot.service.engine

import com.message.alarmbot.diagnostics.logging.Logger
import com.message.alarmbot.model.Rank
import com.message.alarmbot.service.engine.model.AdminRoomTextResponse
import com.message.alarmbot.service.engine.model.Command
import com.message.alarmbot.service.engine.model.Message
import com.message.alarmbot.service.handler.MessageHandler
import com.message.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.message.alarmbot.storage.database.member.model.AdminLogData
import com.message.alarmbot.storage.database.member.model.DeleteTalkData
import com.message.alarmbot.storage.database.member.model.EnterData
import com.message.alarmbot.storage.database.member.model.KickData
import com.message.alarmbot.storage.database.member.model.SanctionData
import com.message.alarmbot.ui.lastMessages

/** Persists Kakao events and forwards talk messages to content handlers. */
class MessageEventProcessor(
    private val memberDatabaseDao: MemberDatabaseDao,
    private val handlers: List<MessageHandler>,
    private val onCommand: suspend (Command) -> Unit
) {
    suspend fun process(message: Message) {
        when (message) {
            is Message.Event.DeleteMessage -> processDelete(message)
            is Message.Event.ManageEvent.AppointManagerEvent -> processManager(message, true)
            is Message.Event.ManageEvent.ReleaseManagerEvent -> processManager(message, false)
            is Message.Event.ManageEvent.EnterEvent -> processEnter(message)
            is Message.Event.ManageEvent.KickEvent -> processKick(message)
            is Message.Talk -> processTalk(message)
            else -> Unit
        }
    }

    private suspend fun processDelete(message: Message.Event.DeleteMessage) {
        Logger.d("[message.delete][${message.type.roomKey}] ${message.userName} ${message.deleteMessage}")
        memberDatabaseDao.insertDeleteTalkData(
            DeleteTalkData(message.userId, message.time, message.deleteMessage)
        )
        memberDatabaseDao.incrementDeleteTalkCount(message.userId)
        onCommand(AdminRoomTextResponse("메시지가 삭제됨 : ${message.deleteMessage} (${message.userName})"))
    }

    private suspend fun processManager(
        message: Message.Event.ManageEvent,
        appointed: Boolean
    ) {
        Logger.d("[message.manager][${message.type.roomKey}] ${message.targetName}, ${if (appointed) "appointment" else "release"}")
        val target = memberDatabaseDao.getMember(message.targetId).firstOrNull() ?: return
        memberDatabaseDao.insertAdminLogData(AdminLogData(target.userId, message.time, appointed))
        memberDatabaseDao.updateAdmin(target.userId, appointed)
        val rank = if (appointed) Rank.Minister else Rank.getRankByPoint(target.likes - target.dislikes)
        memberDatabaseDao.updateMemberRank(target.userId, rank.name, rank.resetPoints)
    }

    private suspend fun processEnter(message: Message.Event.ManageEvent.EnterEvent) {
        Logger.d("[message.enter][${message.type.roomKey}] ${message.targetName}")
        memberDatabaseDao.insertEnterData(EnterData(message.targetId, message.time))
        memberDatabaseDao.incrementEnterCount(message.targetId)
        val names = memberDatabaseDao.getNicknameDataAll(message.targetId)
            .joinToString(",") { it.nickName }
        onCommand(AdminRoomTextResponse("유저가 입장함 : $names (${message.targetName})"))
    }

    private suspend fun processKick(message: Message.Event.ManageEvent.KickEvent) {
        Logger.d("[message.kick][${message.type.roomKey}] ${message.targetName}")
        memberDatabaseDao.insertKickData(KickData(message.targetId, message.time))
        memberDatabaseDao.incrementKickCount(message.targetId)
        val member = memberDatabaseDao.getMember(message.targetId).firstOrNull() ?: return
        val reduction = member.sanctionCount.coerceAtMost(MAX_KICK_SANCTION_REDUCTION)
        memberDatabaseDao.updateMemberSanctionCount(member.userId, member.sanctionCount - reduction)
        memberDatabaseDao.insertSanctionData(
            SanctionData(
                userId = member.userId,
                eventAt = message.time,
                giverId = message.userId,
                reason = KICK_REASON,
                sanctionCount = -reduction
            )
        )
    }

    private suspend fun processTalk(message: Message.Talk) {
        rememberRecentTalk(message)
        Logger.d("[message.talk][${message.type.roomKey}][${message.userId}] ${message.userName} ${message.text}")
        memberDatabaseDao.incrementTalkCount(message.userId)
        handlers.forEach { it.request(message) }
    }

    private fun rememberRecentTalk(message: Message.Talk) {
        lastMessages.add(0, "[${message.type.roomKey}][${message.userId}] ${message.userName}")
        while (lastMessages.size > RECENT_MESSAGE_LIMIT) lastMessages.removeLast()
    }

    private companion object {
        const val RECENT_MESSAGE_LIMIT = 4
        const val MAX_KICK_SANCTION_REDUCTION = 4L
        const val KICK_REASON = "강퇴당함"
    }
}
