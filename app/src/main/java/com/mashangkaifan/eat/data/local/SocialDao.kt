package com.mashangkaifan.eat.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SocialDao {
    @Query("SELECT * FROM contacts WHERE cacheOwnerId = :ownerId ORDER BY status DESC, nickname")
    fun observeContacts(ownerId: String): Flow<List<ContactEntity>>
    @Query("SELECT * FROM gatherings WHERE cacheOwnerId = :ownerId ORDER BY startsAt DESC")
    fun observeGatherings(ownerId: String): Flow<List<GatheringEntity>>
    @Query("SELECT * FROM gathering_members WHERE cacheOwnerId = :ownerId AND gatheringId = :gatheringId")
    fun observeMembers(ownerId: String, gatheringId: String): Flow<List<GatheringMemberEntity>>
    @Query("SELECT * FROM gathering_members WHERE cacheOwnerId = :ownerId")
    fun observeAllMembers(ownerId: String): Flow<List<GatheringMemberEntity>>
    @Query("SELECT * FROM gathering_recipes WHERE cacheOwnerId = :ownerId AND gatheringId = :gatheringId")
    fun observeGatheringRecipes(ownerId: String, gatheringId: String): Flow<List<GatheringRecipeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertContacts(items: List<ContactEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertGatherings(items: List<GatheringEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertMembers(items: List<GatheringMemberEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertGatheringRecipes(items: List<GatheringRecipeEntity>)
    @Query("DELETE FROM contacts WHERE cacheOwnerId = :ownerId") suspend fun deleteContacts(ownerId: String)
    @Query("DELETE FROM gatherings WHERE cacheOwnerId = :ownerId") suspend fun deleteGatherings(ownerId: String)
    @Query("DELETE FROM gathering_members WHERE cacheOwnerId = :ownerId") suspend fun deleteAllMembers(ownerId: String)
    @Query("DELETE FROM gathering_members WHERE cacheOwnerId = :ownerId AND gatheringId = :gatheringId") suspend fun deleteMembers(ownerId: String, gatheringId: String)
    @Query("DELETE FROM gathering_recipes WHERE cacheOwnerId = :ownerId AND gatheringId = :gatheringId") suspend fun deleteGatheringRecipes(ownerId: String, gatheringId: String)

    @Transaction
    suspend fun replaceContacts(ownerId: String, items: List<ContactEntity>) {
        deleteContacts(ownerId); upsertContacts(items)
    }
    @Transaction
    suspend fun replaceGatherings(ownerId: String, gatherings: List<GatheringEntity>, members: List<GatheringMemberEntity>) {
        deleteAllMembers(ownerId); deleteGatherings(ownerId); upsertGatherings(gatherings); upsertMembers(members)
    }
    @Transaction
    suspend fun replaceGatheringRecipes(ownerId: String, gatheringId: String, items: List<GatheringRecipeEntity>) {
        deleteGatheringRecipes(ownerId, gatheringId); upsertGatheringRecipes(items)
    }
}
