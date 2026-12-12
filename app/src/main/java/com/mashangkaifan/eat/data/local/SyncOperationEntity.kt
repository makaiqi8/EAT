package com.mashangkaifan.eat.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "sync_operations",
    indices = [Index(value = ["ownerId", "kitchenId", "status", "createdAt"])],
)
data class SyncOperationEntity(
    @PrimaryKey val clientOpId: String,
    val ownerId: String,
    val kitchenId: String,
    val payloadJson: String,
    val status: String,
    val attempts: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

@Dao
interface SyncOperationDao {
    @Query("SELECT * FROM sync_operations WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND status = 'PENDING' ORDER BY createdAt LIMIT 1")
    suspend fun nextPending(ownerId: String, kitchenId: String): SyncOperationEntity?

    @Query("SELECT * FROM sync_operations WHERE clientOpId = :clientOpId")
    suspend fun getOperation(clientOpId: String): SyncOperationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(operation: SyncOperationEntity)

    @Query("UPDATE sync_operations SET status = :status, attempts = :attempts, updatedAt = :updatedAt WHERE clientOpId = :clientOpId")
    suspend fun updateStatus(clientOpId: String, status: String, attempts: Int, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM sync_operations WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND status = 'PENDING'")
    fun observePendingCount(ownerId: String, kitchenId: String): Flow<Int>
}
