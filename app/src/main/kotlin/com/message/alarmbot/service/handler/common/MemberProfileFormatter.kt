package com.message.alarmbot.service.handler.common

import com.message.alarmbot.model.PartyMemberState
import com.message.alarmbot.model.Rank
import com.message.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.message.alarmbot.storage.database.member.model.MemberData
import com.message.alarmbot.storage.database.party.dao.PartyDatabaseDao

/** Builds member text in one place so public/admin profiles cannot drift apart. */
class MemberProfileFormatter(
    private val members: MemberDatabaseDao,
    private val parties: PartyDatabaseDao
) {
    suspend fun publicProfile(userId: Long): String? = profile(userId, includeAudit = false)
    suspend fun adminProfile(userId: Long): String? = profile(userId, includeAudit = true)

    private suspend fun profile(userId: Long, includeAudit: Boolean): String? {
        val member = members.getMember(userId).firstOrNull() ?: return null
        val party = parties.getParty(member.partyId)
        return buildString {
            appendLine("닉네임 : ${member.latestName} ${member.adminBadge()}")
            appendLine()
            appendLine("당 : ${party?.name ?: NO_PARTY} ${member.partyRole()}")
            appendLine("직업 : ${Rank.getRankByName(member.rank).korName}")
            appendLine("포인트 : ${member.giftPoints}")
            appendLine("좋아요 : ${member.likes}")
            appendLine("싫어요 : ${member.dislikes}")
            appendLine("주간 좋아요 : ${member.likesWeekly}")
            append("주간 싫어요 : ${member.dislikesWeekly}")
            if (includeAudit) appendAudit(member)
        }
    }

    private suspend fun StringBuilder.appendAudit(member: MemberData) {
        val names = members.getNicknameDataAll(member.userId).joinToString(",") { it.nickName }
        appendLine().appendLine()
        appendLine("톡 횟수 : ${member.talkCount}")
        appendLine("입장 횟수 : ${member.enterCount}")
        appendLine("강퇴 횟수 : ${member.kickCount}")
        appendLine("제재 횟수 : ${member.sanctionCount}")
        appendLine("톡 삭제 횟수 : ${member.deleteTalkCount}")
        appendLine("1:1 톡 변경 횟수 : ${member.chatProfileCount}")
        appendLine()
        append("닉네임 변경 이력 : $names")
    }

    private fun MemberData.adminBadge() = if (isSuperAdmin || isAdmin) ADMIN_BADGE else ""
    private fun MemberData.partyRole() =
        if (partyState == PartyMemberState.PartyLeader) PARTY_LEADER_BADGE else ""

    private companion object {
        const val ADMIN_BADGE = "[관리자]"
        const val PARTY_LEADER_BADGE = "대표"
        const val NO_PARTY = "없음"
    }
}

