package com.mashangkaifan.eat.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mashangkaifan.eat.data.auth.AuthSession
import com.mashangkaifan.eat.data.local.DatabaseSeeder
import com.mashangkaifan.eat.data.local.EatDatabase
import com.mashangkaifan.eat.data.social.Gathering
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GatheringOrderRepositoryTest {
    private lateinit var database: EatDatabase
    private lateinit var preferences: UserPreferencesRepository
    private lateinit var session: FakeSessionStore
    private lateinit var api: FakeKitchenApi
    private lateinit var repository: AppRepository

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, EatDatabase::class.java).allowMainThreadQueries().build()
        preferences = UserPreferencesRepository(PreferenceDataStoreFactory.create(produceFile={ File(context.filesDir, "gathering-${UUID.randomUUID()}.preferences_pb") }))
        session = FakeSessionStore(); api = FakeKitchenApi(); repository = AppRepository(database, DatabaseSeeder(database), preferences, session, api)
        runBlocking { repository.initialize(); session.save(AuthSession("token", "user-a", "CODEA", "", "kitchen-a")); preferences.setCurrentKitchenId("kitchen-a") }
    }
    @After fun tearDown() = database.close()
    private fun gathering(status: String="ACTIVE") = Gathering("g1", "host-b", "kitchen-a", "周末聚餐", "PRIVATE", status, "", "", "", emptyList())
    private suspend fun prepareKitchenCart(): String {
        val id = repository.addRecipe("共享菜", "", "热菜", 10, "简单")!!
        repository.addToCart(id); return id
    }

    @Test fun gatheringSubmissionDoesNotClearKitchenCart() = runTest {
        val id = prepareKitchenCart()
        repository.enterGathering(gathering()); repository.refreshCurrentSource(); repository.addToCart(id)
        assertTrue(repository.submitOrder()); repository.drainSyncQueue()
        assertEquals(1, api.gatheringSubmitCount); assertEquals(0, api.submitCount)
        assertTrue(database.orderDao().observeCart("user-a", "kitchen-a", "g1").first().isEmpty())
        repository.addToCart(id); repository.clearCart()
        assertTrue(database.orderDao().observeCart("user-a", "kitchen-a", "g1").first().isEmpty())
        repository.leaveGathering()
        assertEquals(1, database.orderDao().observeCart("user-a", "kitchen-a").first().size)
    }

    @Test fun remoteOrdersPreserveActualSubmitters() = runTest {
        api.useTwoGatheringOwners(); repository.enterGathering(gathering()); repository.refreshCurrentSource()
        assertEquals(2, database.orderDao().observeOrdersWithItems("user-a", "kitchen-a", "g1").first().size)
        val state = repository.state(backgroundScope).first { it.gatheringId == "g1" && it.orders.size == 2 }
        assertEquals(setOf("user-a", "user-b"), state.orders.map { it.ownerId }.toSet())
        assertEquals(setOf("成员 A", "成员 B"), state.orders.map { it.ownerDisplayName }.toSet())
        assertEquals(setOf("user-a"), database.orderDao().observeOrdersWithItems("user-a", "kitchen-a", "g1").first().map { it.order.ownerId }.toSet())
    }

    @Test fun gatheringSyncKeepsKitchenOrders() = runTest {
        prepareKitchenCart(); assertTrue(repository.submitOrder()); repository.drainSyncQueue()
        repository.enterGathering(gathering()); repository.refreshCurrentSource(); repository.addToCart("server-recipe")
        assertTrue(repository.submitOrder()); repository.drainSyncQueue()
        repository.leaveGathering()
        assertTrue(database.orderDao().observeOrdersWithItems("user-a", "kitchen-a").first().isNotEmpty())
        assertTrue(database.orderDao().observeOrdersWithItems("user-a", "kitchen-a", "g1").first().isNotEmpty())
    }

    @Test fun gatheringRecipeCacheDoesNotOverwriteKitchenCache() = runTest {
        val id = prepareKitchenCart(); repository.bulkRecipes(listOf(id), "HIDDEN")
        repository.enterGathering(gathering()); repository.refreshCurrentSource()
        repository.leaveGathering(); repository.refreshKitchen()
        val state = repository.state(backgroundScope).first { it.recipes.isNotEmpty() }
        assertEquals("HIDDEN", state.recipes.single { it.id == id }.status)
    }
}
