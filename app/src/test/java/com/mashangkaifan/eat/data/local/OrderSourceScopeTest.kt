package com.mashangkaifan.eat.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OrderSourceScopeTest {
    private lateinit var database: EatDatabase

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, EatDatabase::class.java).allowMainThreadQueries().build()
    }
    @After fun tearDown() = database.close()

    @Test fun sameRecipeHasIndependentKitchenAndGatheringCartsAndQueues() = runTest {
        database.recipeDao().insertRecipe(RecipeEntity("r1", "u1", "k1", "菜", "", "热菜", 1, 10, 5.0, "简单", "[]"))
        database.orderDao().upsertCartItem(CartItemEntity("u1", "k1", "r1", 1))
        database.orderDao().upsertCartItem(CartItemEntity("u1", "k1", "r1", 2, "g1"))
        assertEquals(1, database.orderDao().observeCart("u1", "k1").first().single().quantity)
        assertEquals(2, database.orderDao().observeCart("u1", "k1", "g1").first().single().quantity)
        database.syncOperationDao().upsert(SyncOperationEntity("op-kitchen", "u1", "k1", "{}", "PENDING", 0, 1, 1))
        database.syncOperationDao().upsert(SyncOperationEntity("op-gathering", "u1", "k1", "{}", "PENDING", 0, 1, 1, "g1"))
        assertEquals("op-kitchen", database.syncOperationDao().nextPending("u1", "k1")?.clientOpId)
        assertEquals("op-gathering", database.syncOperationDao().nextPending("u1", "k1", "g1")?.clientOpId)
    }

    @Test fun orderMapperSeparatesCacheOwnerFromActualSubmitter() {
        val entity = OrderEntity(id="batch-b", orderId="order-b", batchNumber=1, pickupCode="1001",
            ownerId="viewer-a", kitchenId="k1", clientOpId="op-b", status="PENDING", createdAt="now",
            gatheringId="g1", submitterId="user-b", ownerDisplayName="成员 B")
        val order = OrderWithItems(entity, emptyList()).toOrder()
        assertEquals("user-b", order.ownerId)
        assertEquals("g1", order.gatheringId)
        assertEquals("成员 B", order.ownerDisplayName)
    }
}
