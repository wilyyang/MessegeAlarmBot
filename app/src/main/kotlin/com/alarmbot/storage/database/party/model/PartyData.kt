package com.alarmbot.storage.database.party.model

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.alarmbot.model.PartyLogType
import com.alarmbot.model.PartyState

@Entity(tableName = "PartyData")
@Keep
data class PartyData(
    val foundingTime: Long,
    val name: String,
    val partyPoints: Long,
    val leaderId: Long,
    val partyState: PartyState,
    val memberCount: Int,
    val description: String
) {
    @PrimaryKey(autoGenerate = true) var idx: Long = 0
}


@Entity(tableName = "PartyRuleData")
@Keep
data class PartyRuleData(
    val time: Long,
    val partyId: Long,
    val memberId: Long,
    val rule: String
) {
    @PrimaryKey(autoGenerate = true) var idx: Long = 0
}

@Entity(tableName = "PartyLogData")
@Keep
data class PartyLogData(
    val time: Long,
    val partyId: Long,
    val memberId: Long,
    val logType: PartyLogType
) {
    @PrimaryKey(autoGenerate = true) var idx: Long = 0
}