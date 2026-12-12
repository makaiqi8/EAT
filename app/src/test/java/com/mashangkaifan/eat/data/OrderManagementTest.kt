package com.mashangkaifan.eat.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mashangkaifan.eat.data.auth.AuthSession
import com.mashangkaifan.eat.data.local.DatabaseSeeder
import com.mashangkaifan.eat.data.local.EatDatabase
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OrderManagementTest {
    private lateinit var database: EatDatabase
    private lateinit var preferences: UserPreferencesRepository
    private lateinit var store: FakeSessionStore
    private lateinit var api: FakeKitchenApi
    private lateinit var repository: AppRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, EatDatabase::class.java).allowMainThreadQueries().build()
        preferences = UserPreferencesRepository(PreferenceDataStoreFactory.create(
            produceFile = { java.io.File(context.filesDir, "orders-${UUID.randomUUID()}.preferences_pb") },
        ))
        store = FakeSessionStore()
        api = FakeKitchenApi()
        api.useSingleBatch()
        repository = AppRepository(database, DatabaseSeeder(database), preferences, store, api)
        runBlocking {
            repository.initialize()
            store.save(AuthSession("token", "user-a", "CODEA", "13800000000", "kitchen-a"))
            preferences.setCurrentKitchenId("kitchen-a")
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun itemQuantityDeleteAndBulkStatusArePersisted() = runTest {
        val recipeId = repository.addRecipe("订单菜", "", "热菜", 15, "简单")!!
        repository.addToCart(recipeId)
        repository.submitOrder()
        repository.drainSyncQueue()

        repository.updateOrderItemQuantity("item-1", 3)
        var snapshot = repository.state(backgroundScope).first { state ->
            state.orders.flatMap { it.items }.any { it.id == "item-1" && it.quantity == 3 }
        }
        assertEquals(3, snapshot.orders.single().items.single().quantity)

        repository.bulkUpdateOrders(listOf("order-1"), "COMPLETED")
        snapshot = repository.state(backgroundScope).first { it.orders.single().status == "COMPLETED" }
        assertEquals("COMPLETED", snapshot.orders.single().status)

        repository.deleteOrderItem("item-1")
        snapshot = repository.state(backgroundScope).first { it.orders.single().items.isEmpty() }
        assertEquals("CANCELLED", snapshot.orders.single().status)

        repository.bulkUpdateOrders(listOf("order-1"), "DELETE")
        snapshot = repository.state(backgroundScope).first { it.orders.isEmpty() }
        assertTrue(snapshot.orders.isEmpty())
    }
}
