package com.mashangkaifan.eat.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FridgeDao {
    @Query("SELECT * FROM fridge_items WHERE ownerId = :ownerId AND kitchenId = :kitchenId ORDER BY consumed ASC, daysLeft ASC")
    fun observeItems(ownerId: String, kitchenId: String): Flow<List<FridgeItemEntity>>

    @Query("SELECT * FROM fridge_items WHERE id = :id AND ownerId = :ownerId AND kitchenId = :kitchenId LIMIT 1")
    suspend fun getItem(id: String, ownerId: String, kitchenId: String): FridgeItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: FridgeItemEntity)
}
