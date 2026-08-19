package com.message.alarmbot.service.engine.usecase

import com.message.alarmbot.model.PartyLogType
import com.message.alarmbot.model.PartyMemberState
import com.message.alarmbot.model.PartyState
import com.message.alarmbot.storage.database.member.dao.MemberDatabaseDao
import com.message.alarmbot.storage.database.member.model.MemberData
import com.message.alarmbot.storage.database.party.dao.PartyDatabaseDao
import com.message.alarmbot.storage.database.party.model.PartyData
import com.message.alarmbot.storage.database.party.model.PartyLog
import com.message.alarmbot.storage.database.party.model.PartyRule
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface PartyCreateResult {
    data object AlreadyPartyMember : PartyCreateResult
    data object AlreadyPartyNameExist : PartyCreateResult
    data class CreateSuccess(val partyId: Long) : PartyCreateResult
}

sealed interface PartyDissolveResult {
    data object DissolveFail : PartyDissolveResult
    data class DissolveSuccess(val party: PartyData) : PartyDissolveResult
}

data class PartyInfo(
    val partyInfo: PartyData,
    val partyLeader: MemberData,
    val partyMembers: List<MemberData>
)

sealed interface PartyRenameResult {
    data object RenameFail : PartyRenameResult
    data class RenameSuccess(val originName: String, val newName: String) : PartyRenameResult
}

sealed interface PartyDescriptionResult {
    data object DescriptionFail : PartyDescriptionResult
    data class DescriptionSuccess(val partyName: String) : PartyDescriptionResult
}

sealed interface PartyRuleResult {
    data object PartyRuleFail : PartyRuleResult
    data class PartyRuleSuccess(val partyName: String) : PartyRuleResult
}

sealed interface PartyMemberEvent {
    data object Fail : PartyMemberEvent
    data class Success(val party: PartyData, val target: MemberData) : PartyMemberEvent
}

/**
 * Owns party state transitions. Validation, point recalculation and audit-log
 * creation are centralized so every command follows the same rules.
 */
