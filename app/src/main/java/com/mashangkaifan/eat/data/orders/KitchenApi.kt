package com.mashangkaifan.eat.data.orders

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

@Serializable
data class ApiRecipeIngredient(val name: String, val amount: String = "")

@Serializable
data class ApiRecipeSpec(
    val name: String,
    val serving: String = "",
    val ingredients: List<ApiRecipeIngredient> = emptyList(),
)

@Serializable
data class ApiRecipeNutrition(
    val calories: Double = 0.0,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
)

@Serializable
data class ApiRecipe(
    val id: String,
    val title: String,
    val description: String = "",
    val category: String = "未分类",
    val status: String = "PUBLISHED",
    val visibility: String = "PRIVATE",
    val coverUrl: String = "",
    val rating: Double = 5.0,
    val tags: List<String> = emptyList(),
    val ingredients: List<ApiRecipeIngredient> = emptyList(),
    val steps: List<String> = emptyList(),
    val specs: List<ApiRecipeSpec> = emptyList(),
    val nutrition: ApiRecipeNutrition = ApiRecipeNutrition(),
    val minutes: Int = 30,
    val difficulty: String = "家常",
    val servings: Int = 1,
    val position: Int = 0,
    val mustOrder: Boolean = false,
    val sales: Int = 0,
)

@Serializable
data class ApiRecipeWrite(
    val title: String,
    val description: String,
    val category: String,
    val status: String = "PUBLISHED",
    val visibility: String = "PRIVATE",
    val coverUrl: String = "",
    val rating: Double = 5.0,
    val tags: List<String> = emptyList(),
    val ingredients: List<ApiRecipeIngredient> = emptyList(),
    val steps: List<String> = emptyList(),
    val specs: List<ApiRecipeSpec> = emptyList(),
    val nutrition: ApiRecipeNutrition = ApiRecipeNutrition(),
    val minutes: Int = 30,
    val difficulty: String = "家常",
    val servings: Int = 1,
    val mustOrder: Boolean = false,
)

@Serializable
data class ApiRecipeList(val items: List<ApiRecipe>)

@Serializable
data class ApiCategory(val id: String, val name: String, val position: Int)

@Serializable
data class ApiCategoryList(val items: List<ApiCategory>)

@Serializable
data class ApiCategoryWrite(val name: String)

@Serializable
data class ApiCategoryDirection(val direction: String)

@Serializable
data class ApiRecipeBulkWrite(val recipeIds: List<String>, val status: String)

@Serializable
data class ApiMember(val id: String, val userId: String, val role: String)

@Serializable
data class ApiMemberList(val items: List<ApiMember>)

@Serializable
data class ApiOrderItem(
    val id: String,
    val recipeId: String,
    val titleSnapshot: String,
    val specSnapshot: String = "",
    val quantity: Int,
    val status: String = "ACTIVE",
)

@Serializable
data class ApiBatch(
    val id: String,
    val batchNumber: Int,
    val clientOpId: String,
    val created: String,
    val items: List<ApiOrderItem>,
)

@Serializable
data class ApiOrder(
    val id: String,
    val kitchenId: String,
    val ownerId: String,
    val pickupCode: Int,
    val status: String,
    val created: String,
    val batches: List<ApiBatch>,
    val gatheringId: String = "",
    val ownerDisplayName: String = "",
)

@Serializable
data class ApiOrderList(val items: List<ApiOrder>)

@Serializable
data class ApiBatchItemWrite(
    val recipeId: String,
    val quantity: Int,
    val specSnapshot: String = "",
)

@Serializable
data class ApiBatchWrite(val clientOpId: String, val items: List<ApiBatchItemWrite>)

@Serializable
data class ApiStatusWrite(val status: String)

@Serializable
data class ApiCancellationWrite(val cancelled: Boolean)

@Serializable
data class ApiQuantityWrite(val quantity: Int)

@Serializable
data class ApiOrderBulkWrite(val orderIds: List<String>, val status: String)

interface KitchenApi {
    @GET("api/eat/kitchens/{kitchenId}/recipes")
    suspend fun recipes(@Header("Authorization") token: String, @Path("kitchenId") kitchenId: String): ApiRecipeList

    @POST("api/eat/kitchens/{kitchenId}/recipes")
    suspend fun createRecipe(@Header("Authorization") token: String, @Path("kitchenId") kitchenId: String, @Body request: ApiRecipeWrite): ApiRecipe

