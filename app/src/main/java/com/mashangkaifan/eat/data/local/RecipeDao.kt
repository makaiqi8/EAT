package com.mashangkaifan.eat.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface RecipeDao {
    @Transaction
    @Query("SELECT * FROM recipes WHERE ownerId = :ownerId AND kitchenId = :kitchenId AND deletedAt IS NULL ORDER BY position, updatedAt DESC")
    fun observeRecipesWithDetails(ownerId: String, kitchenId: String): Flow<List<RecipeWithDetails>>

    @Transaction
    @Query("SELECT * FROM recipes WHERE id = :id AND ownerId = :ownerId AND kitchenId = :kitchenId LIMIT 1")
    suspend fun getRecipeWithDetails(id: String, ownerId: String, kitchenId: String): RecipeWithDetails?

    @Query("SELECT COUNT(*) FROM recipes WHERE ownerId = :ownerId AND kitchenId = :kitchenId")
    suspend fun countRecipes(ownerId: String, kitchenId: String): Int

    @Query("UPDATE recipes SET deletedAt = :timestamp WHERE ownerId = :ownerId AND kitchenId = :kitchenId")
    suspend fun markAllRecipesDeleted(ownerId: String, kitchenId: String, timestamp: Long): Int

    @Query("SELECT COALESCE(MAX(position), 0) + 1 FROM recipes WHERE ownerId = :ownerId AND kitchenId = :kitchenId")
    suspend fun nextRecipePosition(ownerId: String, kitchenId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecipe(recipe: RecipeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIngredients(items: List<IngredientEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSteps(items: List<StepEntity>)

    @Query("DELETE FROM ingredients WHERE recipeId = :recipeId")
    suspend fun deleteIngredients(recipeId: String)

    @Query("DELETE FROM steps WHERE recipeId = :recipeId")
    suspend fun deleteSteps(recipeId: String)

    @Transaction
    suspend fun upsertRecipe(recipe: RecipeEntity, ingredients: List<IngredientEntity>, steps: List<StepEntity>) {
        insertRecipe(recipe)
        deleteIngredients(recipe.id)
        deleteSteps(recipe.id)
        insertIngredients(ingredients)
        insertSteps(steps)
    }
}
