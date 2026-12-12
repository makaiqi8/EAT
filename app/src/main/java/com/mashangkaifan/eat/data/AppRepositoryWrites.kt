package com.mashangkaifan.eat.data

import com.mashangkaifan.eat.R
import com.mashangkaifan.eat.data.local.CartItemEntity
import com.mashangkaifan.eat.data.local.toEntity
import kotlinx.coroutines.flow.first

suspend fun AppRepository.addToCart(recipeId: String) {
    val scope = currentScope()
    database.recipeDao().getRecipeWithDetails(recipeId, scope.ownerId, scope.kitchenId) ?: return
    val existing = database.orderDao().getCartItem(scope.ownerId, scope.kitchenId, recipeId)
    database.orderDao().upsertCartItem(CartItemEntity(
        ownerId = scope.ownerId,
        kitchenId = scope.kitchenId,
        recipeId = recipeId,
        quantity = (existing?.quantity ?: 0) + 1,
    ))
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
        if (isRequiredForMember(recipeId)) {
            showMessage("必点菜不能移除，创建者或管理员可调整")
            return
        }
        database.orderDao().deleteCartItem(scope.ownerId, scope.kitchenId, recipeId)
    } else {
        database.orderDao().upsertCartItem(existing.copy(quantity = quantity))
    }
}

suspend fun AppRepository.removeCartItem(recipeId: String) {
    if (isRequiredForMember(recipeId)) {
        showMessage("必点菜不能移除，创建者或管理员可调整")
        return
    }
    val scope = currentScope()
    database.orderDao().deleteCartItem(scope.ownerId, scope.kitchenId, recipeId)
}

suspend fun AppRepository.clearCart() {
    val scope = currentScope()
    val required = requiredRecipeIdsForMember()
    database.orderDao().observeCart(scope.ownerId, scope.kitchenId).first().forEach { item ->
        if (item.recipeId !in required) database.orderDao().deleteCartItem(scope.ownerId, scope.kitchenId, item.recipeId)
    }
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
    return saveRecipe(null, Recipe(
        id = "",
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
    ))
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

suspend fun AppRepository.addFridgeItem(name: String, amount: String): Boolean {
    if (name.isBlank()) {
        showMessage("请填写食材名称")
        return false
    }
    val scope = currentScope()
    database.fridgeDao().upsertItem(FridgeItem(
        id = "food-${java.util.UUID.randomUUID()}",
        name = name.trim(),
        amount = amount.trim().ifBlank { "适量" },
        daysLeft = 7,
    ).toEntity(scope.ownerId, scope.kitchenId))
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
