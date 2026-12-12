package com.mashangkaifan.eat.data.orders

import com.mashangkaifan.eat.R
import com.mashangkaifan.eat.data.CartItem
import com.mashangkaifan.eat.data.Order
import com.mashangkaifan.eat.data.Recipe
import com.mashangkaifan.eat.data.RecipeIngredient
import com.mashangkaifan.eat.data.RecipeNutrition
import com.mashangkaifan.eat.data.RecipeSpec

private fun ApiRecipeIngredient.toDomain(): RecipeIngredient = RecipeIngredient(name, amount)
private fun ApiRecipeSpec.toDomain(): RecipeSpec = RecipeSpec(name, serving, ingredients.map { it.toDomain() })
private fun ApiRecipeNutrition.toDomain(): RecipeNutrition = RecipeNutrition(calories, protein, carbs, fat)
private fun RecipeIngredient.toApi(): ApiRecipeIngredient = ApiRecipeIngredient(name, amount)
private fun RecipeSpec.toApi(): ApiRecipeSpec = ApiRecipeSpec(name, serving, ingredients.map { it.toApi() })
private fun RecipeNutrition.toApi(): ApiRecipeNutrition = ApiRecipeNutrition(calories, protein, carbs, fat)

fun ApiRecipe.toDomainRecipe(): Recipe {
    val details = ingredients.map { it.toDomain() }
    return Recipe(
        id = id,
        title = title,
        description = description.ifBlank { "还没写描述，先记下这道家的味道。" },
        category = category.ifBlank { "未分类" },
        imageRes = R.drawable.recipe_spread,
        minutes = minutes,
        rating = rating,
        difficulty = difficulty,
        tags = tags,
        ingredients = details.map { listOf(it.name, it.amount).filter { part -> part.isNotBlank() }.joinToString(" ") },
        steps = steps,
        ingredientDetails = details,
        coverUrl = coverUrl,
        status = status,
        visibility = visibility,
        servings = servings,
        specs = specs.map { it.toDomain() },
        nutrition = nutrition.toDomain(),
        mustOrder = mustOrder,
        position = position,
        sales = sales,
    )
}

fun Recipe.toApiWrite(): ApiRecipeWrite = ApiRecipeWrite(
    title = title.trim(),
    description = description.trim(),
    category = category.trim().ifBlank { "未分类" },
    status = status,
    visibility = visibility,
    coverUrl = coverUrl.trim(),
    rating = rating,
    tags = tags.map(String::trim).filter(String::isNotEmpty),
    ingredients = allIngredients.map { it.toApi() },
    steps = steps.map(String::trim).filter(String::isNotEmpty),
    specs = specs.map { it.toApi() },
    nutrition = nutrition.toApi(),
    minutes = minutes,
    difficulty = difficulty,
    servings = servings,
    mustOrder = mustOrder,
)

fun ApiOrder.toDomainBatches(): List<Order> = batches.map { batch ->
    Order(
        id = id,
        batchId = batch.id,
        batchNumber = batch.batchNumber,
        pickupCode = pickupCode.toString(),
        items = batch.items.map { item ->
            CartItem(
                id = item.id,
                recipeId = item.recipeId,
                quantity = item.quantity,
                titleSnapshot = item.titleSnapshot,
                specSnapshot = item.specSnapshot,
                status = item.status,
            )
        },
        createdAt = batch.created,
        status = status,
        ownerId = ownerId,
        gatheringId = gatheringId,
        ownerDisplayName = ownerDisplayName,
    )
}
