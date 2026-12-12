package com.mashangkaifan.eat.feature.orders

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.data.AppUiState
import com.mashangkaifan.eat.data.Order
import com.mashangkaifan.eat.ui.AppActions
import com.mashangkaifan.eat.ui.components.*

@Composable
fun OrdersScreen(state: AppUiState, actions: AppActions, onGoHome: () -> Unit) {
    var filter by rememberSaveable { mutableStateOf("全部") }
    val orders = state.orders.filter {
        filter == "全部" || (filter == "进行中" && it.status != "已完成") || (filter == "已完成" && it.status == "已完成")
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("厨房订单")
        TabRow(selectedTabIndex = listOf("全部", "进行中", "已完成").indexOf(filter), containerColor = androidx.compose.ui.graphics.Color.Transparent) {
            listOf("全部", "进行中", "已完成").forEach { label ->
                Tab(selected = filter == label, onClick = { filter = label }, text = { Text(label) })
            }
        }
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (orders.isEmpty()) {
                item { EmptyState("还没有这类订单", "去菜谱里挑几道喜欢的菜，厨房马上准备。", actionText = "去选菜", onAction = onGoHome) }
            } else {
                items(orders, key = { it.id }) { order ->
                    OrderCard(order, state, onRepeat = {
                        actions.repeatOrder(order.id)
                        onGoHome()
                    })
                }
            }
        }
    }
}

@Composable
private fun OrderCard(order: Order, state: AppUiState, onRepeat: () -> Unit) {
    JellyTile(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text(order.id, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                InfoChip(order.status)
            }
            Text(order.createdAt, style = MaterialTheme.typography.bodySmall, color = com.mashangkaifan.eat.ui.theme.MutedInk)
            Spacer(Modifier.height(12.dp))
            order.items.forEach { item ->
                val recipe = state.recipes.firstOrNull { it.id == item.recipeId }
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text("${recipe?.title ?: "已下架菜谱"}  × ${item.quantity}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text("共 ${item.quantity} 份", style = MaterialTheme.typography.bodyMedium)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("共 ${order.itemCount} 份", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                PillButton("再次点菜", onRepeat)
            }
        }
    }
}
