package com.mashangkaifan.eat.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface SeedDao {
    @Query("SELECT value FROM seed_metadata WHERE `key` = :key")
    suspend fun getValue(key: String): String?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(metadata: SeedMetadataEntity): Long
}
