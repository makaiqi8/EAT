package com.mashangkaifan.eat.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PostDao {
    @Query("SELECT * FROM posts WHERE ownerId = :ownerId AND kitchenId = :kitchenId")
    fun observePosts(ownerId: String, kitchenId: String): Flow<List<FoodPostEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPosts(posts: List<FoodPostEntity>)

    @Query("SELECT COUNT(*) FROM posts WHERE ownerId = :ownerId AND kitchenId = :kitchenId")
    suspend fun countPosts(ownerId: String, kitchenId: String): Int
}
