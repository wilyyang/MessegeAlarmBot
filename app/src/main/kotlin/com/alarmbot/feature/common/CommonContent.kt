package com.alarmbot.feature.common

import com.alarmbot.model.ChatRoomType
import com.alarmbot.model.PartyMemberState
import com.alarmbot.model.Rank
import com.alarmbot.engine.model.AdminRoomTextResponse
import com.alarmbot.engine.model.Command
import com.alarmbot.engine.model.Group1RoomTextResponse
import com.alarmbot.engine.model.Group2RoomTextResponse
import com.alarmbot.engine.model.MacroKakaoTalkRoomNews
import com.alarmbot.engine.model.Message
import com.alarmbot.engine.model.UpdateKakaoMembers
import com.alarmbot.feature.MessageHandler
import com.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.alarmbot.storage.database.member.model.AdminLogData
import com.alarmbot.storage.database.member.model.MemberData
import com.alarmbot.storage.database.member.model.SanctionData
import com.alarmbot.storage.database.party.dao.PartyDatabaseDao
import com.alarmbot.ui.SUPER_ADMIN_ME_APPLIED
import kotlinx.coroutines.channels.Channel

/** Handles room bridging, help, profiles and moderation commands. */
class CommonContent(
    override val commandChannel: Channel<Command>,
    private val memberDatabaseDao: MemberDatabaseDao,
    partyDatabaseDao: PartyDatabaseDao
) : MessageHandler {
    override val contentsName = "기본"
    private val profiles = MemberProfileFormatter(memberDatabaseDao, partyDatabaseDao)
    private val sanctions = SanctionCommandHandler(memberDatabaseDao, commandChannel)

    override suspend fun request(message: Message) {
        if (message !is Message.Talk) return
        val user = memberDatabaseDao.getMember(message.userId).firstOrNull()
        when (message.type) {
            ChatRoomType.GroupRoom1 -> handleMainRoom(message, user)
            ChatRoomType.GroupRoom2 -> handleSubRoom(message, user)
            else -> Unit
        }
    }

    private suspend fun handleMainRoom(message: Message.Talk, user: MemberData?) {
        val permissions = UserPermissions(user)
        when {
            message.text.startsWith(CommonKeyword.ROOM_BRIDGE_PREFIX) -> bridgeToSubRoom(message, user)
            message.text == CommonKeyword.HELP -> sendMain(CommonMessages.COMMAND_HELP)
            message.text == CommonKeyword.ADMIN_HELP -> showAdminHelp(user)
            message.text == CommonKeyword.PARTY_HELP -> sendMain(CommonMessages.PARTY_COMMAND_HELP)
            message.text == CommonKeyword.YOUTUBE_HELP -> sendMain(CommonMessages.YOUTUBE_COMMAND_HELP)
            message.text == CommonKeyword.RANK_HELP -> sendMain(CommonMessages.rankHelp())
            message.text == CommonKeyword.MAFIA_HELP -> sendMain(CommonMessages.MAFIA_GAME_RULE)
            message.text == CommonKeyword.MAFIA_MISSIONS -> sendMain(CommonMessages.mafiaMissionText())
            message.text == CommonKeyword.UPDATE_MEMBERS -> commandChannel.send(UpdateKakaoMembers)
            message.text == CommonKeyword.RUN_NEWS_TEST -> commandChannel.send(MacroKakaoTalkRoomNews)
            message.text.startsWith(CommonKeyword.PUBLIC_PROFILE) -> showPublicProfile(message)
            message.text.startsWith(CommonKeyword.ADMIN_PROFILE) && permissions.isAdmin ->
                showAdminProfile(message)
            message.text.startsWith(CommonKeyword.SANCTION_HISTORY) && permissions.isAdmin ->
                sanctions.showHistory(message)
            sanctions.matches(message.text) && permissions.isAdmin -> sanctions.apply(message)
            message.text.startsWith(CommonKeyword.APPOINT_ADMIN) && permissions.isSuperAdmin ->
                updateAdmin(message, appointed = true)
            message.text.startsWith(CommonKeyword.RELEASE_ADMIN) && permissions.isSuperAdmin ->
                updateAdmin(message, appointed = false)
        }
    }

    private suspend fun handleSubRoom(message: Message.Talk, user: MemberData?) {
        when {
            message.text.startsWith(CommonKeyword.ROOM_BRIDGE_PREFIX) -> bridgeToMainRoom(message, user)
            message.text == CommonKeyword.MAFIA_HELP -> sendSub(CommonMessages.MAFIA_GAME_RULE)
            message.text == CommonKeyword.MAFIA_MISSIONS -> sendSub(CommonMessages.mafiaMissionText())
        }
    }

    private suspend fun bridgeToSubRoom(message: Message.Talk, user: MemberData?) {
        bridge(message, user, CommonMessages.MAIN_ROOM_LABEL) { commandChannel.send(Group2RoomTextResponse(it)) }
    }

    private suspend fun bridgeToMainRoom(message: Message.Talk, user: MemberData?) {
        bridge(message, user, CommonMessages.SUB_ROOM_LABEL) { commandChannel.send(Group1RoomTextResponse(it)) }
    }

    private suspend fun bridge(
        message: Message.Talk,
        user: MemberData?,
        roomLabel: String,
        send: suspend (String) -> Unit
    ) {
        val name = user?.latestName ?: return
        val body = message.text.removePrefix(CommonKeyword.ROOM_BRIDGE_PREFIX).trim()
        if (body.isNotEmpty()) send(CommonMessages.bridgeAnnouncement(roomLabel, name, body))
    }

    private suspend fun showAdminHelp(user: MemberData?) {
        if (user?.userId == SUPER_ADMIN_ME_APPLIED && Rank.getRankByName(user.rank) != Rank.President) {
            memberDatabaseDao.updateMemberRank(user.userId, Rank.President.name, Rank.President.resetPoints)
            memberDatabaseDao.updateSuperAdmin(user.userId, true)
        }
        sendMain(CommonMessages.ADMIN_COMMAND_HELP)
    }

    private suspend fun showPublicProfile(message: Message.Talk) {
        val targetId = message.firstMentionId() ?: return
        profiles.publicProfile(targetId)?.let { sendMain(it) }
    }

    private suspend fun showAdminProfile(message: Message.Talk) {
        val targetId = message.firstMentionId() ?: return
        profiles.adminProfile(targetId)?.let {
            commandChannel.send(AdminRoomTextResponse(it))
        }
    }

    private suspend fun updateAdmin(message: Message.Talk, appointed: Boolean) {
        val targetId = message.firstMentionId() ?: return
        val target = memberDatabaseDao.getMember(targetId).firstOrNull() ?: return
        memberDatabaseDao.insertAdminLogData(AdminLogData(targetId, message.time, appointed))
        memberDatabaseDao.updateAdmin(targetId, appointed)
        val rank = if (appointed) Rank.Minister else Rank.getRankByPoint(target.likes - target.dislikes)
        memberDatabaseDao.updateMemberRank(target.userId, rank.name, rank.resetPoints)
        val response = if (appointed) {
            "${target.latestName}님이 부방으로 임명되었습니다."
        } else {
            "${target.latestName}님이 부방에서 해제되었습니다."
        }
        sendMain(response)
    }

    private suspend fun sendMain(text: String) = commandChannel.send(Group1RoomTextResponse(text))
    private suspend fun sendSub(text: String) = commandChannel.send(Group2RoomTextResponse(text))
    private fun Message.Talk.firstMentionId() = mentionIds.firstOrNull()

    private data class UserPermissions(private val member: MemberData?) {
        val isSuperAdmin = member?.isSuperAdmin == true
        val isAdmin = isSuperAdmin || member?.isAdmin == true
    }
}
