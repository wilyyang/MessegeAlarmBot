package com.message.alarmbot.service.handler.party

import com.message.alarmbot.model.FOLDING_TEXT
import com.message.alarmbot.service.engine.usecase.PartyInfo
import com.message.alarmbot.storage.database.member.model.MemberData
import com.message.alarmbot.storage.database.party.model.PartyData
import com.message.alarmbot.storage.database.party.model.PartyRule
import com.message.alarmbot.service.timing.toTimeFormatDate

object PartyMessages {
    const val INVALID_FORMAT = "입력 텍스트가 올바르지 않습니다."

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

    fun rules(name: String, rules: List<PartyRule>?): String = rules?.let {
        "[$name 당 규칙]$FOLDING_TEXT\n" +
            it.mapIndexed { index, rule -> "${index + 1}. ${rule.rule}" }.joinToString("\n")
    } ?: "$name 당을 찾을 수 없습니다."

    fun joinRequests(name: String, members: List<MemberData>?): String = members?.let {
        "[$name 입당 신청자]\n${it.joinToString(", ", transform = MemberData::latestName)}"
    } ?: "$name 당을 찾을 수 없습니다."
}
