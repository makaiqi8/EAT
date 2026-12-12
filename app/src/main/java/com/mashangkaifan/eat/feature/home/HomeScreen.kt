package com.mashangkaifan.eat.feature.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.R
import com.mashangkaifan.eat.data.AppUiState
import com.mashangkaifan.eat.ui.AppActions
import com.mashangkaifan.eat.ui.components.*
import com.mashangkaifan.eat.ui.theme.MutedInk

@Composable
fun HomeScreen(
    state: AppUiState,
    actions: AppActions,
    onRecipe: (String) -> Unit,
    onAddRecipe: () -> Unit,
    onPlan: () -> Unit,
    onFridge: () -> Unit,
    onCart: () -> Unit,
    onRandom: () -> Unit,
    onCategories: () -> Unit,
    onManageRecipes: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        LaunchedEffect(state.ownerId, state.kitchenId, state.gatheringId) { actions.refreshCurrentSource() }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("home-list"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { HomeHeader(onAddRecipe, onCategories, onManageRecipes, state.canManageKitchen && state.gatheringId.isBlank()) }
            item { HomeGreeting() }
            item { HomeHero(onRandom, onPlan, onFridge) }
            item {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = actions::setSearch,
                    modifier = Modifier.fillMaxWidth().testTag("recipe-search"),
                    placeholder = { Text("搜索菜谱、口味或标签") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Color.White.copy(alpha = .88f),
                        focusedContainerColor = Color.White,
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                    ),
                )
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf("全部") + state.categories.map { it.name } + listOf("热菜", "凉菜", "主食", "汤")).distinct().forEach { category ->
                        FilterChip(
                            selected = state.selectedCategory == category,
                            onClick = { actions.setCategory(category) },
                            label = { Text(category) },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = Color.White, containerColor = Color.White.copy(alpha = .8f)),
                        )
                    }
                }
            }
            item { SectionHeader("今天吃点好的", if (state.canManageKitchen && state.gatheringId.isBlank()) "添加菜谱" else null, onAddRecipe) }
            if (state.visibleRecipes.isEmpty()) {
                item { EmptyState("没有找到这道菜", "换个关键词或分类试试，也可以创建自己的菜谱。", actionText = "清空搜索", onAction = { actions.setSearch(""); actions.setCategory("全部") }) }
            } else {
                items(state.visibleRecipes, key = { it.id }) { recipe ->
                    val quantity = state.cart.firstOrNull { it.recipeId == recipe.id }?.quantity ?: 0
                    RecipeCard(recipe, quantity, onQuantityChange = { delta ->
                        if (quantity == 0 && delta > 0) actions.addToCart(recipe.id) else actions.updateCart(recipe.id, delta)
                    }, onClick = { onRecipe(recipe.id) }, actionsEnabled=!state.isSourceReadOnly)
                }
            }
        }
        if (state.cartCount > 0) BasketBar(state, onCart)
    }
}

@Composable
private fun BasketBar(state: AppUiState, onCart: () -> Unit) {
    Surface(
        modifier = Modifier.padding(16.dp).fillMaxWidth().height(96.dp).testTag("basket-bar"),
        shape = RoundedCornerShape(26.dp), color = Color.White, shadowElevation = 20.dp,
    ) {
        Row(Modifier.fillMaxSize().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            JellyImage(R.drawable.jelly_basket, "菜篮", Modifier.size(58.dp))
            Column(Modifier.weight(1f)) {
                Text("菜篮里有 ${state.cartCount} 份菜", style = MaterialTheme.typography.titleMedium)
                Text("共 ${state.cartCount} 份", style = MaterialTheme.typography.bodySmall, color = MutedInk)
            }
            PillButton("去下单", onCart, icon = Icons.Rounded.ShoppingCart)
        }
    }
}
