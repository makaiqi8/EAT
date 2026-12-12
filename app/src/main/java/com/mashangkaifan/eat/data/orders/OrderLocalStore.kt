package com.mashangkaifan.eat.data.orders

import com.mashangkaifan.eat.data.AccountScope
import com.mashangkaifan.eat.data.local.EatDatabase
import com.mashangkaifan.eat.data.local.toEntity
import com.mashangkaifan.eat.data.local.toItemEntities

class OrderLocalStore(private val database: EatDatabase) {
    suspend fun replaceOrders(scope: AccountScope, remoteOrders: List<ApiOrder>) {
        database.orderDao().deleteOrders(scope.ownerId, scope.kitchenId, scope.gatheringId)
        remoteOrders.forEach { insertRemoteBatches(scope, it) }
    }

    suspend fun replaceOrder(scope: AccountScope, remoteOrder: ApiOrder) {
        database.orderDao().deleteOrder(scope.ownerId, scope.kitchenId, remoteOrder.id, scope.gatheringId)
        insertRemoteBatches(scope, remoteOrder)
    }

    private suspend fun insertRemoteBatches(scope: AccountScope, remoteOrder: ApiOrder) {
        remoteOrder.toDomainBatches().forEach { batch ->
            database.orderDao().insertOrder(batch.toEntity(scope.ownerId, scope.kitchenId, batch.batchId, scope.gatheringId))
            database.orderDao().insertOrderItems(batch.toItemEntities(emptyList()))
        }
    }
}
