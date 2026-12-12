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
import kotlinx.coroutines.flow.MutableStateFlow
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

private class QueueSessionStore : SessionStore {
    private val mutableSession = MutableStateFlow<AuthSession?>(null)
    override val session = mutableSession
    override suspend fun current() = mutableSession.value
    override suspend fun save(session: AuthSession) { mutableSession.value = session }
    override suspend fun clear() { mutableSession.value = null }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyncQueueTest {
    private lateinit var database: EatDatabase
    private lateinit var preferences: UserPreferencesRepository
    private lateinit var store: QueueSessionStore
    private lateinit var api: FakeKitchenApi
    private lateinit var repository: AppRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, EatDatabase::class.java).allowMainThreadQueries().build()
        preferences = UserPreferencesRepository(PreferenceDataStoreFactory.create(
            produceFile = { java.io.File(context.filesDir, "queue-${UUID.randomUUID()}.preferences_pb") },
        ))
        store = QueueSessionStore()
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
    fun submitQueuesBeforeSyncAndReplayDoesNotDuplicate() = runTest {
        val recipeId = repository.addRecipe("离线菜", "", "热菜", 15, "简单")!!
        repository.addToCart(recipeId)
        assertTrue(repository.submitOrder())
        assertEquals(0, api.submitCount)
        assertTrue(database.orderDao().observeCart("user-a", "kitchen-a").first().isNotEmpty())
        val queued = database.syncOperationDao().nextPending("user-a", "kitchen-a")!!

        repository.drainSyncQueue()

        assertEquals(queued.clientOpId, api.lastBatch?.clientOpId)

        assertEquals(1, api.submitCount)
        assertTrue(database.orderDao().observeCart("user-a", "kitchen-a").first().isEmpty())
        val snapshot = repository.state(backgroundScope).first { it.orders.isNotEmpty() }
        assertEquals("order-1", snapshot.orders.single().id)

        repository.drainSyncQueue()
        assertEquals(1, api.submitCount)
    }


    @Test
    fun failedSyncKeepsCartAndCanRecover() = runTest {
        val recipeId = repository.addRecipe("离线菜", "", "热菜", 15, "简单")!!
        repository.addToCart(recipeId)
        assertTrue(repository.submitOrder())
        val queued = database.syncOperationDao().nextPending("user-a", "kitchen-a")!!
        api.submitError = RuntimeException("offline")

        repository.drainSyncQueue()

        assertEquals(1, api.submitCount)
        assertEquals(1, database.syncOperationDao().getOperation(queued.clientOpId)?.attempts)
        assertEquals("PENDING", database.syncOperationDao().getOperation(queued.clientOpId)?.status)
        assertTrue(database.orderDao().observeCart("user-a", "kitchen-a").first().isNotEmpty())

        api.submitError = null
        repository.drainSyncQueue()

        assertEquals(2, api.submitCount)
        assertEquals("SUCCEEDED", database.syncOperationDao().getOperation(queued.clientOpId)?.status)
        assertTrue(database.orderDao().observeCart("user-a", "kitchen-a").first().isEmpty())
    }

    @Test
    fun failedSyncStopsAfterFiveAttemptsWithoutClearingCart() = runTest {
        val recipeId = repository.addRecipe("离线菜", "", "热菜", 15, "简单")!!
        repository.addToCart(recipeId)
        assertTrue(repository.submitOrder())
        val queued = database.syncOperationDao().nextPending("user-a", "kitchen-a")!!
        api.submitError = RuntimeException("offline")

        repeat(5) { repository.drainSyncQueue() }

        assertEquals(5, api.submitCount)
        assertEquals(5, database.syncOperationDao().getOperation(queued.clientOpId)?.attempts)
        assertEquals("FAILED", database.syncOperationDao().getOperation(queued.clientOpId)?.status)
        assertTrue(database.orderDao().observeCart("user-a", "kitchen-a").first().isNotEmpty())

        repository.drainSyncQueue()
        assertEquals(5, api.submitCount)
    }


    @Test
    fun pendingOperationPreventsDuplicateSubmission() = runTest {
        val recipeId = repository.addRecipe("离线菜", "", "热菜", 15, "简单")!!
        repository.addToCart(recipeId)
        assertTrue(repository.submitOrder())

        assertEquals(false, repository.submitOrder())
        repository.drainSyncQueue()

        assertEquals(1, api.submitCount)
    }

    @Test
    fun cartAdditionsAfterEnqueueSurviveSuccessfulSync() = runTest {
        val recipeId = repository.addRecipe("离线菜", "", "热菜", 15, "简单")!!
        repository.addToCart(recipeId)
        assertTrue(repository.submitOrder())
        repository.addToCart(recipeId)

        repository.drainSyncQueue()

        val cart = database.orderDao().observeCart("user-a", "kitchen-a").first()
        assertEquals(1, cart.size)
        assertEquals(1, cart.single().quantity)
    }

    @Test
    fun failedOperationCanBeRetriedWithSameClientOpId() = runTest {
        val recipeId = repository.addRecipe("离线菜", "", "热菜", 15, "简单")!!
        repository.addToCart(recipeId)
        assertTrue(repository.submitOrder())
        val queued = database.syncOperationDao().nextPending("user-a", "kitchen-a")!!
        api.submitError = RuntimeException("offline")
        repeat(5) { repository.drainSyncQueue() }
        api.submitError = null

        assertTrue(repository.retryFailedSync())
        assertEquals("PENDING", database.syncOperationDao().getOperation(queued.clientOpId)?.status)
        repository.drainSyncQueue()

        assertEquals(6, api.submitCount)
        assertEquals(queued.clientOpId, api.lastBatch?.clientOpId)
        assertEquals("SUCCEEDED", database.syncOperationDao().getOperation(queued.clientOpId)?.status)
    }
}
