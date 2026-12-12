package com.mashangkaifan.eat.data

import kotlinx.serialization.Serializable

@Serializable
data class RecipeIngredient(
    val name: String,
    val amount: String = "",
)

@Serializable
data class RecipeSpec(
    val name: String,
    val serving: String = "",
    val ingredients: List<RecipeIngredient> = emptyList(),
)

@Serializable
data class RecipeNutrition(
    val calories: Double = 0.0,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
)

data class Recipe(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val imageRes: Int,
    val minutes: Int,
    val rating: Double,
    val difficulty: String,
    val tags: List<String> = emptyList(),
    val ingredients: List<String> = emptyList(),
    val steps: List<String> = emptyList(),
    val ingredientDetails: List<RecipeIngredient> = emptyList(),
    val coverUrl: String = "",
    val status: String = "PUBLISHED",
    val visibility: String = "PRIVATE",
    val servings: Int = 1,
    val specs: List<RecipeSpec> = emptyList(),
    val nutrition: RecipeNutrition = RecipeNutrition(),
    val mustOrder: Boolean = false,
    val position: Int = 0,
    val sales: Int = 0,
) {
    val allIngredients: List<RecipeIngredient>
        get() = ingredientDetails.ifEmpty { ingredients.map { RecipeIngredient(it) } }
}

data class CartItem(
    val recipeId: String,
    val quantity: Int,
    val id: String = "",
    val titleSnapshot: String = "",
    val specSnapshot: String = "",
    val status: String = "ACTIVE",
)

data class Order(
    val id: String,
    val items: List<CartItem>,
    val createdAt: String,
    val status: String,
    val batchId: String = id,
    val batchNumber: Int = 1,
    val pickupCode: String = id,
    val ownerId: String = "",
    val gatheringId: String = "",
    val ownerDisplayName: String = "",
) {
    val itemCount: Int get() = items.sumOf { it.quantity }
}

data class KitchenCategory(val id: String, val name: String, val position: Int)

data class MealPlanEntry(val date: String, val slot: String, val recipeId: String)

data class FridgeItem(
    val id: String,
    val name: String,
    val amount: String,
    val daysLeft: Int,
    val consumed: Boolean = false,
)

data class MessageItem(
    val id: String,
    val title: String,
    val body: String,
    val time: String,
    val unread: Boolean,
    val kind: String,
)

data class FoodPost(
    val id: String,
    val title: String,
    val author: String,
    val imageRes: Int,
    val likes: Int,
    val tag: String,
)

data class AppUiState(
    val ownerId: String = "legacy-demo",
    val kitchenId: String = "kitchen-family",
    val recipes: List<Recipe> = emptyList(),
    val cart: List<CartItem> = emptyList(),
    val orders: List<Order> = emptyList(),
    val plans: List<MealPlanEntry> = emptyList(),
    val fridge: List<FridgeItem> = emptyList(),
    val messages: List<MessageItem> = emptyList(),
    val posts: List<FoodPost> = emptyList(),
    val selectedDate: String = "2026-12-11",
    val selectedCategory: String = "全部",
    val searchQuery: String = "",
    val themeColor: Long = 0xFFC84C35,
    val snackbarMessage: String? = null,
    val isLoading: Boolean = false,
    val canManageKitchen: Boolean = false,
    val categories: List<KitchenCategory> = emptyList(),
    val pendingSyncCount: Int = 0,
    val failedSyncCount: Int = 0,
    val gatheringId: String = "",
    val activeGatheringTitle: String = "",
    val canManageOrders: Boolean = false,
    val isSourceReadOnly: Boolean = false,
) {
    val cartCount: Int get() = cart.sumOf { it.quantity }
    val visibleRecipes: List<Recipe> get() = recipes.filter { recipe ->
        (selectedCategory == "全部" || recipe.category == selectedCategory) &&
            (searchQuery.isBlank() || recipe.title.contains(searchQuery, ignoreCase = true) ||
                recipe.tags.any { it.contains(searchQuery, ignoreCase = true) })
    }
}
