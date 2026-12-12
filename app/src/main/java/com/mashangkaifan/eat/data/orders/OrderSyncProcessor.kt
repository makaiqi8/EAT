package com.mashangkaifan.eat.data.orders

import androidx.room.withTransaction
import com.mashangkaifan.eat.data.AccountScope
import com.mashangkaifan.eat.data.auth.SessionStore
import com.mashangkaifan.eat.data.local.EatDatabase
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
                    database.orderDao().clearCart(scope.ownerId, scope.kitchenId)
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
