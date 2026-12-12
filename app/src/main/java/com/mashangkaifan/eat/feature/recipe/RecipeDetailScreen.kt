package com.mashangkaifan.eat.feature.recipe

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.data.AppUiState
import com.mashangkaifan.eat.ui.AppActions
import com.mashangkaifan.eat.ui.components.*
import com.mashangkaifan.eat.ui.theme.*

@Composable
fun RecipeDetailScreen(recipeId: String, state: AppUiState, actions: AppActions, onBack: () -> Unit) {
    val recipe = state.recipes.firstOrNull { it.id == recipeId }
    if (recipe == null) {
        Column { TopBar("菜谱详情", onBack); ErrorState("这道菜不存在或已删除", onBack) }
        return
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item { TopBar("菜谱详情", onBack) }
            item {
                Box {
                    JellyImage(recipe.imageRes, recipe.title, Modifier.fillMaxWidth().height(246.dp).clip(RoundedCornerShape(28.dp)), crop = true)
                    Surface(Modifier.align(Alignment.TopEnd).padding(14.dp), shape = CircleShape, color = Color.White.copy(alpha = .9f)) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Star, null, tint = Honey, modifier = Modifier.size(18.dp))
                            Text(" ${recipe.rating}", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            item {
                Column {
                    Text(recipe.title, style = MaterialTheme.typography.headlineLarge)
                    Spacer(Modifier.height(5.dp))
                    Text(recipe.description, style = MaterialTheme.typography.bodyLarge, color = MutedInk)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InfoChip("${recipe.minutes} 分钟", Icons.Rounded.AccessTime)
                        InfoChip(recipe.difficulty)
                        InfoChip(recipe.category)
                    }
                }
            }
            item {
                JellyTile(Modifier.fillMaxWidth(), colors = listOf(HoneyLight, Color.White)) {
                    Column(Modifier.padding(18.dp)) {
                        Text("需要食材", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        recipe.ingredients.forEach { ingredient ->
                            Row(Modifier.padding(vertical = 5.dp)) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = Success, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(9.dp))
                                Text(ingredient, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            item {
                Column {
                    Text("开始下厨", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(10.dp))
                    recipe.steps.forEachIndexed { index, step ->
                        Row(Modifier.padding(vertical = 9.dp), verticalAlignment = Alignment.Top) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                                Text("${index + 1}", Modifier.padding(horizontal = 11.dp, vertical = 6.dp), color = Color.White, style = MaterialTheme.typography.labelLarge)
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(step, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
        Surface(Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth(), shape = RoundedCornerShape(26.dp), shadowElevation = 18.dp) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text("${recipe.minutes} 分钟 · ${recipe.difficulty}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                    Text("加入菜篮，与家人共享", style = MaterialTheme.typography.bodySmall, color = MutedInk)
                }
                PillButton("加入菜篮", { actions.addToCart(recipe.id) }, icon = Icons.Rounded.ShoppingCart)
            }
        }
    }
}
