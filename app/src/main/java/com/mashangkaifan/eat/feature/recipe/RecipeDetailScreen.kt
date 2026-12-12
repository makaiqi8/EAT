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
fun RecipeDetailScreen(recipeId: String, state: AppUiState, actions: AppActions, onBack: () -> Unit, onEdit: () -> Unit = {}) {
    val recipe = state.recipes.firstOrNull { it.id == recipeId }
    if (recipe == null) {
        Column { TopBar("菜谱详情", onBack); ErrorState("这道菜不存在或已删除", onBack) }
        return
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                TopBar("菜谱详情", onBack, actions = {
                    if (state.canManageKitchen) IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, "编辑菜谱") }
                })
            }
            item {
                Box {
                    JellyImage(if (recipe.coverUrl.isBlank()) recipe.imageRes else recipe.coverUrl, recipe.title, Modifier.fillMaxWidth().height(246.dp).clip(RoundedCornerShape(28.dp)), crop = true)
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
                        InfoChip("${recipe.servings} 人份")
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("分类：${recipe.category}　公开范围：${when (recipe.visibility) { "KITCHEN" -> "仅厨房"; "GATHERING" -> "仅聚会"; else -> "仅自己" }}", color = MutedInk)
                    Text("状态：${if (recipe.status == "PUBLISHED") "正常上架" else "下架／隐藏"}　已完成订单销量：${recipe.sales} 份", color = MutedInk)
                    if (recipe.mustOrder) Text("必点菜：普通成员不可移除", color = MaterialTheme.colorScheme.primary)
                    if (recipe.tags.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("标签：${recipe.tags.joinToString("、")}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item {
                JellyTile(Modifier.fillMaxWidth(), colors = listOf(HoneyLight, Color.White)) {
                    Column(Modifier.padding(18.dp)) {
                        Text("需要食材", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        recipe.allIngredients.forEach { ingredient ->
                            Row(Modifier.padding(vertical = 5.dp)) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = Success, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(9.dp))
                                Text(ingredient.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                Text(ingredient.amount, style = MaterialTheme.typography.bodyMedium, color = MutedInk)
                            }
                        }
                    }
                }
            }
            if (recipe.specs.isNotEmpty()) {
                item {
                    JellyTile(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp)) {
                            Text("多规格", style = MaterialTheme.typography.titleLarge)
                            recipe.specs.forEach { spec ->
                                Spacer(Modifier.height(10.dp))
                                Text("${spec.name}　${spec.serving}", style = MaterialTheme.typography.titleMedium)
                                spec.ingredients.forEach { ingredient ->
                                    Text("${ingredient.name} ${ingredient.amount}", color = MutedInk)
                                }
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
            item {
                JellyTile(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Text("营养成分（每份参考）", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        Text("能量 ${recipe.nutrition.calories} kcal")
                        Text("蛋白质 ${recipe.nutrition.protein} g　碳水 ${recipe.nutrition.carbs} g　脂肪 ${recipe.nutrition.fat} g", color = MutedInk)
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
                PillButton("加入菜篮", { actions.addToCart(recipe.id) }, icon = Icons.Rounded.ShoppingCart, enabled = recipe.status == "PUBLISHED")
            }
        }
    }
}
