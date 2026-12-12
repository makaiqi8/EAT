package com.mashangkaifan.eat.data.orders

import com.mashangkaifan.eat.R
import com.mashangkaifan.eat.data.CartItem
import com.mashangkaifan.eat.data.Order
import com.mashangkaifan.eat.data.Recipe

fun ApiRecipe.toDomainRecipe(): Recipe = Recipe(
    id = id,
    title = title,
    description = description.ifBlank { "还没写描述，先记下这道家的味道。" },
    category = category.ifBlank { "未分类" },
    imageRes = R.drawable.recipe_spread,
    minutes = 30,
    rating = 5.0,
    difficulty = "家常",
    tags = listOf("厨房菜谱"),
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
    )
}