    @PATCH("api/eat/recipes/{recipeId}")
    suspend fun updateRecipe(@Header("Authorization") token: String, @Path("recipeId") recipeId: String, @Body request: ApiRecipeWrite): ApiRecipe

    @DELETE("api/eat/recipes/{recipeId}")
    suspend fun deleteRecipe(@Header("Authorization") token: String, @Path("recipeId") recipeId: String)

    @POST("api/eat/recipes/{recipeId}/sort")
    suspend fun moveRecipe(@Header("Authorization") token: String, @Path("recipeId") recipeId: String, @Body request: ApiCategoryDirection): ApiRecipe

    @POST("api/eat/kitchens/{kitchenId}/recipes/bulk")
    suspend fun bulkRecipes(@Header("Authorization") token: String, @Path("kitchenId") kitchenId: String, @Body request: ApiRecipeBulkWrite): ApiRecipeList

    @GET("api/eat/kitchens/{kitchenId}/categories")
    suspend fun categories(@Header("Authorization") token: String, @Path("kitchenId") kitchenId: String): ApiCategoryList

    @POST("api/eat/kitchens/{kitchenId}/categories")
    suspend fun createCategory(@Header("Authorization") token: String, @Path("kitchenId") kitchenId: String, @Body request: ApiCategoryWrite): ApiCategory

    @PATCH("api/eat/categories/{categoryId}")
    suspend fun moveCategory(@Header("Authorization") token: String, @Path("categoryId") categoryId: String, @Body request: ApiCategoryDirection): ApiCategory

    @PATCH("api/eat/categories/{categoryId}")
    suspend fun renameCategory(@Header("Authorization") token: String, @Path("categoryId") categoryId: String, @Body request: ApiCategoryWrite): ApiCategory

    @DELETE("api/eat/categories/{categoryId}")
    suspend fun deleteCategory(@Header("Authorization") token: String, @Path("categoryId") categoryId: String)

    @GET("api/eat/kitchens/{kitchenId}/members")
    suspend fun members(@Header("Authorization") token: String, @Path("kitchenId") kitchenId: String): ApiMemberList

    @GET("api/eat/kitchens/{kitchenId}/orders")
    suspend fun orders(@Header("Authorization") token: String, @Path("kitchenId") kitchenId: String): ApiOrderList

    @POST("api/eat/kitchens/{kitchenId}/order-batches")
    suspend fun submitBatch(@Header("Authorization") token: String, @Path("kitchenId") kitchenId: String, @Body request: ApiBatchWrite): ApiOrder

    @GET("api/eat/gatherings/{gatheringId}/recipes")
    suspend fun gatheringRecipes(@Header("Authorization") token: String, @Path("gatheringId") gatheringId: String): ApiRecipeList
    @GET("api/eat/gatherings/{gatheringId}/orders")
    suspend fun gatheringOrders(@Header("Authorization") token: String, @Path("gatheringId") gatheringId: String): ApiOrderList
    @POST("api/eat/gatherings/{gatheringId}/order-batches")
    suspend fun submitGatheringBatch(@Header("Authorization") token: String, @Path("gatheringId") gatheringId: String, @Body request: ApiBatchWrite): ApiOrder
    @POST("api/eat/gatherings/{gatheringId}/orders/bulk")
    suspend fun bulkGatheringOrders(@Header("Authorization") token: String, @Path("gatheringId") gatheringId: String, @Body request: ApiOrderBulkWrite): ApiOrderList

    @POST("api/eat/orders/{orderId}/status")
    suspend fun updateOrderStatus(@Header("Authorization") token: String, @Path("orderId") orderId: String, @Body request: ApiStatusWrite): ApiOrder

    @POST("api/eat/kitchens/{kitchenId}/orders/bulk")
    suspend fun bulkUpdateOrders(@Header("Authorization") token: String, @Path("kitchenId") kitchenId: String, @Body request: ApiOrderBulkWrite): ApiOrderList

    @POST("api/eat/order-items/{itemId}/cancellation")
    suspend fun cancelItem(@Header("Authorization") token: String, @Path("itemId") itemId: String, @Body request: ApiCancellationWrite): ApiOrder

    @PATCH("api/eat/order-items/{itemId}")
    suspend fun updateOrderItemQuantity(@Header("Authorization") token: String, @Path("itemId") itemId: String, @Body request: ApiQuantityWrite): ApiOrder

    @DELETE("api/eat/order-items/{itemId}")
    suspend fun deleteOrderItem(@Header("Authorization") token: String, @Path("itemId") itemId: String): ApiOrder
}
