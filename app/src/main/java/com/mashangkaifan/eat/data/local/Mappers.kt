package com.mashangkaifan.eat.data.local

import com.mashangkaifan.eat.data.CartItem
import com.mashangkaifan.eat.data.FoodPost
import com.mashangkaifan.eat.data.FridgeItem
import com.mashangkaifan.eat.data.MealPlanEntry
import com.mashangkaifan.eat.data.MessageItem
import com.mashangkaifan.eat.data.Order
import com.mashangkaifan.eat.data.Recipe
import com.mashangkaifan.eat.data.RecipeNutrition
import com.mashangkaifan.eat.data.RecipeSpec
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val mapperJson = Json { ignoreUnknownKeys = true }

private fun ingredientText(name: String, amount: String): String = listOf(name, amount).filter { it.isNotBlank() }.joinToString(" ")

fun RecipeWithDetails.toRecipe(): Recipe = recipe.toRecipe(ingredients, steps)

fun RecipeEntity.toRecipe(ingredients: List<IngredientEntity>, steps: List<StepEntity>): Recipe {
    val details = ingredients.sortedBy { it.position }.map { com.mashangkaifan.eat.data.RecipeIngredient(it.body, it.amount) }
    return Recipe(
        id = id,
        title = title,
        description = description,
        category = category,
        imageRes = imageRes,
        minutes = minutes,
        rating = rating,
        difficulty = difficulty,
        tags = mapperJson.decodeFromString(ListSerializer(String.serializer()), tagsJson),
        ingredients = details.map { ingredientText(it.name, it.amount) },
        steps = steps.sortedBy { it.position }.map { it.body },
        ingredientDetails = details,
        coverUrl = coverUrl,
        status = if (status == "正常") "PUBLISHED" else status,
        visibility = visibility,
        servings = servings,
        specs = mapperJson.decodeFromString(ListSerializer(RecipeSpec.serializer()), specsJson),
        nutrition = mapperJson.decodeFromString(RecipeNutrition.serializer(), nutritionJson),
        mustOrder = mustOrder,
        position = position,
        sales = sales,
    )
}

fun Recipe.toEntity(ownerId: String, kitchenId: String): RecipeEntity = RecipeEntity(
    id = id,
    ownerId = ownerId,
    kitchenId = kitchenId,
    title = title,
    description = description,
    category = category,
    imageRes = imageRes,
    minutes = minutes,
    rating = rating,
    difficulty = difficulty,
    tagsJson = mapperJson.encodeToString(ListSerializer(String.serializer()), tags),
    status = status,
    coverUrl = coverUrl,
    visibility = visibility,
    servings = servings,
    specsJson = mapperJson.encodeToString(ListSerializer(RecipeSpec.serializer()), specs),
    nutritionJson = mapperJson.encodeToString(RecipeNutrition.serializer(), nutrition),
    mustOrder = mustOrder,
    position = position,
    sales = sales,
)

fun Recipe.toIngredientEntities(): List<IngredientEntity> = allIngredients.mapIndexed { index, ingredient ->
    IngredientEntity(recipeId = id, body = ingredient.name, amount = ingredient.amount, position = index)
}

fun Recipe.toStepEntities(): List<StepEntity> = steps.mapIndexed { index, body ->
    StepEntity(recipeId = id, body = body, position = index)
}

fun CartItemEntity.toCartItem(): CartItem = CartItem(recipeId, quantity)
fun OrderItemEntity.toCartItem(): CartItem = CartItem(
    recipeId = recipeId,
    quantity = quantity,
    id = serverId,
    titleSnapshot = titleSnapshot,
    specSnapshot = specSnapshot,
    status = status,
)
fun CartItem.toEntity(ownerId: String, kitchenId: String, gatheringId: String = ""): CartItemEntity = CartItemEntity(ownerId, kitchenId, recipeId, quantity, gatheringId)

fun OrderWithItems.toOrder(): Order = Order(
    id = order.orderId,
    batchId = order.id,
    batchNumber = order.batchNumber,
    pickupCode = order.pickupCode,
    items = items.map { it.toCartItem() },
    createdAt = order.createdAt,
    status = order.status,
    ownerId = order.submitterId,
    gatheringId = order.gatheringId,
    ownerDisplayName = order.ownerDisplayName,
)

fun Order.toEntity(ownerId: String, kitchenId: String, clientOpId: String, gatheringId: String = this.gatheringId): OrderEntity = OrderEntity(
    id = batchId,
    orderId = id,
    batchNumber = batchNumber,
    pickupCode = pickupCode,
    ownerId = ownerId,
    kitchenId = kitchenId,
    clientOpId = clientOpId,
    status = status,
    createdAt = createdAt,
    gatheringId = gatheringId,
    submitterId = this.ownerId.ifBlank { ownerId },
    ownerDisplayName = ownerDisplayName,
)

fun Order.toItemEntities(recipes: List<Recipe>): List<OrderItemEntity> = items.map { item ->
    val recipe = recipes.firstOrNull { it.id == item.recipeId }?.title ?: item.recipeId
    OrderItemEntity(
        orderId = batchId,
        recipeId = item.recipeId,
        titleSnapshot = item.titleSnapshot.ifBlank { recipe },
        specSnapshot = item.specSnapshot,
        quantity = item.quantity,
        status = item.status,
        serverId = item.id,
    )
}

fun MealPlanEntryEntity.toMealPlanEntry(): MealPlanEntry = MealPlanEntry(date, slot, recipeId)
fun MealPlanEntry.toEntity(ownerId: String, kitchenId: String): MealPlanEntryEntity = MealPlanEntryEntity(
    ownerId = ownerId,
    kitchenId = kitchenId,
    date = date,
    slot = slot,
    recipeId = recipeId,
)

fun FridgeItemEntity.toFridgeItem(): FridgeItem = FridgeItem(id, name, amount, daysLeft, consumed)
fun FridgeItem.toEntity(ownerId: String, kitchenId: String): FridgeItemEntity = FridgeItemEntity(
    id = id,
    ownerId = ownerId,
    kitchenId = kitchenId,
    name = name,
    amount = amount,
    daysLeft = daysLeft,
    consumed = consumed,
)

fun MessageEntity.toMessageItem(): MessageItem = MessageItem(id, title, body, time, unread, kind)
fun MessageItem.toEntity(ownerId: String, kitchenId: String): MessageEntity = MessageEntity(id, ownerId, kitchenId, title, body, time, unread, kind)

fun FoodPostEntity.toFoodPost(): FoodPost = FoodPost(id, title, author, imageRes, likes, tag)
fun FoodPost.toEntity(ownerId: String, kitchenId: String): FoodPostEntity = FoodPostEntity(id, ownerId, kitchenId, title, author, imageRes, likes, tag)
