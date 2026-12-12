package com.mashangkaifan.eat.data.orders

import androidx.room.withTransaction
import com.mashangkaifan.eat.data.AccountScope
import com.mashangkaifan.eat.data.auth.SessionStore
import com.mashangkaifan.eat.data.local.CartItemEntity
import com.mashangkaifan.eat.data.local.EatDatabase
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

class OrderSyncProcessor(
    private val database: EatDatabase,
    private val sessionStore: SessionStore,
    private val kitchenApi: KitchenApi,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val orderStore = OrderLocalStore(database)

    suspend fun processPending(scope: AccountScope): Boolean {
        val session = sessionStore.current() ?: return true
        while (true) {
            val operation = database.syncOperationDao().nextPending(scope.ownerId, scope.kitchenId, scope.gatheringId) ?: return true
            try {
                val request = json.decodeFromString(ApiBatchWrite.serializer(), operation.payloadJson)
                val response = if (scope.gatheringId.isBlank()) kitchenApi.submitBatch(session.token, scope.kitchenId, request)
                    else kitchenApi.submitGatheringBatch(session.token, scope.gatheringId, request)
                database.withTransaction {
                    orderStore.replaceOrder(scope, response)
                    database.syncOperationDao().updateStatus(operation.clientOpId, "SUCCEEDED", operation.attempts, System.currentTimeMillis())
                    request.items.forEach { submitted ->
                        val current = database.orderDao().getCartItem(scope.ownerId, scope.kitchenId, submitted.recipeId, scope.gatheringId)
                        when {
                            current == null -> Unit
                            current.quantity <= submitted.quantity -> database.orderDao().deleteCartItem(scope.ownerId, scope.kitchenId, submitted.recipeId, scope.gatheringId)
                            else -> database.orderDao().upsertCartItem(current.copy(quantity=current.quantity - submitted.quantity))
                        }
                    }
                    requiredRecipeIds(scope).forEach { recipeId ->
                        if (database.orderDao().getCartItem(scope.ownerId, scope.kitchenId, recipeId, scope.gatheringId) == null) {
                            database.orderDao().upsertCartItem(CartItemEntity(scope.ownerId, scope.kitchenId, recipeId, 1, scope.gatheringId))
                        }
                    }
                }
            } catch (_: Exception) {
                val attempts = operation.attempts + 1
                val status = if (attempts >= 5) "FAILED" else "PENDING"
                database.syncOperationDao().updateStatus(operation.clientOpId, status, attempts, System.currentTimeMillis())
                if (attempts < 5) return false
            }
        }
    }

    private suspend fun requiredRecipeIds(scope: AccountScope): Set<String> {
        if (scope.gatheringId.isBlank()) return database.recipeDao().observeRecipesWithDetails(scope.ownerId, scope.kitchenId).first()
            .filter { it.recipe.mustOrder && it.recipe.status == "PUBLISHED" }.map { it.recipe.id }.toSet()
        return database.socialDao().observeGatheringRecipes(scope.ownerId, scope.gatheringId).first().mapNotNull { entity ->
            runCatching { json.decodeFromString(ApiRecipe.serializer(), entity.payloadJson) }.getOrNull()
        }.filter { it.mustOrder && it.status == "PUBLISHED" }.map { it.id }.toSet()
    }
}
