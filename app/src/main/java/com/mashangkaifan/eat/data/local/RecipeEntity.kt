package com.mashangkaifan.eat.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "recipes",
    indices = [
        Index(value = ["ownerId", "kitchenId"]),
        Index(value = ["ownerId", "kitchenId", "category"]),
    ],
)
data class RecipeEntity(
    @PrimaryKey val id: String,
    val ownerId: String,
    val kitchenId: String,
    val title: String,
    val description: String,
    val category: String,
    val imageRes: Int,
    val minutes: Int,
    val rating: Double,
    val difficulty: String,
    val tagsJson: String,
    val status: String = "PUBLISHED",
    val version: Long = 1,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
    val coverUrl: String = "",
    val visibility: String = "PRIVATE",
    val servings: Int = 1,
    val specsJson: String = "[]",
    val nutritionJson: String = "{}",
    val mustOrder: Boolean = false,
    val position: Int = 0,
    val sales: Int = 0,
)
