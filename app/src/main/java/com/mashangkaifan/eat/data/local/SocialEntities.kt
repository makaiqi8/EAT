package com.mashangkaifan.eat.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "messages", indices = [Index(value = ["ownerId", "kitchenId"])])
data class MessageEntity(
    @PrimaryKey val id: String,
    val ownerId: String,
    val kitchenId: String,
    val title: String,
    val body: String,
    val time: String,
    val unread: Boolean,
    val kind: String,
)

@Entity(tableName = "posts", indices = [Index(value = ["ownerId", "kitchenId"])])
data class FoodPostEntity(
    @PrimaryKey val id: String,
    val ownerId: String,
    val kitchenId: String,
    val title: String,
    val author: String,
    val imageRes: Int,
    val likes: Int,
    val tag: String,
)
