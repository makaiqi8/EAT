package com.mashangkaifan.eat.feature.categories

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.data.AppUiState
import com.mashangkaifan.eat.data.KitchenCategory
import com.mashangkaifan.eat.ui.AppActions
import com.mashangkaifan.eat.ui.components.*
import com.mashangkaifan.eat.ui.theme.MutedInk

@Composable
fun CategoryScreen(state: AppUiState, actions: AppActions, onBack: () -> Unit) {
    var newName by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<KitchenCategory?>(null) }
    var editingName by remember { mutableStateOf("") }
    LaunchedEffect(state.ownerId, state.kitchenId) { actions.refreshKitchen() }

    Column(Modifier.fillMaxSize()) {
        TopBar("分类管理", onBack)
        if (!state.canManageKitchen) {
            Text("仅创建者和管理员可编辑分类", Modifier.padding(20.dp), color = MutedInk)
        }
        if (state.canManageKitchen) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it; showError = false },
                    modifier = Modifier.weight(1f),
                    label = { Text("新分类名称") },
                    supportingText = { if (showError) Text("请输入 1～24 字分类名称") },
                    isError = showError,
                    singleLine = true,
                )
                Spacer(Modifier.width(8.dp))
                PillButton("新建", {
                    if (newName.trim().isEmpty() || newName.trim().length > 24) {
                        showError = true
                    } else {
                        actions.createCategory(newName.trim())
                        newName = ""
                    }
                }, icon = Icons.Rounded.Add)
            }
        }
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.categories.isEmpty()) {
                item { EmptyState("还没有分类", "创建者或管理员可以先新建一个分类。") }
            } else {
                items(state.categories, key = { it.id }) { category ->
                    JellyTile(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${category.position}. ${category.name}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            if (state.canManageKitchen) {
                                IconButton(onClick = { editing = category; editingName = category.name }) { Icon(Icons.Rounded.Edit, "重命名${category.name}") }
                                IconButton(onClick = { actions.moveCategory(category.id, "UP") }, enabled = category.position > 1) { Icon(Icons.Rounded.ArrowUpward, "上移${category.name}") }
                                IconButton(onClick = { actions.moveCategory(category.id, "DOWN") }, enabled = category.position < state.categories.size) { Icon(Icons.Rounded.ArrowDownward, "下移${category.name}") }
                                IconButton(onClick = { actions.deleteCategory(category.id) }) { Icon(Icons.Rounded.Delete, "删除${category.name}") }
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { category ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("重命名分类") },
            text = {
                OutlinedTextField(
                    value = editingName,
                    onValueChange = { editingName = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("分类名称") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (editingName.trim().isNotEmpty() && editingName.trim().length <= 24) {
                        actions.renameCategory(category.id, editingName.trim())
                        editing = null
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("取消") } },
        )
    }
}
