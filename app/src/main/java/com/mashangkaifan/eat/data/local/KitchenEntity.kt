package com.mashangkaifan.eat.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "kitchens",
    indices = [Index(value = ["ownerId"])],
)
data class KitchenEntity(
    @PrimaryKey val id: String,
    val ownerId: String,
    val name: String,
    val visibility: String,
)

@Dao
interface KitchenDao {
    @Upsert
    suspend fun upsert(kitchen: KitchenEntity)

    @Query("SELECT * FROM kitchens WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<KitchenEntity?>

    @Query("SELECT * FROM kitchens WHERE ownerId = :ownerId ORDER BY name")
    fun observeByOwner(ownerId: String): Flow<List<KitchenEntity>>

    @Query("DELETE FROM kitchens WHERE ownerId = :ownerId")
    suspend fun deleteByOwner(ownerId: String)
}
