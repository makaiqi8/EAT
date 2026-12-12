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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CategoryRepositoryTest {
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
            produceFile = { java.io.File(context.filesDir, "categories-${UUID.randomUUID()}.preferences_pb") },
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
    fun createRenameMoveAndDeleteCategoriesUpdatesState() = runTest {
        repository.createCategory("热菜")
        repository.createCategory("凉菜")
        var categories = repository.state(backgroundScope).first { it.categories.size == 2 }.categories
        assertEquals(listOf("热菜", "凉菜"), categories.map { it.name })

        repository.moveCategory(categories.first().id, "DOWN")
        categories = repository.state(backgroundScope).first { it.categories.first().name == "凉菜" }.categories
        assertEquals(listOf("凉菜", "热菜"), categories.map { it.name })

        repository.renameCategory(categories.last().id, "家常热菜")
        categories = repository.state(backgroundScope).first { it.categories.any { category -> category.name == "家常热菜" } }.categories
        assertEquals(listOf("凉菜", "家常热菜"), categories.map { it.name })

        repository.deleteCategory(categories.first().id)
        categories = repository.state(backgroundScope).first { it.categories.size == 1 }.categories
        assertEquals("家常热菜", categories.single().name)
    }
}
