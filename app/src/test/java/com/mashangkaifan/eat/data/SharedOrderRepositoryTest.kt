package com.mashangkaifan.eat.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mashangkaifan.eat.data.auth.AuthSession
import com.mashangkaifan.eat.data.auth.SessionStore
import com.mashangkaifan.eat.data.local.DatabaseSeeder
import com.mashangkaifan.eat.data.local.EatDatabase
import com.mashangkaifan.eat.data.orders.ApiBatch
import com.mashangkaifan.eat.data.orders.ApiBatchWrite
import com.mashangkaifan.eat.data.orders.ApiCancellationWrite
import com.mashangkaifan.eat.data.orders.ApiCategory
import com.mashangkaifan.eat.data.orders.ApiCategoryDirection
import com.mashangkaifan.eat.data.orders.ApiCategoryList
import com.mashangkaifan.eat.data.orders.ApiCategoryWrite
import com.mashangkaifan.eat.data.orders.ApiMember
import com.mashangkaifan.eat.data.orders.ApiMemberList
import com.mashangkaifan.eat.data.orders.ApiOrder
import com.mashangkaifan.eat.data.orders.ApiOrderItem
import com.mashangkaifan.eat.data.orders.ApiOrderList
import com.mashangkaifan.eat.data.orders.ApiRecipe
import com.mashangkaifan.eat.data.orders.ApiRecipeList
import com.mashangkaifan.eat.data.orders.ApiRecipeWrite
import com.mashangkaifan.eat.data.orders.ApiStatusWrite
import com.mashangkaifan.eat.data.orders.KitchenApi
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

internal class FakeSessionStore : SessionStore {
    private val mutableSession = MutableStateFlow<AuthSession?>(null)
    override val session = mutableSession
    override suspend fun current() = mutableSession.value
    override suspend fun save(session: AuthSession) { mutableSession.value = session }
    override suspend fun clear() { mutableSession.value = null }
}

class FakeKitchenApi : KitchenApi {
    var submitCount = 0
    var submitError: RuntimeException? = null
    private val categoryItems = mutableListOf<ApiCategory>()
    var lastBatch: ApiBatchWrite? = null
    private val firstItem = ApiOrderItem("item-1", "server-recipe", "A 的菜", "标准", 1)
    private val secondItem = ApiOrderItem("item-2", "server-recipe", "A 的菜", "大份", 2)
    private val firstBatch = ApiBatch("batch-1", 1, "op-00000001", "2026-12-12 10:00:00.000Z", listOf(firstItem))
    private val secondBatch = ApiBatch("batch-2", 2, "op-00000002", "2026-12-12 10:05:00.000Z", listOf(secondItem))
    private var order = ApiOrder("order-1", "kitchen-a", "user-a", 1000, "PENDING", "2026-12-12 10:00:00.000Z", listOf(firstBatch, secondBatch))

    override suspend fun createRecipe(token: String, kitchenId: String, request: ApiRecipeWrite): ApiRecipe =
        ApiRecipe("server-recipe", request.title, request.description, request.category, request.status)

    override suspend fun recipes(token: String, kitchenId: String): ApiRecipeList = ApiRecipeList(emptyList())
    override suspend fun categories(token: String, kitchenId: String): ApiCategoryList = ApiCategoryList(categoryItems.sortedBy { it.position })
    override suspend fun createCategory(token: String, kitchenId: String, request: ApiCategoryWrite): ApiCategory {
        val category = ApiCategory("category-${categoryItems.size + 1}", request.name, categoryItems.size + 1)
        categoryItems += category
        return category
    }
    override suspend fun moveCategory(token: String, categoryId: String, request: ApiCategoryDirection): ApiCategory {
        val index = categoryItems.indexOfFirst { it.id == categoryId }
        val target = if (request.direction == "UP") index - 1 else index + 1
        check(target in categoryItems.indices)
        val current = categoryItems[index]
        val neighbor = categoryItems[target]
        categoryItems[index] = current.copy(position = neighbor.position)
        categoryItems[target] = neighbor.copy(position = current.position)
        return categoryItems[index]
    }
    override suspend fun renameCategory(token: String, categoryId: String, request: ApiCategoryWrite): ApiCategory {
        val index = categoryItems.indexOfFirst { it.id == categoryId }
        check(index >= 0)
        categoryItems[index] = categoryItems[index].copy(name = request.name)
        return categoryItems[index]
    }
    override suspend fun deleteCategory(token: String, categoryId: String) {
        categoryItems.removeAll { it.id == categoryId }
    }
    override suspend fun members(token: String, kitchenId: String): ApiMemberList =
        ApiMemberList(listOf(ApiMember("member-1", "user-a", "OWNER")))
    override suspend fun orders(token: String, kitchenId: String): ApiOrderList = ApiOrderList(listOf(order))

    override suspend fun submitBatch(token: String, kitchenId: String, request: ApiBatchWrite): ApiOrder {
        submitCount += 1
        submitError?.let { throw it }
        lastBatch = request
        return order.copy(batches = listOf(firstBatch))
    }

    override suspend fun updateOrderStatus(token: String, orderId: String, request: ApiStatusWrite): ApiOrder {
        order = order.copy(status = request.status)
        return order
    }

    override suspend fun cancelItem(token: String, itemId: String, request: ApiCancellationWrite): ApiOrder {
        order = order.copy(
            status = "CANCELLED",
            batches = order.batches.map { batch ->
                batch.copy(items = batch.items.map { item -> if (item.id == itemId) item.copy(status = "CANCELLED") else item })
            },
        )
        return order
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SharedOrderRepositoryTest {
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
            produceFile = { java.io.File(context.filesDir, "shared-${UUID.randomUUID()}.preferences_pb") },
        ))
        store = FakeSessionStore()
        api = FakeKitchenApi()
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
    fun remoteBatchPersistsSnapshotClearsCartAndRefreshesWithoutDuplicates() = runTest {
        val recipeId = repository.addRecipe("A 的菜", "", "热菜", 15, "简单")!!
        assertEquals("server-recipe", recipeId)
        repository.addToCart(recipeId)
        assertTrue(repository.submitOrder())
        repository.drainSyncQueue()
        assertEquals(1, api.lastBatch?.items?.size)
        assertEquals("server-recipe", api.lastBatch?.items?.single()?.recipeId)

        var snapshot = repository.state(backgroundScope).first { it.orders.isNotEmpty() && it.cart.isEmpty() }
        assertEquals("order-1", snapshot.orders.single().id)
        assertEquals("batch-1", snapshot.orders.single().batchId)
        assertEquals("A 的菜", snapshot.orders.single().items.single().titleSnapshot)

        repository.refreshKitchen()
        snapshot = repository.state(backgroundScope).first { it.canManageKitchen && it.orders.size == 2 }
        assertEquals(listOf(1, 2), snapshot.orders.map { it.batchNumber }.sorted())
        assertTrue(snapshot.canManageKitchen)

        repository.updateOrderStatus("order-1", "COMPLETED")
        snapshot = repository.state(backgroundScope).first { it.orders.first().status == "COMPLETED" }
        assertEquals("COMPLETED", snapshot.orders.first().status)

        repository.toggleOrderItemCancelled("item-1")
        snapshot = repository.state(backgroundScope).first { state ->
            state.orders.flatMap { it.items }.any { it.id == "item-1" && it.status == "CANCELLED" }
        }
        assertEquals("CANCELLED", snapshot.orders.first().status)
    }
}
