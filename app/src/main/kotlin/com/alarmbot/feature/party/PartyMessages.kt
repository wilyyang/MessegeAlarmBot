package com.alarmbot.feature.party

import com.alarmbot.model.FOLDING_TEXT
import com.alarmbot.engine.usecase.PartyInfo
import com.alarmbot.storage.database.member.model.MemberData
import com.alarmbot.storage.database.party.model.PartyData
import com.alarmbot.storage.database.party.model.PartyRuleData
import com.alarmbot.util.timing.toTimeFormatDate

object PartyMessages {
    const val INVALID_FORMAT = "입력 텍스트가 올바르지 않습니다."
    const val LOW_RANK = "랭크가 낮아서 기능을 사용할 수 없습니다."

    const val ALREADY_PARTY_MEMBER = "이미 정당에 가입해 있습니다. 탈당 후 창당하세요."
    fun alreadyPartyNameExist(name: String) = "기존 정당 이름에 $name 이 있습니다. 다른 이름을 사용하세요."
    fun createSuccess(name: String) = "창당에 성공했습니다!! 정당 이름은 $name 입니다.\n(help : .? 정당)"

    fun dissolveSuccess(partyName: String) = "$partyName 정당을 해산하였습니다. $partyName 당원의 당적이 초기화되었습니다."
    const val DISSOLVE_FAIL = "정당을 해산할 권리가 없습니다. 당대표만 가능합니다."

    fun renameSuccess(originName: String, newName: String) = "정당명이 변경되었습니다. ($originName -> $newName)"
    const val RENAME_FAIL = "정당 이름을 변경할 수 없습니다. 당대표만 가능합니다."

    fun descriptionSuccess(partyName: String) = "$partyName 당의 소개글이 수정되었습니다."
    const val DESCRIPTION_FAIL = "정당 소개글을 수정할 수 없습니다. 당대표만 가능합니다."

    const val RULE_ADD_SUCCESS = "당의 당규칙이 추가되었습니다."
    const val RULE_ADD_FAIL = "당규칙을 추가할 수 없습니다. 당대표만 가능합니다."
    fun ruleRemoveSuccess(number: Int) = "당의 $number 번째 당규칙이 삭제되었습니다."
    const val RULE_REMOVE_FAIL = "당규칙을 삭제할 수 없습니다. 당대표만 가능합니다."
    fun ruleAppliedText(partyName: String, actionText: String) = "$partyName $actionText"

    fun delegateSuccess(partyName: String, leaderName: String, targetName: String) =
        "${partyName}의 ${leaderName}님이 ${targetName}님께 당대표를 위임했습니다."
    const val DELEGATE_FAIL = "위임에 실패 했습니다. 당대표만 가능합니다."

    fun joinSuccess(targetName: String, partyName: String) = "${targetName}님이 ${partyName}에 입당 신청했습니다."
    const val JOIN_FAIL = "입당 신청에 실패했습니다. 신청은 당이 없는 사람만 가능합니다."

    fun cancelJoinSuccess(targetName: String, partyName: String) = "${targetName}님이 ${partyName}에 입당 신청을 취소했습니다."
    const val CANCEL_JOIN_FAIL = "입당 취소에 실패했습니다. 신청자가 아니면 취소할 수 없습니다."

    fun approveSuccess(partyName: String, targetName: String) = "${partyName}에서 ${targetName}님의 입당을 승인했습니다."
    const val APPROVE_FAIL = "입당 승인에 실패했습니다. 오직 당대표만 입당 승인을 할 수 있습니다."

    fun rejectSuccess(partyName: String, targetName: String) = "${partyName}에서 ${targetName}님의 입당을 거절했습니다."
    const val REJECT_FAIL = "입당 거절에 실패했습니다. 오직 당대표만 입당을 거절 할 수 있습니다."

    fun leaveSuccess(targetName: String, partyName: String) = "${targetName}님이 ${partyName}을 탈당했습니다."
    const val LEAVE_FAIL = "탈당에 실패했습니다. 당원인지 확인하세요."

    fun expelSuccess(partyName: String, targetName: String) = "${partyName}에서 ${targetName}님을 제명했습니다."
    const val EXPEL_FAIL = "제명에 실패했습니다. 오직 당대표만 당원을 제명할 수 있습니다."

    fun info(name: String, info: PartyInfo?): String = info?.let {
        val members = it.partyMembers.joinToString(", ", transform = MemberData::latestName)
        """
            [${it.partyInfo.name} 정보]
            - 창당일 : ${it.partyInfo.foundingTime.toTimeFormatDate()}
            - 당대표 : ${it.partyLeader.latestName}
            - 당원수 : ${it.partyInfo.memberCount}명$FOLDING_TEXT
            - 당소개 : ${it.partyInfo.description}
            - 당원 : $members
        """.trimIndent()
    } ?: "$name 정당 정보가 없습니다."

    fun ranking(parties: List<PartyData>): String = buildString {
        appendLine("[정당 랭킹!]")
        append(parties.mapIndexed { index, party ->
            "${index + 1}. ${party.name} : ${party.memberCount}명"
        }.joinToString("\n"))
    }

    fun rules(name: String, rules: List<PartyRuleData>?): String = rules?.let {
        "[$name 당 규칙]$FOLDING_TEXT\n" +
            it.mapIndexed { index, rule -> "${index + 1}. ${rule.rule}" }.joinToString("\n")
    } ?: "$name 당을 찾을 수 없습니다."

    fun joinRequests(name: String, members: List<MemberData>?): String = members?.let {
        "[$name 입당 신청자]\n${it.joinToString(", ", transform = MemberData::latestName)}"
    } ?: "$name 당을 찾을 수 없습니다."
}
