package com.mashangkaifan.eat.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mashangkaifan.eat.data.auth.AuthSession
import com.mashangkaifan.eat.data.auth.SessionStore
import com.mashangkaifan.eat.data.local.DatabaseSeeder
import com.mashangkaifan.eat.data.local.EatDatabase
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class ScopedSessionStore : SessionStore {
    private val mutableSession = MutableStateFlow<AuthSession?>(null)
    override val session = mutableSession
    override suspend fun current() = mutableSession.value
    override suspend fun save(session: AuthSession) { mutableSession.value = session }
    override suspend fun clear() { mutableSession.value = null }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AccountIsolationTest {
    private lateinit var database: EatDatabase
    private lateinit var preferences: UserPreferencesRepository
    private lateinit var store: ScopedSessionStore
    private lateinit var repository: AppRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, EatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferences = UserPreferencesRepository(PreferenceDataStoreFactory.create(
            produceFile = { java.io.File(context.filesDir, "scope-${UUID.randomUUID()}.preferences_pb") },
        ))
        store = ScopedSessionStore()
        repository = AppRepository(database, DatabaseSeeder(database), preferences, store)
        runBlocking { repository.initialize() }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun realAccountNeverSeesLegacyDemo() = runTest {
        switchAccount("user-a", "kitchen-a")
        val snapshot = repository.state(backgroundScope).first {
            !it.isLoading && it.ownerId == "user-a" && it.kitchenId == "kitchen-a"
        }

        assertTrue(snapshot.recipes.isEmpty())
        assertTrue(snapshot.cart.isEmpty())
        assertTrue(snapshot.orders.isEmpty())
        assertTrue(snapshot.plans.isEmpty())
        assertTrue(snapshot.fridge.isEmpty())
        assertTrue(snapshot.messages.isEmpty())
        assertTrue(snapshot.posts.isEmpty())
    }

    @Test
    fun writesAreIsolatedByAccountAndKitchen() = runTest {
        switchAccount("user-a", "kitchen-a1")
        val recipeA = repository.addRecipe("A 的菜", "", "热菜", 15, "简单")!!
        repository.addToCart(recipeA)
        repository.addMeal("2026-12-12", "午餐", recipeA)
        repository.addFridgeItem("A 的豆腐", "1 盒")
        assertTrue(repository.submitOrder())

        switchAccount("user-a", "kitchen-a2")
        var snapshot = awaitScope(backgroundScope, "user-a", "kitchen-a2")
        assertTrue(snapshot.recipes.isEmpty())
        assertTrue(snapshot.cart.isEmpty())
        assertTrue(snapshot.orders.isEmpty())
        assertTrue(snapshot.plans.isEmpty())
        assertTrue(snapshot.fridge.isEmpty())

        switchAccount("user-b", "kitchen-b")
        snapshot = awaitScope(backgroundScope, "user-b", "kitchen-b")
        assertTrue(snapshot.recipes.isEmpty())
        val recipeB = repository.addRecipe("B 的菜", "", "热菜", 20, "简单")!!
        repository.addToCart(recipeB)
        snapshot = awaitScope(backgroundScope, "user-b", "kitchen-b") { state ->
            state.recipes.any { it.title == "B 的菜" }
        }
        assertEquals(listOf("B 的菜"), snapshot.recipes.map { it.title })

        switchAccount("user-a", "kitchen-a1")
        snapshot = awaitScope(backgroundScope, "user-a", "kitchen-a1") { state ->
            state.recipes.any { it.title == "A 的菜" } && state.orders.isNotEmpty() && state.fridge.isNotEmpty()
        }
        assertEquals(listOf("A 的菜"), snapshot.recipes.map { it.title })
        assertEquals(recipeA, snapshot.orders.single().items.single().recipeId)
        assertEquals("A 的豆腐", snapshot.fridge.single().name)
        assertEquals("ORD-1001", snapshot.orders.single().id)
        assertFalse(snapshot.recipes.any { it.title == "B 的菜" })
    }

    @Test
    fun orderSnapshotHasNameAndQuantityWithoutPriceColumns() = runTest {
        switchAccount("user-a", "kitchen-a")
        val recipeId = repository.addRecipe("番茄炒蛋", "", "热菜", 12, "简单")!!
        repository.addToCart(recipeId)
        repository.addToCart(recipeId)
        assertTrue(repository.submitOrder())

        val order = repository.state(backgroundScope).first {
            it.ownerId == "user-a" && it.kitchenId == "kitchen-a" && it.orders.isNotEmpty()
        }.orders.single()
        assertEquals("ORD-1001", order.id)
        assertEquals(2, order.itemCount)
        assertEquals("番茄炒蛋", database.orderDao().observeOrdersWithItems("user-a", "kitchen-a").first().single().items.single().titleSnapshot)
        assertFalse(columnNames("orders").contains("total"))
        assertFalse(columnNames("order_items").contains("priceSnapshot"))
    }

    private suspend fun switchAccount(userId: String, kitchenId: String) {
        store.save(AuthSession("token-$userId", userId, "CODE$userId", "13800000000", kitchenId))
        preferences.setCurrentKitchenId(kitchenId)
    }

    private suspend fun awaitScope(
        scope: CoroutineScope,
        ownerId: String,
        kitchenId: String,
        predicate: (AppUiState) -> Boolean = { true },
    ): AppUiState = repository.state(scope).first {
        !it.isLoading && it.ownerId == ownerId && it.kitchenId == kitchenId && predicate(it)
    }

    private fun columnNames(table: String): Set<String> =
        database.openHelper.readableDatabase.query("PRAGMA table_info($table)").use { cursor ->
            buildSet {
                while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("name")))
            }
        }
}
