package com.mashangkaifan.eat.data.local

import androidx.room.withTransaction
import com.mashangkaifan.eat.data.initialState
import javax.inject.Inject

class DatabaseSeeder @Inject constructor(
    private val database: EatDatabase,
) {
    suspend fun seedIfNeeded() = database.withTransaction {
        val seedDao = database.seedDao()
        if (seedDao.getValue("initial_v1") != null) return@withTransaction
        val ownerId = "legacy-demo"
        val kitchenId = "kitchen-family"
        val state = initialState()

        state.recipes.forEach { recipe ->
            database.recipeDao().upsertRecipe(
                recipe = recipe.toEntity(ownerId, kitchenId),
                ingredients = recipe.toIngredientEntities(),
                steps = recipe.toStepEntities(),
            )
        }
        state.orders.forEach { order ->
            database.orderDao().insertOrder(order.toEntity(ownerId, kitchenId, "seed-${order.id}"))
            database.orderDao().insertOrderItems(order.toItemEntities(state.recipes))
        }
        state.plans.forEach { database.mealPlanDao().upsertPlan(it.toEntity(ownerId, kitchenId)) }
        state.fridge.forEach { database.fridgeDao().upsertItem(it.toEntity(ownerId, kitchenId)) }
        database.messageDao().insertMessages(state.messages.map { it.toEntity(ownerId, kitchenId) })
        database.postDao().insertPosts(state.posts.map { it.toEntity(ownerId, kitchenId) })
        seedDao.insert(SeedMetadataEntity("initial_v1", "1"))
    }
}
