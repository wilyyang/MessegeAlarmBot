package com.message.alarmbot.service.handler.common

import com.message.alarmbot.service.engine.model.Command
import com.message.alarmbot.service.engine.model.Group1RoomTextResponse
import com.message.alarmbot.service.engine.model.Message
import com.message.alarmbot.service.timing.toTimeFormatDate
import com.message.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.message.alarmbot.storage.database.member.model.SanctionData
import kotlinx.coroutines.channels.Channel

class SanctionCommandHandler(
    private val members: MemberDatabaseDao,
    private val commands: Channel<Command>
) {
    fun matches(text: String) = SanctionType.entries.any { text.startsWith(it.prefix) }

    suspend fun showHistory(message: Message.Talk) {
        val targetId = message.mentionIds.firstOrNull() ?: return
        val target = members.getMember(targetId).firstOrNull() ?: return
        val history = buildString {
            appendLine("${target.latestName} 제재 (${target.sanctionCount})")
            members.getSanctionDataAll(target.userId).forEach { sanction ->
                val date = (sanction.eventAt * MILLIS_PER_SECOND).toTimeFormatDate()
                val giver = members.getMemberName(sanction.giverId)
                appendLine("$date $giver : ${sanction.sanctionCount} (${sanction.reason})")
            }
        }.trimEnd()
        commands.send(Group1RoomTextResponse(history))
    }

    suspend fun apply(message: Message.Talk) {
        val type = SanctionType.entries.firstOrNull { message.text.startsWith(it.prefix) } ?: return
        val targetId = message.mentionIds.firstOrNull() ?: return
        val target = members.getMember(targetId).firstOrNull() ?: return
        val parsed = parseSanction(message.text, type, target.latestName) ?: return
        val total = (target.sanctionCount + parsed.sanctionCount).coerceAtLeast(0)
        members.updateMemberSanctionCount(target.userId, total)
        members.insertSanctionData(
            SanctionData(
                userId = target.userId,
                eventAt = message.time,
                giverId = message.userId,
                reason = parsed.reason.orEmpty(),
                sanctionCount = parsed.sanctionCount.toLong()
            )
        )
        commands.send(
            Group1RoomTextResponse(
                "${target.latestName} 님이 ${type.title}로 제재 $total 회 상태 입니다."
            )
        )
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
    }
}
