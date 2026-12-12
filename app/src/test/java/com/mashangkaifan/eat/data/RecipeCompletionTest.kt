package com.mashangkaifan.eat.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mashangkaifan.eat.R
import com.mashangkaifan.eat.data.auth.AuthSession
import com.mashangkaifan.eat.data.local.DatabaseSeeder
import com.mashangkaifan.eat.data.local.EatDatabase
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RecipeCompletionTest {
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
            produceFile = { java.io.File(context.filesDir, "recipes-${UUID.randomUUID()}.preferences_pb") },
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
    fun fullRecipeCanBeCreatedEditedSortedAndBulkManaged() = runTest {
        val input = Recipe(
            id = "",
            title = "完整菜谱",
            description = "全部字段",
            category = "热菜",
            imageRes = R.drawable.recipe_spread,
            minutes = 18,
            rating = 4.5,
            difficulty = "简单",
            tags = listOf("家常", "下饭"),
            ingredientDetails = listOf(RecipeIngredient("番茄", "2 个"), RecipeIngredient("鸡蛋", "3 枚")),
            steps = listOf("洗菜", "炒熟"),
            coverUrl = "https://example.com/cover.webp",
            visibility = "KITCHEN",
            servings = 2,
            specs = listOf(RecipeSpec("大份", "3 人份", listOf(RecipeIngredient("番茄", "3 个")))),
            nutrition = RecipeNutrition(320.5, 18.0, 12.0, 20.0),
            mustOrder = true,
        )
        val id = repository.saveRecipe(null, input)!!
        val secondId = repository.saveRecipe(null, input.copy(title = "第二道菜", mustOrder = false))!!
        repository.moveRecipe(id, "DOWN")
        var snapshot = repository.state(backgroundScope).first { it.recipes.size == 2 && it.recipes.first().id == secondId }
        assertEquals(listOf(secondId, id), snapshot.recipes.map { it.id })
        assertEquals(4.5, snapshot.recipes.single { it.id == id }.rating, 0.0)
        assertEquals("大份", snapshot.recipes.single { it.id == id }.specs.single().name)

        repository.saveRecipe(id, snapshot.recipes.single { it.id == id }.copy(
            title = "完整菜谱改",
            status = "HIDDEN",
            rating = 5.0,
            tags = listOf("更新"),
            ingredientDetails = listOf(RecipeIngredient("鸡蛋", "4 枚")),
            steps = listOf("炒匀"),
            minutes = 16,
            servings = 1,
            specs = emptyList(),
            nutrition = RecipeNutrition(300.0, 19.0, 10.0, 18.0),
            mustOrder = false,
        ))
        snapshot = repository.state(backgroundScope).first { it.recipes.single { recipe -> recipe.id == id }.title == "完整菜谱改" }
        val saved = snapshot.recipes.single { it.id == id }
        assertEquals("https://example.com/cover.webp", saved.coverUrl)
        assertEquals("KITCHEN", saved.visibility)
        assertEquals("HIDDEN", saved.status)
        assertEquals("4 枚", saved.allIngredients.single().amount)
        assertEquals(16, saved.minutes)
        assertEquals(300.0, saved.nutrition.calories, 0.0)
        assertFalse(saved.mustOrder)

        repository.bulkRecipes(listOf(id, secondId), "HIDDEN")
        snapshot = repository.state(backgroundScope).first { it.recipes.all { recipe -> recipe.status == "HIDDEN" } }
        assertEquals(2, snapshot.recipes.size)
        repository.bulkRecipes(listOf(id, secondId), "DELETE")
        snapshot = repository.state(backgroundScope).first { it.recipes.isEmpty() }
        assertTrue(snapshot.recipes.isEmpty())
    }

    @Test
    fun requiredRecipeIsAddedAndCannotBeRemovedByMember() = runTest {
        val required = Recipe(
            id = "", title = "必点菜", description = "", category = "热菜", imageRes = R.drawable.recipe_spread,
            minutes = 10, rating = 5.0, difficulty = "简单", mustOrder = true,
        )
        repository.saveRecipe(null, required)
        api.memberRole = "MEMBER"

        repository.refreshKitchen()
        repository.removeCartItem("server-recipe")
        repository.clearCart()

        val cart = database.orderDao().observeCart("user-a", "kitchen-a").first()
        assertEquals(1, cart.size)
        assertEquals("server-recipe", cart.single().recipeId)
        assertEquals(1, cart.single().quantity)
        assertFalse(repository.state(backgroundScope).value.canManageKitchen)
    }
}
