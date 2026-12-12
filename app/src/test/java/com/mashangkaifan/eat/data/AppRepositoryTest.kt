package com.mashangkaifan.eat.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mashangkaifan.eat.data.auth.AuthSession
import com.mashangkaifan.eat.data.auth.SessionStore
import com.mashangkaifan.eat.data.local.DatabaseSeeder
import com.mashangkaifan.eat.data.local.toOrder
import kotlinx.coroutines.flow.MutableStateFlow
import com.mashangkaifan.eat.data.local.EatDatabase
import java.util.UUID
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

private class LegacySessionStore : SessionStore {
    private val mutableSession = MutableStateFlow<AuthSession?>(null)
    override val session = mutableSession
    override suspend fun current() = mutableSession.value
    override suspend fun save(session: AuthSession) { mutableSession.value = session }
    override suspend fun clear() { mutableSession.value = null }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppRepositoryTest {
    private lateinit var database: EatDatabase
    private lateinit var preferences: UserPreferencesRepository
    private lateinit var repository: AppRepository
    private lateinit var store: LegacySessionStore

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, EatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dataStore = PreferenceDataStoreFactory.create(
            produceFile = { java.io.File(context.filesDir, "test-${UUID.randomUUID()}.preferences_pb") },
        )
        preferences = UserPreferencesRepository(dataStore)
        store = LegacySessionStore()
        repository = AppRepository(database, DatabaseSeeder(database), preferences, store)
        runBlocking { repository.initialize() }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun emptyCartCannotCreateOrder() = runBlocking {
        assertFalse(repository.submitOrder())
        assertEquals(1, database.orderDao().countOrders("legacy-demo", "kitchen-family"))
    }

    @Test
    fun sameRecipeAccumulatesAndOrderSnapshotsCart() = runBlocking {
        repository.addToCart("r1")
        repository.addToCart("r1")
        assertEquals(2, database.orderDao().getCartItem("legacy-demo", "kitchen-family", "r1")?.quantity)

        assertTrue(repository.submitOrder())
        assertEquals(0, database.orderDao().observeCart("legacy-demo", "kitchen-family").first().size)
        val order = database.orderDao().observeOrdersWithItems("legacy-demo", "kitchen-family").first().first()
        assertEquals("ORD-1002", order.order.id)
        assertEquals("待接单", order.order.status)
        assertEquals(2, order.items.single().quantity)
        assertEquals("番茄炒蛋", order.items.single().titleSnapshot)
        assertEquals(2, order.toOrder().itemCount)
        assertTrue(order.order.clientOpId.isNotBlank())
    }

    @Test
    fun newRepositoryInstanceSeesPersistedChanges() = runBlocking {
        repository.addToCart("r1")
        repository.addMeal("2026-12-11", "早餐", "r2")
        repository.addFridgeItem("豆腐", "1 盒")
        repository.setThemeColor(0xFF16795A)

        val recreated = AppRepository(database, DatabaseSeeder(database), preferences, store)
        recreated.initialize()
        assertEquals(1, recreated.database.orderDao().getCartItem("legacy-demo", "kitchen-family", "r1")?.quantity)
        val plans = recreated.database.mealPlanDao().observePlans("legacy-demo", "kitchen-family").first().filter { it.slot == "早餐" }
        assertEquals("r2", plans.single().recipeId)
        assertEquals(1, recreated.database.fridgeDao().observeItems("legacy-demo", "kitchen-family").first().count { it.name == "豆腐" })
        assertEquals(0xFF16795A, preferences.themeColor.first())
    }

    @Test
    fun mealSlotIsReplacedInsteadOfDuplicated() = runBlocking {
        repository.addMeal("2026-12-11", "早餐", "r1")
        repository.addMeal("2026-12-11", "早餐", "r2")
        val entries = database.mealPlanDao().observePlans("legacy-demo", "kitchen-family").first().filter { it.date == "2026-12-11" && it.slot == "早餐" }
        assertEquals(1, entries.size)
        assertEquals("r2", entries.single().recipeId)
    }

    @Test
    fun blankRecipeNameIsRejected() = runBlocking {
        assertNull(repository.addRecipe("  ", "", "热菜", 20, "简单", emptyList(), emptyList()))
        assertEquals(6, database.recipeDao().countRecipes("legacy-demo", "kitchen-family"))
    }

    @Test
    fun fridgeItemCanBeAddedAndConsumed() = runBlocking {
        assertTrue(repository.addFridgeItem("豆腐", "1 盒"))
        val item = database.fridgeDao().observeItems("legacy-demo", "kitchen-family").first().last()
        repository.toggleFridgeConsumed(item.id)
        assertTrue(database.fridgeDao().getItem(item.id, "legacy-demo", "kitchen-family")?.consumed == true)
    }

    @Test
    fun seedDoesNotOverwriteOrDuplicateUserData() = runBlocking {
        val id = repository.addRecipe("我的私房菜", "测试", "热菜", 20, "简单", emptyList(), emptyList())
        DatabaseSeeder(database).seedIfNeeded()
        DatabaseSeeder(database).seedIfNeeded()
        assertEquals(7, database.recipeDao().countRecipes("legacy-demo", "kitchen-family"))
        assertEquals(id, database.recipeDao().getRecipeWithDetails(id!!, "legacy-demo", "kitchen-family")?.recipe?.id)
        assertEquals(1, database.orderDao().countOrders("legacy-demo", "kitchen-family"))
    }

    @Test
    fun stateEmitsSeededSnapshot() = runTest {
        val state = repository.state(backgroundScope)
        val snapshot = state.first { !it.isLoading }
        assertEquals(6, snapshot.recipes.size)
        assertEquals(1, snapshot.orders.size)
        assertEquals(4, snapshot.fridge.size)
    }
}
