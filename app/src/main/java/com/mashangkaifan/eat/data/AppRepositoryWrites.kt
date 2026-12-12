package com.mashangkaifan.eat.data

import com.mashangkaifan.eat.R
import com.mashangkaifan.eat.data.local.CartItemEntity
import com.mashangkaifan.eat.data.local.toEntity
import com.mashangkaifan.eat.data.local.toIngredientEntities
import com.mashangkaifan.eat.data.local.toStepEntities
import com.mashangkaifan.eat.data.orders.ApiRecipeWrite
import com.mashangkaifan.eat.data.orders.toDomainRecipe
import java.util.UUID

suspend fun AppRepository.addToCart(recipeId: String) {
    val scope = currentScope()
    database.recipeDao().getRecipeWithDetails(recipeId, scope.ownerId, scope.kitchenId) ?: return
    val existing = database.orderDao().getCartItem(scope.ownerId, scope.kitchenId, recipeId)
    database.orderDao().upsertCartItem(
        CartItemEntity(
            ownerId = scope.ownerId,
            kitchenId = scope.kitchenId,
            recipeId = recipeId,
            quantity = (existing?.quantity ?: 0) + 1,
        ),
    )
    showMessage("已加入菜篮")
}

suspend fun AppRepository.updateCart(recipeId: String, delta: Int) {
    val scope = currentScope()
    val existing = database.orderDao().getCartItem(scope.ownerId, scope.kitchenId, recipeId)
    if (existing == null) {
        if (delta > 0) addToCart(recipeId)
        return
    }
    val quantity = existing.quantity + delta
    if (quantity <= 0) {
        database.orderDao().deleteCartItem(scope.ownerId, scope.kitchenId, recipeId)
    } else {
        database.orderDao().upsertCartItem(existing.copy(quantity = quantity))
    }
}

suspend fun AppRepository.removeCartItem(recipeId: String) {
    val scope = currentScope()
    database.orderDao().deleteCartItem(scope.ownerId, scope.kitchenId, recipeId)
}

suspend fun AppRepository.clearCart() {
    val scope = currentScope()
    database.orderDao().clearCart(scope.ownerId, scope.kitchenId)
}

suspend fun AppRepository.addMeal(date: String, slot: String, recipeId: String) {
    val scope = currentScope()
    database.recipeDao().getRecipeWithDetails(recipeId, scope.ownerId, scope.kitchenId) ?: return
    database.mealPlanDao().upsertPlan(MealPlanEntry(date, slot, recipeId).toEntity(scope.ownerId, scope.kitchenId))
    showMessage("已加入$slot")
}

suspend fun AppRepository.removeMeal(date: String, slot: String) {
    val scope = currentScope()
    database.mealPlanDao().deletePlan(scope.ownerId, scope.kitchenId, date, slot)
}

suspend fun AppRepository.addRecipe(
    name: String,
    description: String,
    category: String,
    minutes: Int,
    difficulty: String,
    ingredients: List<String> = listOf("食材待补充"),
    steps: List<String> = listOf("步骤待补充"),
): String? {
    if (name.isBlank()) {
        showMessage("请填写菜谱名称")
        return null
    }
    val scope = currentScope()
    if (kitchenApi != null && scope.ownerId != LegacyDemoScope.ownerId) {
        val session = sessionStore.current() ?: return null
        val remote = kitchenApi.createRecipe(
            session.token,
            scope.kitchenId,
            ApiRecipeWrite(
                title = name.trim(),
                description = description.trim(),
                category = category.trim().ifBlank { "未分类" },
            ),
        )
        val recipe = remote.toDomainRecipe()
        database.recipeDao().upsertRecipe(
            recipe = recipe.toEntity(scope.ownerId, scope.kitchenId),
            ingredients = emptyList(),
            steps = emptyList(),
        )
        showMessage("菜谱已保存到厨房")
        return remote.id
    }
    val id = "local-${UUID.randomUUID()}"
    val recipe = Recipe(
        id = id,
        title = name.trim(),
        description = description.trim().ifBlank { "还没写描述，先记下这道家的味道。" },
        category = category,
        imageRes = R.drawable.recipe_spread,
        minutes = minutes.coerceIn(1, 480),
        rating = 5.0,
        difficulty = difficulty,
        tags = listOf("我的菜谱"),
        ingredients = ingredients.ifEmpty { listOf("食材待补充") },
        steps = steps.ifEmpty { listOf("步骤待补充") },
    )
    database.recipeDao().upsertRecipe(
        recipe = recipe.toEntity(scope.ownerId, scope.kitchenId),
        ingredients = recipe.toIngredientEntities(),
        steps = recipe.toStepEntities(),
    )
    showMessage("菜谱已保存")
    return id
}

suspend fun AppRepository.addFridgeItem(name: String, amount: String): Boolean {
    if (name.isBlank()) {
        showMessage("请填写食材名称")
        return false
    }
    val scope = currentScope()
    database.fridgeDao().upsertItem(
        FridgeItem(
            id = "food-${UUID.randomUUID()}",
            name = name.trim(),
            amount = amount.trim().ifBlank { "适量" },
            daysLeft = 7,
        ).toEntity(scope.ownerId, scope.kitchenId),
    )
    showMessage("食材已放入冰箱")
    return true
}

suspend fun AppRepository.toggleFridgeConsumed(id: String) {
    val scope = currentScope()
    val item = database.fridgeDao().getItem(id, scope.ownerId, scope.kitchenId) ?: return
    database.fridgeDao().upsertItem(item.copy(consumed = !item.consumed, updatedAt = System.currentTimeMillis()))
}

suspend fun AppRepository.markMessageRead(id: String) {
    val scope = currentScope()
    database.messageDao().markRead(id, scope.ownerId, scope.kitchenId)
}

suspend fun AppRepository.markAllMessagesRead() {
    val scope = currentScope()
    database.messageDao().markAllRead(scope.ownerId, scope.kitchenId)
}

suspend fun AppRepository.setThemeColor(color: Long) = preferences.setThemeColor(color)

suspend fun AppRepository.setCurrentKitchenId(id: String) {
    val session = sessionStore.current() ?: return
    if (id == session.defaultKitchenId) preferences.setCurrentKitchenId(id)
}
