package com.mashangkaifan.eat.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE ownerId = :ownerId AND kitchenId = :kitchenId ORDER BY rowid DESC")
    fun observeMessages(ownerId: String, kitchenId: String): Flow<List<MessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: MessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<MessageEntity>)

    @Query("UPDATE messages SET unread = 0 WHERE id = :id AND ownerId = :ownerId AND kitchenId = :kitchenId")
    suspend fun markRead(id: String, ownerId: String, kitchenId: String)

    @Query("UPDATE messages SET unread = 0 WHERE ownerId = :ownerId AND kitchenId = :kitchenId")
    suspend fun markAllRead(ownerId: String, kitchenId: String)

    @Query("SELECT COUNT(*) FROM messages WHERE ownerId = :ownerId AND kitchenId = :kitchenId")
    suspend fun countMessages(ownerId: String, kitchenId: String): Int
}
