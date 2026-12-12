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
            val operation = database.syncOperationDao().nextPending(scope.ownerId, scope.kitchenId) ?: return true
            try {
                val request = json.decodeFromString(ApiBatchWrite.serializer(), operation.payloadJson)
                val response = kitchenApi.submitBatch(session.token, scope.kitchenId, request)
                database.withTransaction {
                    orderStore.replaceOrder(scope, response)
                    database.syncOperationDao().updateStatus(operation.clientOpId, "SUCCEEDED", operation.attempts, System.currentTimeMillis())
                    request.items.forEach { submitted ->
                        val current = database.orderDao().getCartItem(scope.ownerId, scope.kitchenId, submitted.recipeId)
                        when {
                            current == null -> Unit
                            current.quantity <= submitted.quantity -> database.orderDao().deleteCartItem(scope.ownerId, scope.kitchenId, submitted.recipeId)
                            else -> database.orderDao().upsertCartItem(current.copy(quantity = current.quantity - submitted.quantity))
                        }
                    }
                    val required = database.recipeDao().observeRecipesWithDetails(scope.ownerId, scope.kitchenId).first()
                        .filter { it.recipe.mustOrder && it.recipe.status == "PUBLISHED" }
                    required.forEach { details ->
                        if (database.orderDao().getCartItem(scope.ownerId, scope.kitchenId, details.recipe.id) == null) {
                            database.orderDao().upsertCartItem(CartItemEntity(scope.ownerId, scope.kitchenId, details.recipe.id, 1))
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
}
