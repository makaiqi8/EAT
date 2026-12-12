package com.mashangkaifan.eat.feature.recipe

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.data.AppUiState
import com.mashangkaifan.eat.ui.AppActions
import com.mashangkaifan.eat.ui.components.*
import com.mashangkaifan.eat.ui.theme.MutedInk

@Composable
fun RecipeManagementScreen(state: AppUiState, actions: AppActions, onEdit: (String) -> Unit, onBack: () -> Unit) {
    var selected by remember { mutableStateOf(listOf<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar("菜谱管理", onBack)
        if (!state.canManageKitchen) {
            Text("仅创建者和管理员可管理菜谱", Modifier.padding(20.dp), color = MutedInk)
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text("已选择 ${selected.size} 道", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { actions.bulkRecipes(selected, "PUBLISHED"); selected = emptyList() }, enabled = selected.isNotEmpty()) { Text("批量上架") }
                        OutlinedButton(onClick = { actions.bulkRecipes(selected, "HIDDEN"); selected = emptyList() }, enabled = selected.isNotEmpty()) { Text("批量下架") }
                        TextButton(onClick = { confirmDelete = true }, enabled = selected.isNotEmpty()) { Text("批量删除") }
                    }
                }
                itemsIndexed(state.recipes, key = { _, recipe -> recipe.id }) { index, recipe ->
                    JellyTile(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = recipe.id in selected,
                                    onCheckedChange = { checked -> selected = if (checked) selected + recipe.id else selected - recipe.id },
                                )
                                JellyImage(if (recipe.coverUrl.isBlank()) recipe.imageRes else recipe.coverUrl, recipe.title, Modifier.size(72.dp).clip(RoundedCornerShape(18.dp)), crop = true)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(recipe.title, style = MaterialTheme.typography.titleMedium)
                                    Text("${recipe.category} · 销量 ${recipe.sales} 份", style = MaterialTheme.typography.bodySmall, color = MutedInk)
                                    Text(if (recipe.status == "PUBLISHED") "正常上架" else "下架／隐藏", color = MaterialTheme.colorScheme.primary)
                                    if (recipe.mustOrder) Text("必点菜", style = MaterialTheme.typography.labelMedium)
                                }
                                IconButton(onClick = { onEdit(recipe.id) }) { Icon(Icons.Rounded.Edit, "编辑${recipe.title}") }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { actions.moveRecipe(recipe.id, "UP") }, enabled = index > 0) { Icon(Icons.Rounded.ArrowUpward, "上移${recipe.title}") }
                                IconButton(onClick = { actions.moveRecipe(recipe.id, "DOWN") }, enabled = index < state.recipes.lastIndex) { Icon(Icons.Rounded.ArrowDownward, "下移${recipe.title}") }
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = { actions.bulkRecipes(listOf(recipe.id), if (recipe.status == "PUBLISHED") "HIDDEN" else "PUBLISHED") }) {
                                    Text(if (recipe.status == "PUBLISHED") "下架" else "上架")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除所选菜谱？") },
            text = { Text("将删除 ${selected.size} 道菜谱，历史订单快照会保留。") },
            confirmButton = {
                TextButton(onClick = { actions.bulkRecipes(selected, "DELETE"); selected = emptyList(); confirmDelete = false }) { Text("确认删除") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } },
        )
    }
}
