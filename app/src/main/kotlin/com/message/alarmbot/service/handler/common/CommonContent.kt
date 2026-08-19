package com.message.alarmbot.service.handler.common

import com.message.alarmbot.model.ChatRoomType
import com.message.alarmbot.model.PartyMemberState
import com.message.alarmbot.model.Rank
import com.message.alarmbot.service.engine.model.AdminRoomTextResponse
import com.message.alarmbot.service.engine.model.Command
import com.message.alarmbot.service.engine.model.Group1RoomTextResponse
import com.message.alarmbot.service.engine.model.Group2RoomTextResponse
import com.message.alarmbot.service.engine.model.MacroKakaoTalkRoomNews
import com.message.alarmbot.service.engine.model.Message
import com.message.alarmbot.service.engine.model.UpdateKakaoMembers
import com.message.alarmbot.service.handler.MessageHandler
import com.message.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.message.alarmbot.storage.database.member.model.AdminLogData
import com.message.alarmbot.storage.database.member.model.MemberData
import com.message.alarmbot.storage.database.member.model.SanctionData
import com.message.alarmbot.storage.database.party.dao.PartyDatabaseDao
import com.message.alarmbot.ui.SUPER_ADMIN_ME_APPLIED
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
            message.text.startsWith(ROOM_BRIDGE_PREFIX) -> bridgeToSubRoom(message, user)
            message.text == Commands.HELP -> sendMain(COMMAND_HELP)
            message.text == Commands.ADMIN_HELP -> showAdminHelp(user)
            message.text == Commands.PARTY_HELP -> sendMain(PARTY_COMMAND_HELP)
            message.text == Commands.YOUTUBE_HELP -> sendMain(YOUTUBE_COMMAND_HELP)
            message.text == Commands.RANK_HELP -> sendMain(rankHelp())
            message.text == Commands.MAFIA_HELP -> sendMain(MAFIA_GAME_RULE)
            message.text == Commands.MAFIA_MISSIONS -> sendMain(mafiaMissionText())
            message.text == Commands.UPDATE_MEMBERS -> commandChannel.send(UpdateKakaoMembers)
            message.text == Commands.RUN_NEWS_TEST -> commandChannel.send(MacroKakaoTalkRoomNews)
            message.text.startsWith(Commands.PUBLIC_PROFILE) -> showPublicProfile(message)
            message.text.startsWith(Commands.ADMIN_PROFILE) && permissions.isAdmin ->
                showAdminProfile(message)
            message.text.startsWith(Commands.SANCTION_HISTORY) && permissions.isAdmin ->
                sanctions.showHistory(message)
            sanctions.matches(message.text) && permissions.isAdmin -> sanctions.apply(message)
            message.text.startsWith(Commands.APPOINT_ADMIN) && permissions.isSuperAdmin ->
                updateAdmin(message, appointed = true)
            message.text.startsWith(Commands.RELEASE_ADMIN) && permissions.isSuperAdmin ->
                updateAdmin(message, appointed = false)
        }
    }

    private suspend fun handleSubRoom(message: Message.Talk, user: MemberData?) {
        when {
            message.text.startsWith(ROOM_BRIDGE_PREFIX) -> bridgeToMainRoom(message, user)
            message.text == Commands.MAFIA_HELP -> sendSub(MAFIA_GAME_RULE)
            message.text == Commands.MAFIA_MISSIONS -> sendSub(mafiaMissionText())
        }
    }

    private suspend fun bridgeToSubRoom(message: Message.Talk, user: MemberData?) {
        bridge(message, user, "메인방") { commandChannel.send(Group2RoomTextResponse(it)) }
    }

    private suspend fun bridgeToMainRoom(message: Message.Talk, user: MemberData?) {
        bridge(message, user, "서브방") { commandChannel.send(Group1RoomTextResponse(it)) }
    }

    private suspend fun bridge(
        message: Message.Talk,
        user: MemberData?,
        roomLabel: String,
        send: suspend (String) -> Unit
    ) {
        val name = user?.latestName ?: return
        val body = message.text.removePrefix(ROOM_BRIDGE_PREFIX).trim()
        if (body.isNotEmpty()) send("[$roomLabel $name] $body")
    }

    private suspend fun showAdminHelp(user: MemberData?) {
        if (user?.userId == SUPER_ADMIN_ME_APPLIED && Rank.getRankByName(user.rank) != Rank.President) {
            memberDatabaseDao.updateMemberRank(user.userId, Rank.President.name, Rank.President.resetPoints)
            memberDatabaseDao.updateSuperAdmin(user.userId, true)
        }
        sendMain(ADMIN_COMMAND_HELP)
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

    private object Commands {
        const val HELP = ".?"
        const val ADMIN_HELP = ".? 관리자"
        const val PARTY_HELP = ".? 정당"
        const val YOUTUBE_HELP = ".? 유튜브"
        const val RANK_HELP = ".? 직업"
        const val MAFIA_HELP = ".? 마피아"
        const val MAFIA_MISSIONS = ".미션"
        const val UPDATE_MEMBERS = ".업데이트"
        const val RUN_NEWS_TEST = ".테스트"
        const val PUBLIC_PROFILE = ".조회"
        const val ADMIN_PROFILE = "조회"
        const val SANCTION_HISTORY = ".제재내역"
        const val APPOINT_ADMIN = ".임명"
        const val RELEASE_ADMIN = ".해제"
    }

    private companion object {
        const val ROOM_BRIDGE_PREFIX = "!"
    }
}
