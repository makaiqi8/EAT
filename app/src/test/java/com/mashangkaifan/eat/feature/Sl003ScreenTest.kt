package com.mashangkaifan.eat.feature

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.mashangkaifan.eat.R
import com.mashangkaifan.eat.data.AppUiState
import com.mashangkaifan.eat.data.CartItem
import com.mashangkaifan.eat.data.Recipe
import com.mashangkaifan.eat.data.RecipeIngredient
import com.mashangkaifan.eat.data.RecipeNutrition
import com.mashangkaifan.eat.data.RecipeSpec
import com.mashangkaifan.eat.feature.cart.CartScreen
import com.mashangkaifan.eat.feature.home.HomeScreen
import com.mashangkaifan.eat.feature.recipe.RecipeDetailScreen
import com.mashangkaifan.eat.feature.recipe.RecipeManagementScreen
import com.mashangkaifan.eat.ui.AppActions
import com.mashangkaifan.eat.ui.theme.EatTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

internal class RecordingAppActions : AppActions {
    var retries = 0
    var refreshes = 0
    override fun setSearch(query: String) = Unit
    override fun setCategory(category: String) = Unit
    override fun selectDate(date: String) = Unit
    override fun setThemeColor(color: Long) = Unit
    override fun consumeSnackbar() = Unit
    override fun addToCart(recipeId: String) = Unit
    override fun updateCart(recipeId: String, delta: Int) = Unit
    override fun removeCartItem(recipeId: String) = Unit
    override fun clearCart() = Unit
    override suspend fun submitOrder(): Boolean = true
    override fun retryFailedSync() { retries += 1 }
    override fun refreshKitchen() { refreshes += 1 }
    override fun refreshCurrentSource() { refreshes += 1 }
    override fun enterGathering(gathering: com.mashangkaifan.eat.data.social.Gathering) = Unit
    override fun leaveGathering() = Unit
    override fun updateOrderStatus(orderId: String, status: String) = Unit
    override fun bulkUpdateOrders(orderIds: List<String>, status: String) = Unit
    override fun toggleOrderItemCancelled(itemId: String) = Unit
    override fun updateOrderItemQuantity(itemId: String, quantity: Int) = Unit
    override fun deleteOrderItem(itemId: String) = Unit
    override fun createCategory(name: String) = Unit
    override fun renameCategory(categoryId: String, name: String) = Unit
    override fun moveCategory(categoryId: String, direction: String) = Unit
    override fun deleteCategory(categoryId: String) = Unit
    override fun repeatOrder(orderId: String) = Unit
    override fun addMeal(date: String, slot: String, recipeId: String) = Unit
    override fun removeMeal(date: String, slot: String) = Unit
    override suspend fun addRecipe(name: String, description: String, category: String, minutes: Int, difficulty: String, ingredients: List<String>, steps: List<String>): String? = null
    override suspend fun saveRecipe(recipeId: String?, recipe: Recipe): String? = null
    override fun moveRecipe(recipeId: String, direction: String) = Unit
    override fun bulkRecipes(recipeIds: List<String>, status: String) = Unit
    override suspend fun addFridgeItem(name: String, amount: String): Boolean = false
    override fun toggleFridgeConsumed(id: String) = Unit
    override fun markMessageRead(id: String) = Unit
    override fun markAllMessagesRead() = Unit
    override fun randomRecipe(): Recipe? = null
}

private fun screenRecipe() = Recipe(
    id = "r1", title = "完整菜谱", description = "描述", category = "热菜", imageRes = R.drawable.recipe_spread,
    minutes = 18, rating = 4.5, difficulty = "简单", ingredientDetails = listOf(RecipeIngredient("番茄", "2 个")),
    steps = listOf("炒熟"), visibility = "KITCHEN", servings = 2,
    specs = listOf(RecipeSpec("大份", "3 人份")), nutrition = RecipeNutrition(320.0, 18.0, 12.0, 20.0),
)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Sl003ScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun failedCartOffersRetryAndBlocksDuplicateSubmission() {
        val actions = RecordingAppActions()
        val state = AppUiState(recipes = listOf(screenRecipe()), cart = listOf(CartItem("r1", 1)), failedSyncCount = 1)
        compose.setContent { EatTheme { CartScreen(state, actions, {}, {}, {}) } }

        compose.onNodeWithText("重试同步").assertIsDisplayed().performClick()
        compose.onNodeWithTag("submit-order").assertIsNotEnabled()
        assertEquals(1, actions.retries)
    }

    @Test
    fun pendingCartBlocksDuplicateSubmission() {
        val state = AppUiState(recipes = listOf(screenRecipe()), cart = listOf(CartItem("r1", 1)), pendingSyncCount = 1)
        compose.setContent { EatTheme { CartScreen(state, RecordingAppActions(), {}, {}, {}) } }

        compose.onNodeWithText("待同步 1 批", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("submit-order").assertIsNotEnabled()
    }

    @Test
    fun detailShowsCompleteFields() {
        compose.setContent { EatTheme { RecipeDetailScreen("r1", AppUiState(recipes = listOf(screenRecipe())), RecordingAppActions(), {}) } }

        compose.onNodeWithText("公开范围：仅厨房", substring = true).assertExists()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("大份", substring = true))
        compose.onNodeWithText("大份", substring = true).assertExists()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("营养成分", substring = true))
        compose.onNodeWithText("营养成分", substring = true).assertExists()
    }

    @Test
    fun homeRefreshesKitchenAndShowsManagerEntry() {
        val actions = RecordingAppActions()
        compose.setContent {
            EatTheme {
                HomeScreen(
                    AppUiState(recipes = listOf(screenRecipe()), canManageKitchen = true), actions,
                    onRecipe = {}, onAddRecipe = {}, onPlan = {}, onFridge = {}, onCart = {},
                    onRandom = {}, onCategories = {}, onManageRecipes = {},
                )
            }
        }

        compose.onNodeWithContentDescription("菜谱管理").assertIsDisplayed()
        assertEquals(1, actions.refreshes)
    }

    @Test
    fun managementIsReadOnlyForMembers() {
        compose.setContent {
            EatTheme {
                RecipeManagementScreen(AppUiState(recipes = listOf(screenRecipe()), canManageKitchen = false), RecordingAppActions(), {}, {})
            }
        }

        compose.onNodeWithText("仅创建者和管理员可管理菜谱", substring = true).assertIsDisplayed()
        compose.onNodeWithText("批量上架").assertDoesNotExist()
    }
}
