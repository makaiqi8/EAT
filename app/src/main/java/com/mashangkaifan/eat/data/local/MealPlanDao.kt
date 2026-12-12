package com.mashangkaifan.eat.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MealPlanDao {
    @Query("SELECT * FROM meal_plans WHERE ownerId = :ownerId AND kitchenId = :kitchenId")
    fun observePlans(ownerId: String, kitchenId: String): Flow<List<MealPlanEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlan(entry: MealPlanEntryEntity)

    @Query("DELETE FROM meal_plans WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND date = :date AND slot = :slot")
    suspend fun deletePlan(ownerId: String, kitchenId: String, date: String, slot: String)
}
