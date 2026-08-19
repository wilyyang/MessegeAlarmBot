package com.message.alarmbot.service.handler.party

import com.message.alarmbot.model.ChatRoomType
import com.message.alarmbot.model.Rank
import com.message.alarmbot.service.engine.model.Command
import com.message.alarmbot.service.engine.model.Group1RoomTextResponse
import com.message.alarmbot.service.engine.model.Message
import com.message.alarmbot.service.engine.usecase.PartyCreateResult
import com.message.alarmbot.service.engine.usecase.PartyDescriptionResult
import com.message.alarmbot.service.engine.usecase.PartyDissolveResult
import com.message.alarmbot.service.engine.usecase.PartyMemberEvent
import com.message.alarmbot.service.engine.usecase.PartyRenameResult
import com.message.alarmbot.service.engine.usecase.PartyRuleResult
import com.message.alarmbot.service.engine.usecase.UseCaseParty
import com.message.alarmbot.service.handler.MessageHandler
import com.message.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.message.alarmbot.storage.database.member.model.MemberData
import kotlinx.coroutines.channels.Channel

class PartyContent(
    override val commandChannel: Channel<Command>,
    private val memberDatabaseDao: MemberDatabaseDao,
    private val useCaseParty: UseCaseParty
) : MessageHandler {
    override val contentsName: String = "정당"

    override suspend fun request(message: Message) {
        if (message !is Message.Talk || message.type != ChatRoomType.GroupRoom1) return
        val command = PartyCommandParser.parse(message) ?: return
        val member = memberDatabaseDao.getMember(message.userId).firstOrNull() ?: return
        respond(execute(command, member))
    }

    private suspend fun execute(command: PartyCommand, member: MemberData): String = when (command) {
        is PartyCommand.Create -> create(member, command.name)
        PartyCommand.Dissolve -> dissolve(member)
        is PartyCommand.Info -> PartyMessages.info(command.name, useCaseParty.getPartyInfo(command.name))
        PartyCommand.Ranking -> PartyMessages.ranking(useCaseParty.getPartyRanking())
        is PartyCommand.Rename -> rename(member, command.name)
        is PartyCommand.Describe -> describe(member, command.description)
        is PartyCommand.AddRule -> addRule(member, command.rule)
        is PartyCommand.RemoveRule -> removeRule(member, command.number)
        is PartyCommand.Rules -> PartyMessages.rules(command.partyName, useCaseParty.getPartyRules(command.partyName))
        is PartyCommand.Delegate -> memberEvent(
            useCaseParty.delegateLeader(member, command.memberId),
            success = { "${it.party.name}의 ${member.latestName}님이 ${it.target.latestName}님께 당대표를 위임했습니다." },
            failure = "위임에 실패 했습니다. 당대표만 가능합니다."
        )
        is PartyCommand.Join -> memberEvent(
            useCaseParty.requestToJoinParty(member, command.partyName),
            success = { "${it.target.latestName}님이 ${it.party.name}에 입당 신청했습니다." },
            failure = "입당 신청에 실패했습니다. 신청은 당이 없는 사람만 가능합니다."
        )
        PartyCommand.CancelJoin -> memberEvent(
            useCaseParty.cancelJoinRequest(member),
            success = { "${it.target.latestName}님이 ${it.party.name}에 입당 신청을 취소했습니다." },
            failure = "입당 취소에 실패했습니다. 신청자가 아니면 취소할 수 없습니다."
        )
        is PartyCommand.Approve -> memberEvent(
            useCaseParty.approveMemberRequest(member, command.memberId),
            success = { "${it.party.name}에서 ${it.target.latestName}님의 입당을 승인했습니다." },
            failure = "입당 승인에 실패했습니다. 오직 당대표만 입당 승인을 할 수 있습니다."
        )
        is PartyCommand.Reject -> memberEvent(
            useCaseParty.rejectMemberRequest(member, command.memberId),
            success = { "${it.party.name}에서 ${it.target.latestName}님의 입당을 거절했습니다." },
            failure = "입당 거절에 실패했습니다. 오직 당대표만 입당을 거절 할 수 있습니다."
        )
        PartyCommand.Leave -> memberEvent(
            useCaseParty.leaveParty(member),
            success = { "${it.target.latestName}님이 ${it.party.name}을 탈당했습니다." },
            failure = "탈당에 실패했습니다. 당원인지 확인하세요."
        )
        is PartyCommand.Expel -> memberEvent(
            useCaseParty.expelMember(member, command.memberId),
            success = { "${it.party.name}에서 ${it.target.latestName}님을 제명했습니다." },
            failure = "제명에 실패했습니다. 오직 당대표만 당원을 제명할 수 있습니다."
        )
        is PartyCommand.JoinRequests -> PartyMessages.joinRequests(
            command.partyName,
            useCaseParty.getJoinRequests(command.partyName)
        )
        PartyCommand.Invalid -> PartyMessages.INVALID_FORMAT
    }

    private suspend fun create(member: MemberData, name: String): String {
        if (Rank.getRankByName(member.rank).rank < 0) {
            return "랭크가 낮아서 기능을 사용할 수 없습니다."
        }
        return when (useCaseParty.createParty(member, name)) {
            is PartyCreateResult.CreateSuccess -> "창당에 성공했습니다!! 정당 이름은 $name 입니다.\n(help : .? 정당)"
            PartyCreateResult.AlreadyPartyMember -> "이미 정당에 가입해 있습니다. 탈당 후 창당하세요."
            PartyCreateResult.AlreadyPartyNameExist -> "기존 정당 이름에 $name 이 있습니다. 다른 이름을 사용하세요."
        }
    }

    private suspend fun dissolve(member: MemberData): String = when (val result = useCaseParty.dissolveParty(member)) {
        is PartyDissolveResult.DissolveSuccess ->
            "${result.party.name} 정당을 해산하였습니다. ${result.party.name} 당원의 당적이 초기화되었습니다."
        PartyDissolveResult.DissolveFail -> "정당을 해산할 권리가 없습니다. 당대표만 가능합니다."
    }

    private suspend fun rename(member: MemberData, name: String): String =
        when (val result = useCaseParty.renameParty(member, name)) {
            is PartyRenameResult.RenameSuccess -> "정당명이 변경되었습니다. (${result.originName} -> ${result.newName})"
            PartyRenameResult.RenameFail -> "정당 이름을 변경할 수 없습니다. 당대표만 가능합니다."
        }

    private suspend fun describe(member: MemberData, description: String): String =
        when (val result = useCaseParty.updatePartyDescription(member, description)) {
            is PartyDescriptionResult.DescriptionSuccess -> "${result.partyName} 당의 소개글이 수정되었습니다."
            PartyDescriptionResult.DescriptionFail -> "정당 소개글을 수정할 수 없습니다. 당대표만 가능합니다."
        }

    private suspend fun addRule(member: MemberData, rule: String): String =
        ruleResult(useCaseParty.addPartyRule(member, rule), "당의 당규칙이 추가되었습니다.", "당규칙을 추가할 수 없습니다. 당대표만 가능합니다.")

    private suspend fun removeRule(member: MemberData, number: Int): String =
        ruleResult(useCaseParty.removePartyRule(member, number), "당의 $number 번째 당규칙이 삭제되었습니다.", "당규칙을 삭제할 수 없습니다. 당대표만 가능합니다.")

    private fun ruleResult(result: PartyRuleResult, success: String, failure: String): String = when (result) {
        is PartyRuleResult.PartyRuleSuccess -> "${result.partyName} $success"
        PartyRuleResult.PartyRuleFail -> failure
    }

    private inline fun memberEvent(
        result: PartyMemberEvent,
        success: (PartyMemberEvent.Success) -> String,
        failure: String
    ): String = if (result is PartyMemberEvent.Success) success(result) else failure

    private suspend fun respond(text: String) {
        commandChannel.send(Group1RoomTextResponse(text))
    }
}
