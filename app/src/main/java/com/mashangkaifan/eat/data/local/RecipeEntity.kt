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
    val status: String = "正常",
    val version: Long = 1,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
)
