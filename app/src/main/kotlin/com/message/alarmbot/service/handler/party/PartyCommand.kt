package com.message.alarmbot.service.handler.party

import com.message.alarmbot.service.engine.model.Message

sealed interface PartyCommand {
    data class Create(val name: String) : PartyCommand
    data object Dissolve : PartyCommand
    data class Info(val name: String) : PartyCommand
    data object Ranking : PartyCommand
    data class Rename(val name: String) : PartyCommand
    data class Describe(val description: String) : PartyCommand
    data class AddRule(val rule: String) : PartyCommand
    data class RemoveRule(val number: Int) : PartyCommand
    data class Rules(val partyName: String) : PartyCommand
    data class Delegate(val memberId: Long) : PartyCommand
    data class Join(val partyName: String) : PartyCommand
    data object CancelJoin : PartyCommand
    data class Approve(val memberId: Long) : PartyCommand
    data class Reject(val memberId: Long) : PartyCommand
    data object Leave : PartyCommand
    data class Expel(val memberId: Long) : PartyCommand
    data class JoinRequests(val partyName: String) : PartyCommand
    data object Invalid : PartyCommand
}

object PartyCommandParser {
    fun parse(message: Message.Talk): PartyCommand? {
        val command = message.text.substringBefore(' ').removePrefix(".")
        val argument = message.text.substringAfter(' ', missingDelimiterValue = "").trim()
        val mentionId = message.mentionIds.firstOrNull()

        return when (command) {
            PartyKeyword.PARTY_CREATE -> argument.required { PartyCommand.Create(it) }
            PartyKeyword.PARTY_DISSOLVE -> exact(message.text) { PartyCommand.Dissolve }
            PartyKeyword.PARTY_INFO -> argument.required { PartyCommand.Info(it) }
            PartyKeyword.PARTY_RANKING -> exact(message.text) { PartyCommand.Ranking }
            PartyKeyword.PARTY_RENAME -> argument.required { PartyCommand.Rename(it) }
            PartyKeyword.PARTY_DESCRIPTION -> argument.required { PartyCommand.Describe(it) }
            PartyKeyword.PARTY_RULE_ADD -> argument.required { PartyCommand.AddRule(it) }
            PartyKeyword.PARTY_RULE_REMOVE -> argument.toIntOrNull()?.let(PartyCommand::RemoveRule)
                ?: PartyCommand.Invalid
            PartyKeyword.PARTY_RULES -> argument.required { PartyCommand.Rules(it) }
            PartyKeyword.PARTY_MEM_DELEGATE -> mentionId?.let(PartyCommand::Delegate)
                ?: PartyCommand.Invalid
            PartyKeyword.PARTY_MEM_JOIN -> argument.required { PartyCommand.Join(it) }
            PartyKeyword.PARTY_MEM_CANCEL -> exact(message.text) { PartyCommand.CancelJoin }
            PartyKeyword.PARTY_MEM_APPROVE -> mentionId?.let(PartyCommand::Approve)
                ?: PartyCommand.Invalid
            PartyKeyword.PARTY_MEM_REJECT -> mentionId?.let(PartyCommand::Reject)
                ?: PartyCommand.Invalid
            PartyKeyword.PARTY_MEM_LEAVE -> exact(message.text) { PartyCommand.Leave }
            PartyKeyword.PARTY_MEM_EXPULSION -> mentionId?.let(PartyCommand::Expel)
                ?: PartyCommand.Invalid
            PartyKeyword.PARTY_JOIN_REQUEST -> argument.required { PartyCommand.JoinRequests(it) }
            else -> null
        }
    }

    private inline fun String.required(factory: (String) -> PartyCommand): PartyCommand =
        if (isBlank()) PartyCommand.Invalid else factory(this)

    private inline fun exact(text: String, factory: () -> PartyCommand): PartyCommand =
        if (' ' in text) PartyCommand.Invalid else factory()
}
