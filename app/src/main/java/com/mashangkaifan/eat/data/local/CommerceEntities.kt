package com.mashangkaifan.eat.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ingredients",
    foreignKeys = [ForeignKey(RecipeEntity::class, ["id"], ["recipeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("recipeId"), Index(value = ["recipeId", "position"], unique = true)],
)
data class IngredientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: String,
    val body: String,
    val amount: String = "",
    val position: Int,
)

@Entity(
    tableName = "steps",
    foreignKeys = [ForeignKey(RecipeEntity::class, ["id"], ["recipeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("recipeId"), Index(value = ["recipeId", "position"], unique = true)],
)
data class StepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: String,
    val body: String,
    val position: Int,
)

@Entity(
    tableName = "cart_items",
    primaryKeys = ["ownerId", "kitchenId", "gatheringId", "recipeId"],
    foreignKeys = [ForeignKey(RecipeEntity::class, ["id"], ["recipeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("recipeId")],
)
data class CartItemEntity(
    val ownerId: String,
    val kitchenId: String,
    val recipeId: String,
    val quantity: Int,
    @ColumnInfo(defaultValue = "") val gatheringId: String = "",
)

@Entity(
    tableName = "orders",
    indices = [Index(value = ["ownerId", "kitchenId"]), Index(value = ["ownerId", "kitchenId", "gatheringId"]), Index(value = ["clientOpId"], unique = true), Index("orderId")],
)
data class OrderEntity(
    @PrimaryKey val id: String,
    val orderId: String = id,
    val batchNumber: Int = 1,
    val pickupCode: String = id,
    val ownerId: String,
    val kitchenId: String,
    val clientOpId: String,
    val status: String,
    val createdAt: String,
    val version: Long = 1,
    val deletedAt: String? = null,
    @ColumnInfo(defaultValue = "") val gatheringId: String = "",
    @ColumnInfo(defaultValue = "") val submitterId: String = ownerId,
    @ColumnInfo(defaultValue = "") val ownerDisplayName: String = "",
)

@Entity(
    tableName = "order_items",
    primaryKeys = ["orderId", "recipeId"],
    foreignKeys = [ForeignKey(OrderEntity::class, ["id"], ["orderId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("orderId")],
)
data class OrderItemEntity(
    val orderId: String,
    val recipeId: String,
    val titleSnapshot: String,
    val specSnapshot: String = "",
    val quantity: Int,
    val status: String = "ACTIVE",
    val serverId: String = "",
)

@Entity(
    tableName = "meal_plans",
    foreignKeys = [ForeignKey(RecipeEntity::class, ["id"], ["recipeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["ownerId", "kitchenId", "date", "slot"], unique = true), Index("recipeId")],
)
data class MealPlanEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerId: String,
    val kitchenId: String,
    val date: String,
    val slot: String,
    val recipeId: String,
    val version: Long = 1,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "fridge_items",
    indices = [Index(value = ["ownerId", "kitchenId"]), Index(value = ["ownerId", "kitchenId", "daysLeft"])],
)
data class FridgeItemEntity(
    @PrimaryKey val id: String,
    val ownerId: String,
    val kitchenId: String,
    val name: String,
    val amount: String,
    val daysLeft: Int,
    val consumed: Boolean = false,
    val version: Long = 1,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "seed_metadata")
data class SeedMetadataEntity(
    @PrimaryKey val key: String,
    val value: String,
)
