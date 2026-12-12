package com.mashangkaifan.eat.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "contacts", primaryKeys = ["cacheOwnerId", "id"])
data class ContactEntity(
    val cacheOwnerId: String, val id: String, val userId: String,
    val publicCode: String, val nickname: String, val status: String, val direction: String,
)

@Entity(tableName = "gatherings", primaryKeys = ["cacheOwnerId", "id"])
data class GatheringEntity(
    val cacheOwnerId: String, val id: String, val hostId: String, val kitchenId: String,
    val title: String, val visibility: String, val status: String, val inviteCode: String,
    val startsAt: String, val endsAt: String,
)

@Entity(tableName = "gathering_members", primaryKeys = ["cacheOwnerId", "gatheringId", "userId"])
data class GatheringMemberEntity(
    val cacheOwnerId: String, val gatheringId: String, val userId: String,
    val publicCode: String, val nickname: String, val role: String, val status: String,
)

@Entity(tableName = "gathering_recipes", primaryKeys = ["cacheOwnerId", "gatheringId", "recipeId"],
    indices = [Index(value = ["cacheOwnerId", "gatheringId"])])
data class GatheringRecipeEntity(
    val cacheOwnerId: String, val gatheringId: String, val recipeId: String, val payloadJson: String,
)

@Entity(tableName = "messages", indices = [Index(value = ["ownerId", "kitchenId"])])
data class MessageEntity(
    @PrimaryKey val id: String, val ownerId: String, val kitchenId: String,
    val title: String, val body: String, val time: String, val unread: Boolean, val kind: String,
)

@Entity(tableName = "posts", indices = [Index(value = ["ownerId", "kitchenId"])])
data class FoodPostEntity(
    @PrimaryKey val id: String, val ownerId: String, val kitchenId: String,
    val title: String, val author: String, val imageRes: Int, val likes: Int, val tag: String,
)
