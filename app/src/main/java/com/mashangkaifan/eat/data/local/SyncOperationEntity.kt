package com.mashangkaifan.eat.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "sync_operations",
    indices = [Index(value = ["ownerId", "kitchenId", "gatheringId", "status", "createdAt"])])
data class SyncOperationEntity(
    @PrimaryKey val clientOpId: String,
    val ownerId: String,
    val kitchenId: String,
    val payloadJson: String,
    val status: String,
    val attempts: Int,
    val createdAt: Long,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "") val gatheringId: String = "",
)

@Dao
interface SyncOperationDao {
    @Query("SELECT * FROM sync_operations WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND gatheringId = :gatheringId AND status = 'PENDING' ORDER BY createdAt LIMIT 1")
    suspend fun nextPending(ownerId: String, kitchenId: String, gatheringId: String = ""): SyncOperationEntity?
    @Query("SELECT * FROM sync_operations WHERE clientOpId = :clientOpId")
    suspend fun getOperation(clientOpId: String): SyncOperationEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(operation: SyncOperationEntity)
    @Query("UPDATE sync_operations SET status = :status, attempts = :attempts, updatedAt = :updatedAt WHERE clientOpId = :clientOpId")
    suspend fun updateStatus(clientOpId: String, status: String, attempts: Int, updatedAt: Long)
    @Query("SELECT * FROM sync_operations WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND gatheringId = :gatheringId AND status = 'FAILED' ORDER BY createdAt LIMIT 1")
    suspend fun nextFailed(ownerId: String, kitchenId: String, gatheringId: String = ""): SyncOperationEntity?
    @Query("UPDATE sync_operations SET status = 'PENDING', attempts = 0, updatedAt = :updatedAt WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND gatheringId = :gatheringId AND status = 'FAILED'")
    suspend fun requeueFailed(ownerId: String, kitchenId: String, updatedAt: Long, gatheringId: String = ""): Int
    @Query("SELECT COUNT(*) FROM sync_operations WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND gatheringId = :gatheringId AND status = 'PENDING'")
    fun observePendingCount(ownerId: String, kitchenId: String, gatheringId: String = ""): Flow<Int>
    @Query("SELECT COUNT(*) FROM sync_operations WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND gatheringId = :gatheringId AND status = 'FAILED'")
    fun observeFailedCount(ownerId: String, kitchenId: String, gatheringId: String = ""): Flow<Int>
}
