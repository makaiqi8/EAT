package com.mashangkaifan.eat.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface OrderDao {
    @Query("SELECT * FROM cart_items WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND gatheringId = :gatheringId")
    fun observeCart(ownerId: String, kitchenId: String, gatheringId: String = ""): Flow<List<CartItemEntity>>

    @Query("SELECT * FROM cart_items WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND gatheringId = :gatheringId AND recipeId = :recipeId")
    suspend fun getCartItem(ownerId: String, kitchenId: String, recipeId: String, gatheringId: String = ""): CartItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCartItem(item: CartItemEntity)

    @Query("DELETE FROM cart_items WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND gatheringId = :gatheringId AND recipeId = :recipeId")
    suspend fun deleteCartItem(ownerId: String, kitchenId: String, recipeId: String, gatheringId: String = "")

    @Query("DELETE FROM cart_items WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND gatheringId = :gatheringId")
    suspend fun clearCart(ownerId: String, kitchenId: String, gatheringId: String = "")

    @Transaction
    @Query("SELECT * FROM orders WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND gatheringId = :gatheringId AND deletedAt IS NULL ORDER BY createdAt DESC")
    fun observeOrdersWithItems(ownerId: String, kitchenId: String, gatheringId: String = ""): Flow<List<OrderWithItems>>

    @Query("SELECT COUNT(*) FROM orders WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND gatheringId = :gatheringId AND deletedAt IS NULL")
    suspend fun countOrders(ownerId: String, kitchenId: String, gatheringId: String = ""): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrder(order: OrderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrderItems(items: List<OrderItemEntity>)

    @Query("DELETE FROM orders WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND gatheringId = :gatheringId")
    suspend fun deleteOrders(ownerId: String, kitchenId: String, gatheringId: String = "")

    @Query("DELETE FROM orders WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND gatheringId = :gatheringId AND orderId = :orderId")
    suspend fun deleteOrder(ownerId: String, kitchenId: String, orderId: String, gatheringId: String = "")
}
