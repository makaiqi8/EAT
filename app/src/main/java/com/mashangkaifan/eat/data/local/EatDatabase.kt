package com.mashangkaifan.eat.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        RecipeEntity::class,
        IngredientEntity::class,
        StepEntity::class,
        CartItemEntity::class,
        OrderEntity::class,
        OrderItemEntity::class,
        MealPlanEntryEntity::class,
        FridgeItemEntity::class,
        MessageEntity::class,
        FoodPostEntity::class,
        SeedMetadataEntity::class,
        KitchenEntity::class,
        SyncOperationEntity::class,
        ContactEntity::class,
        GatheringEntity::class,
        GatheringMemberEntity::class,
        GatheringRecipeEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
abstract class EatDatabase : RoomDatabase() {
    abstract fun recipeDao(): RecipeDao
    abstract fun orderDao(): OrderDao
    abstract fun mealPlanDao(): MealPlanDao
    abstract fun fridgeDao(): FridgeDao
    abstract fun messageDao(): MessageDao
    abstract fun postDao(): PostDao
    abstract fun seedDao(): SeedDao
    abstract fun kitchenDao(): KitchenDao
    abstract fun syncOperationDao(): SyncOperationDao
    abstract fun socialDao(): SocialDao
}