class UseCaseParty(
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val memberDatabaseDao: MemberDatabaseDao,
    private val partyDatabaseDao: PartyDatabaseDao
) {
    suspend fun createParty(member: MemberData, partyName: String): PartyCreateResult = io {
        if (member.hasParty()) return@io PartyCreateResult.AlreadyPartyMember
        if (partyDatabaseDao.getPartyByName(partyName) != null) {
            return@io PartyCreateResult.AlreadyPartyNameExist
        }

        val time = now()
        val initialPoints = pointsForMemberCount(INITIAL_MEMBER_COUNT)
        val partyId = partyDatabaseDao.insertParty(
            PartyData(
                foundingTime = time,
                name = partyName,
                partyPoints = initialPoints,
                leaderId = member.userId,
                partyState = PartyState.Active,
                memberCount = INITIAL_MEMBER_COUNT,
                description = ""
            )
        )
        memberDatabaseDao.updatePartyStateLeader(
            member.userId,
            partyId,
            leaderPoints(initialPoints)
        )
        record(partyId, member.userId, PartyLogType.Founding, time)
        PartyCreateResult.CreateSuccess(partyId)
    }

    suspend fun dissolveParty(member: MemberData): PartyDissolveResult = io {
        val party = leaderParty(member) ?: return@io PartyDissolveResult.DissolveFail
        partyDatabaseDao.updatePartyState(party.idx, PartyState.Dissolution.name)
        memberDatabaseDao.resetPartyMemberByDissolution(party.idx)
        partyDatabaseDao.deleteAllPartyRules(party.idx)
        partyDatabaseDao.deleteParty(party.idx)
        record(party.idx, member.userId, PartyLogType.Dissolution)
        PartyDissolveResult.DissolveSuccess(party)
    }

    suspend fun getPartyInfo(partyName: String): PartyInfo? = io {
        val party = partyDatabaseDao.getPartyByName(partyName) ?: return@io null
        val leader = member(party.leaderId) ?: return@io null
        PartyInfo(party, leader, memberDatabaseDao.getPartyMembers(party.idx))
    }

    suspend fun getPartyRanking(): List<PartyData> = io {
        partyDatabaseDao.getTop10PartiesByPartyPoints()
    }

    suspend fun renameParty(member: MemberData, newName: String): PartyRenameResult = io {
        val party = leaderParty(member) ?: return@io PartyRenameResult.RenameFail
        if (partyDatabaseDao.getPartyByName(newName) != null) return@io PartyRenameResult.RenameFail
        partyDatabaseDao.updatePartyName(party.idx, newName)
        PartyRenameResult.RenameSuccess(party.name, newName)
    }

    suspend fun updatePartyDescription(
        member: MemberData,
        newDescription: String
    ): PartyDescriptionResult = io {
        val party = leaderParty(member) ?: return@io PartyDescriptionResult.DescriptionFail
        partyDatabaseDao.updatePartyDescription(party.idx, newDescription)
        PartyDescriptionResult.DescriptionSuccess(party.name)
    }

    suspend fun addPartyRule(member: MemberData, ruleContent: String): PartyRuleResult = io {
        val party = leaderParty(member) ?: return@io PartyRuleResult.PartyRuleFail
        partyDatabaseDao.insertPartyRule(
            PartyRule(party.idx, now(), member.userId, ruleContent)
        )
        PartyRuleResult.PartyRuleSuccess(party.name)
    }

    suspend fun removePartyRule(member: MemberData, number: Int): PartyRuleResult = io {
        val party = leaderParty(member) ?: return@io PartyRuleResult.PartyRuleFail
        partyDatabaseDao.deletePartyRuleOrderNumber(party.idx, number - DISPLAY_INDEX_OFFSET)
        PartyRuleResult.PartyRuleSuccess(party.name)
    }

    suspend fun getPartyRules(partyName: String): List<PartyRule>? = io {
        partyDatabaseDao.getPartyByName(partyName)?.let { partyDatabaseDao.getPartyRules(it.idx) }
    }

    suspend fun delegateLeader(member: MemberData, targetId: Long): PartyMemberEvent = io {
        val party = leaderParty(member) ?: return@io PartyMemberEvent.Fail
        val target = member(targetId) ?: return@io PartyMemberEvent.Fail
        val time = now()
        partyDatabaseDao.updatePartyLeader(party.idx, target.userId)
        memberDatabaseDao.updatePartyStateMember(member.userId, party.idx, time, party.partyPoints)
        memberDatabaseDao.updatePartyStateLeader(
            target.userId,
            party.idx,
            leaderPoints(party.partyPoints)
        )
        record(party.idx, target.userId, PartyLogType.Delegation, time)
        PartyMemberEvent.Success(party, target)
    }

    suspend fun requestToJoinParty(member: MemberData, partyName: String): PartyMemberEvent = io {
        if (member.hasParty() || member.partyState != PartyMemberState.None) {
            return@io PartyMemberEvent.Fail
        }
        val party = partyDatabaseDao.getPartyByName(partyName) ?: return@io PartyMemberEvent.Fail
        val time = now()
        memberDatabaseDao.updatePartyStateApplicant(member.userId, party.idx, time)
        record(party.idx, member.userId, PartyLogType.Application, time)
        PartyMemberEvent.Success(party, member)
    }

    suspend fun cancelJoinRequest(member: MemberData): PartyMemberEvent = io {
        if (member.partyState != PartyMemberState.Applicant) return@io PartyMemberEvent.Fail
        val party = partyDatabaseDao.getParty(member.partyId) ?: return@io PartyMemberEvent.Fail
        memberDatabaseDao.updatePartyStateNone(member.userId)
        record(party.idx, member.userId, PartyLogType.Cancellation)
        PartyMemberEvent.Success(party, member)
    }

    suspend fun approveMemberRequest(member: MemberData, targetId: Long): PartyMemberEvent = io {
        val party = leaderParty(member) ?: return@io PartyMemberEvent.Fail
        val target = eligibleTarget(party, targetId, PartyMemberState.Applicant)
            ?: return@io PartyMemberEvent.Fail
        val time = now()
        updatePartySize(party, delta = 1)
        val newPoints = pointsForMemberCount(party.memberCount + 1)
        memberDatabaseDao.updatePartyStateMember(target.userId, party.idx, time, newPoints)
        record(party.idx, target.userId, PartyLogType.Approval, time)
        PartyMemberEvent.Success(party, target)
    }

    suspend fun rejectMemberRequest(member: MemberData, targetId: Long): PartyMemberEvent = io {
        val party = leaderParty(member) ?: return@io PartyMemberEvent.Fail
        val target = eligibleTarget(party, targetId, PartyMemberState.Applicant)
            ?: return@io PartyMemberEvent.Fail
        memberDatabaseDao.updatePartyStateNone(target.userId)
        record(party.idx, target.userId, PartyLogType.Rejection)
        PartyMemberEvent.Success(party, target)
    }

    suspend fun leaveParty(member: MemberData): PartyMemberEvent = io {
        if (member.partyState != PartyMemberState.PartyMember) return@io PartyMemberEvent.Fail
        val party = partyDatabaseDao.getParty(member.partyId) ?: return@io PartyMemberEvent.Fail
        updatePartySize(party, delta = -1)
        memberDatabaseDao.updatePartyStateNone(member.userId)
        record(party.idx, member.userId, PartyLogType.Withdrawal)
        PartyMemberEvent.Success(party, member)
    }

    suspend fun expelMember(member: MemberData, targetId: Long): PartyMemberEvent = io {
        val party = leaderParty(member) ?: return@io PartyMemberEvent.Fail
        val target = eligibleTarget(party, targetId, PartyMemberState.PartyMember)
            ?: return@io PartyMemberEvent.Fail
        updatePartySize(party, delta = -1)
        memberDatabaseDao.updatePartyStateNone(target.userId)
        record(party.idx, target.userId, PartyLogType.Expulsion)
        PartyMemberEvent.Success(party, target)
    }

    suspend fun getJoinRequests(partyName: String): List<MemberData>? = io {
        partyDatabaseDao.getPartyByName(partyName)?.let {
            memberDatabaseDao.getPartyApplicants(it.idx)
        }
    }

    private suspend fun leaderParty(member: MemberData): PartyData? {
        if (member.partyState != PartyMemberState.PartyLeader || !member.hasParty()) return null
        return partyDatabaseDao.getParty(member.partyId)
    }

    private suspend fun eligibleTarget(
        party: PartyData,
        targetId: Long,
        expectedState: PartyMemberState
    ): MemberData? = member(targetId)?.takeIf {
        it.partyId == party.idx && it.partyState == expectedState
    }

    private suspend fun member(userId: Long): MemberData? =
        memberDatabaseDao.getMember(userId).firstOrNull()

    private suspend fun updatePartySize(party: PartyData, delta: Int) {
        val count = party.memberCount + delta
        val points = pointsForMemberCount(count)
        partyDatabaseDao.updatePartyMemberCount(party.idx, count)
        partyDatabaseDao.updatePartyPoints(party.idx, points)
        memberDatabaseDao.updatePartyMemberPoints(party.idx, points)
        memberDatabaseDao.updatePartyStateLeader(party.leaderId, party.idx, leaderPoints(points))
    }

    private suspend fun record(
        partyId: Long,
        memberId: Long,
        type: PartyLogType,
        time: Long = now()
    ) {
        partyDatabaseDao.insertPartyLog(PartyLog(time, partyId, memberId, type))
    }

    private suspend fun <T> io(block: suspend () -> T): T = withContext(dispatcher) { block() }
    private fun MemberData.hasParty() = partyId != NO_PARTY_ID
    private fun now() = System.currentTimeMillis()
    private fun pointsForMemberCount(count: Int) = PARTY_BASE_POINTS + count
    private fun leaderPoints(partyPoints: Long) = PARTY_LEADER_BONUS + partyPoints

    private companion object {
        const val NO_PARTY_ID = 0L
        const val INITIAL_MEMBER_COUNT = 1
        const val DISPLAY_INDEX_OFFSET = 1
        const val PARTY_BASE_POINTS = 5L
        const val PARTY_LEADER_BONUS = 5L
    }
}
