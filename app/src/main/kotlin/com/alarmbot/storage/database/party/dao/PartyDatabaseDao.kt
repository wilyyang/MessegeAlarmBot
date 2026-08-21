package com.alarmbot.storage.database.party.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.alarmbot.storage.database.party.model.PartyData
import com.alarmbot.storage.database.party.model.PartyLogData
import com.alarmbot.storage.database.party.model.PartyRuleData

@Dao
interface PartyDatabaseDao {

    // PartyData
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertParty(party: PartyData) : Long

    @Query("SELECT * FROM PartyData WHERE idx = :partyId LIMIT 1")
    suspend fun getParty(partyId : Long): PartyData?

    @Query("SELECT * FROM PartyData WHERE name = :partyName LIMIT 1")
    suspend fun getPartyByName(partyName: String): PartyData?

    @Query("SELECT * FROM PartyData ORDER BY partyPoints DESC LIMIT 10")
    suspend fun getTop10PartiesByPartyPoints(): List<PartyData>


    @Query("UPDATE PartyData SET name = :newName WHERE idx = :partyId")
    suspend fun updatePartyName(partyId: Long, newName: String)

    @Query("UPDATE PartyData SET partyPoints = :newPoints WHERE idx = :partyId")
    suspend fun updatePartyPoints(partyId: Long, newPoints: Long)

    @Query("UPDATE PartyData SET leaderId = :newLeaderId WHERE idx = :partyId")
    suspend fun updatePartyLeader(partyId: Long, newLeaderId: Long)

    @Query("UPDATE PartyData SET partyState = :newState WHERE idx = :partyId")
    suspend fun updatePartyState(partyId: Long, newState: String)

    @Query("UPDATE PartyData SET memberCount = :newMemberCount WHERE idx = :partyId")
    suspend fun updatePartyMemberCount(partyId: Long, newMemberCount: Int)

    @Query("UPDATE PartyData SET description = :newDescription WHERE idx = :partyId")
    suspend fun updatePartyDescription(partyId: Long, newDescription: String)

    @Query("DELETE FROM PartyData WHERE idx = :partyId")
    suspend fun deleteParty(partyId: Long)

    // PartyRuleData
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPartyRule(partyRule: PartyRuleData)

    @Query("SELECT * FROM PartyRuleData WHERE partyId = :partyId")
    suspend fun getPartyRules(partyId: Long): List<PartyRuleData>

    @Query("""
    DELETE FROM PartyRuleData
    WHERE idx = (
        SELECT idx FROM PartyRuleData
        WHERE partyId = :partyId
        ORDER BY time ASC
        LIMIT 1 OFFSET :orderNumber
    )
    """)
    suspend fun deletePartyRuleOrderNumber(partyId: Long, orderNumber: Int)

    @Query("DELETE FROM PartyRuleData WHERE partyId = :partyId")
    suspend fun deleteAllPartyRules(partyId: Long)

    // PartyLogData
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPartyLog(partyLog: PartyLogData)

}