package com.alarmbot.feature.party

import com.alarmbot.model.ChatRoomType
import com.alarmbot.model.Rank
import com.alarmbot.engine.model.Command
import com.alarmbot.engine.model.Group1RoomTextResponse
import com.alarmbot.engine.model.Message
import com.alarmbot.engine.usecase.PartyCreateResult
import com.alarmbot.engine.usecase.PartyDescriptionResult
import com.alarmbot.engine.usecase.PartyDissolveResult
import com.alarmbot.engine.usecase.PartyMemberEvent
import com.alarmbot.engine.usecase.PartyRenameResult
import com.alarmbot.engine.usecase.PartyRuleResult
import com.alarmbot.engine.usecase.UseCaseParty
import com.alarmbot.feature.MessageHandler
import com.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.alarmbot.storage.database.member.model.MemberData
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
            success = { PartyMessages.delegateSuccess(partyName = it.party.name, leaderName = member.latestName, targetName = it.target.latestName) },
            failure = PartyMessages.DELEGATE_FAIL
        )
        is PartyCommand.Join -> memberEvent(
            useCaseParty.requestToJoinParty(member, command.partyName),
            success = { PartyMessages.joinSuccess(targetName = it.target.latestName, partyName = it.party.name) },
            failure = PartyMessages.JOIN_FAIL
        )
        PartyCommand.CancelJoin -> memberEvent(
            useCaseParty.cancelJoinRequest(member),
            success = { PartyMessages.cancelJoinSuccess(targetName = it.target.latestName, partyName = it.party.name) },
            failure = PartyMessages.CANCEL_JOIN_FAIL
        )
        is PartyCommand.Approve -> memberEvent(
            useCaseParty.approveMemberRequest(member, command.memberId),
            success = { PartyMessages.approveSuccess(partyName = it.party.name, targetName = it.target.latestName) },
            failure = PartyMessages.APPROVE_FAIL
        )
        is PartyCommand.Reject -> memberEvent(
            useCaseParty.rejectMemberRequest(member, command.memberId),
            success = { PartyMessages.rejectSuccess(partyName = it.party.name, targetName = it.target.latestName) },
            failure = PartyMessages.REJECT_FAIL
        )
        PartyCommand.Leave -> memberEvent(
            useCaseParty.leaveParty(member),
            success = { PartyMessages.leaveSuccess(targetName = it.target.latestName, partyName = it.party.name) },
            failure = PartyMessages.LEAVE_FAIL
        )
        is PartyCommand.Expel -> memberEvent(
            useCaseParty.expelMember(member, command.memberId),
            success = { PartyMessages.expelSuccess(partyName = it.party.name, targetName = it.target.latestName) },
            failure = PartyMessages.EXPEL_FAIL
        )
        is PartyCommand.JoinRequests -> PartyMessages.joinRequests(
            command.partyName,
            useCaseParty.getJoinRequests(command.partyName)
        )
        PartyCommand.Invalid -> PartyMessages.INVALID_FORMAT
    }

    private suspend fun create(member: MemberData, name: String): String {
        if (Rank.getRankByName(member.rank).rank < 0) {
            return PartyMessages.LOW_RANK
        }
        return when (useCaseParty.createParty(member, name)) {
            is PartyCreateResult.CreateSuccess -> PartyMessages.createSuccess(name)
            PartyCreateResult.AlreadyPartyMember -> PartyMessages.ALREADY_PARTY_MEMBER
            PartyCreateResult.AlreadyPartyNameExist -> PartyMessages.alreadyPartyNameExist(name)
        }
    }

    private suspend fun dissolve(member: MemberData): String = when (val result = useCaseParty.dissolveParty(member)) {
        is PartyDissolveResult.DissolveSuccess -> PartyMessages.dissolveSuccess(result.party.name)
        PartyDissolveResult.DissolveFail -> PartyMessages.DISSOLVE_FAIL
    }

    private suspend fun rename(member: MemberData, name: String): String =
        when (val result = useCaseParty.renameParty(member, name)) {
            is PartyRenameResult.RenameSuccess -> PartyMessages.renameSuccess(result.originName, result.newName)
            PartyRenameResult.RenameFail -> PartyMessages.RENAME_FAIL
        }

    private suspend fun describe(member: MemberData, description: String): String =
        when (val result = useCaseParty.updatePartyDescription(member, description)) {
            is PartyDescriptionResult.DescriptionSuccess -> PartyMessages.descriptionSuccess(result.partyName)
            PartyDescriptionResult.DescriptionFail -> PartyMessages.DESCRIPTION_FAIL
        }

    private suspend fun addRule(member: MemberData, rule: String): String =
        ruleResult(useCaseParty.addPartyRule(member, rule), PartyMessages.RULE_ADD_SUCCESS, PartyMessages.RULE_ADD_FAIL)

    private suspend fun removeRule(member: MemberData, number: Int): String =
        ruleResult(useCaseParty.removePartyRule(member, number), PartyMessages.ruleRemoveSuccess(number), PartyMessages.RULE_REMOVE_FAIL)

    private fun ruleResult(result: PartyRuleResult, success: String, failure: String): String = when (result) {
        is PartyRuleResult.PartyRuleSuccess -> PartyMessages.ruleAppliedText(result.partyName, success)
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
