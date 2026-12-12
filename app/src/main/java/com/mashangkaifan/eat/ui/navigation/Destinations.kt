package com.mashangkaifan.eat.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
sealed interface AppDestination : NavKey {
    @Serializable data object Home : AppDestination
    @Serializable data object Orders : AppDestination
    @Serializable data object Discover : AppDestination
    @Serializable data object Contacts : AppDestination
    @Serializable data object Gatherings : AppDestination
    @Serializable data class GatheringDetail(val gatheringId: String) : AppDestination
    @Serializable data object Profile : AppDestination
    @Serializable data class RecipeDetail(val recipeId: String) : AppDestination
    @Serializable data object AddRecipe : AppDestination
    @Serializable data class EditRecipe(val recipeId: String) : AppDestination
    @Serializable data object RecipeManagement : AppDestination
    @Serializable data object Cart : AppDestination
    @Serializable data object Categories : AppDestination
    @Serializable data object MealPlan : AppDestination
    @Serializable data object Fridge : AppDestination
    @Serializable data object ThemeSettings : AppDestination
}
