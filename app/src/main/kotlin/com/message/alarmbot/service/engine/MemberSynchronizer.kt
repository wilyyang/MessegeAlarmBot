package com.message.alarmbot.service.engine

import com.message.alarmbot.model.PartyMemberState
import com.message.alarmbot.model.Rank
import com.message.alarmbot.model.TEMP_PROFILE_TYPE
import com.message.alarmbot.model.inNotTalkType
import com.message.alarmbot.service.engine.model.AdminRoomTextResponse
import com.message.alarmbot.service.engine.model.Command
import com.message.alarmbot.service.kakao.model.ChatMember
import com.message.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.message.alarmbot.storage.database.member.model.ChatProfileData
import com.message.alarmbot.storage.database.member.model.MemberData
import com.message.alarmbot.storage.database.member.model.NicknameData
import com.message.alarmbot.ui.SUPER_ADMIN_ME_APPLIED

/** Reconciles Kakao's member snapshot with the local member database. */
class MemberSynchronizer(
    private val memberDatabaseDao: MemberDatabaseDao,
    private val onCommand: suspend (Command) -> Unit
) {
    suspend fun synchronize(members: List<ChatMember>) {
        val savedMembers = memberDatabaseDao.getMembersAll().associateBy(MemberData::userId)
        members.forEach { incoming ->
            val saved = savedMembers[incoming.userId]
            if (saved == null) insert(incoming) else update(saved, incoming)
        }
    }

    private suspend fun update(saved: MemberData, incoming: ChatMember) {
        if (incoming.nickName != saved.latestName) updateNickname(incoming)
        if (incoming.type != saved.profileType) updateProfile(saved, incoming)
    }

    private suspend fun updateNickname(member: ChatMember) {
        memberDatabaseDao.insertNickNameData(
            NicknameData(member.userId, now(), member.nickName)
        )
        memberDatabaseDao.updateLatestName(member.userId, member.nickName)
        val history = memberDatabaseDao.getNicknameDataAll(member.userId)
            .joinToString(",", transform = NicknameData::nickName)
        onCommand(AdminRoomTextResponse("닉네임 변경 : $history"))
    }

    private suspend fun updateProfile(saved: MemberData, incoming: ChatMember) {
        if (incoming.type == TEMP_PROFILE_TYPE) return
        memberDatabaseDao.updateProfileType(incoming.userId, incoming.type)

        val wasAvailable = !inNotTalkType(saved.profileType)
        val isAvailable = !inNotTalkType(incoming.type)
        if (wasAvailable == isAvailable) return

        memberDatabaseDao.insertChatProfileData(
            ChatProfileData(incoming.userId, now(), isAvailable)
        )
        if (isAvailable) {
            memberDatabaseDao.incrementChatProfile(incoming.userId)
            onCommand(AdminRoomTextResponse("1:1 톡 가능 프로필로 변경됨 (${incoming.nickName})"))
        }
    }

    private suspend fun insert(member: ChatMember) {
        val createdAt = now()
        val isTalkAvailable = !inNotTalkType(member.type)
        memberDatabaseDao.insertNickNameData(
            NicknameData(member.userId, createdAt, member.nickName)
        )
        if (isTalkAvailable) {
            memberDatabaseDao.insertChatProfileData(
                ChatProfileData(member.userId, createdAt, true)
            )
        }
        memberDatabaseDao.insertMember(member.toMemberData(createdAt, isTalkAvailable))
    }

    private fun ChatMember.toMemberData(createdAt: Long, talkAvailable: Boolean) = MemberData(
        userId = userId,
        createAt = createdAt,
        profileType = type,
        latestName = nickName,
        isSuperAdmin = userId == SUPER_ADMIN_ME_APPLIED,
        isAdmin = false,
        chatProfileCount = if (talkAvailable) 1 else 0,
        talkCount = 0,
        deleteTalkCount = 0,
        enterCount = 1,
        kickCount = 0,
        sanctionCount = 0,
        likes = 0,
        dislikes = 0,
        likesWeekly = 0,
        dislikesWeekly = 0,
        giftPoints = INITIAL_MEMBER_POINTS,
        resetPoints = INITIAL_MEMBER_POINTS,
        rank = if (userId == SUPER_ADMIN_ME_APPLIED) Rank.President.name else Rank.Unemployed.name,
        partyId = NO_PARTY_ID,
        partyState = PartyMemberState.None,
        joinTime = NO_JOIN_TIME,
        partyResetPoints = 0L
    )

    private fun now() = System.currentTimeMillis()

    private companion object {
        const val INITIAL_MEMBER_POINTS = 10L
        const val NO_PARTY_ID = 0L
        const val NO_JOIN_TIME = -1L
    }
}
