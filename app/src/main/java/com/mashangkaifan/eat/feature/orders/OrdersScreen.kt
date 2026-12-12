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
import com.mashangkaifan.eat.ui.theme.MutedInk

@Composable
fun OrdersScreen(state: AppUiState, actions: AppActions, onGoHome: () -> Unit) {
    var filter by rememberSaveable { mutableStateOf("全部") }
    LaunchedEffect(state.ownerId, state.kitchenId) { actions.refreshKitchen() }
    val orders = state.orders.filter {
        when (filter) {
            "进行中" -> it.status != "COMPLETED" && it.status != "CANCELLED"
            "已完成" -> it.status == "COMPLETED"
            else -> true
        }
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
                items(orders, key = { it.batchId }) { order ->
                    OrderCard(order, state, actions, onRepeat = {
                        actions.repeatOrder(order.batchId)
                        onGoHome()
                    })
                }
            }
        }
    }
}

@Composable
private fun OrderCard(order: Order, state: AppUiState, actions: AppActions, onRepeat: () -> Unit) {
    val statusLabel = when (order.status) {
        "PENDING" -> "待接单"
        "ACCEPTED" -> "已接单"
        "COMPLETED" -> "已完成"
        "CANCELLED" -> "已取消"
        else -> order.status
    }
    JellyTile(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text("取餐码 ${order.pickupCode} · 第 ${order.batchNumber} 批", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                InfoChip(statusLabel)
            }
            Text(order.createdAt, style = MaterialTheme.typography.bodySmall, color = MutedInk)
            Spacer(Modifier.height(12.dp))
            order.items.forEach { item ->
                val recipe = state.recipes.firstOrNull { it.id == item.recipeId }
                val title = item.titleSnapshot.ifBlank { recipe?.title ?: "已下架菜谱" }
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("$title  × ${item.quantity}", style = MaterialTheme.typography.bodyMedium)
                        if (item.specSnapshot.isNotBlank()) {
                            Text(item.specSnapshot, style = MaterialTheme.typography.bodySmall, color = MutedInk)
                        }
                    }
                    if (item.status == "CANCELLED") InfoChip("已退菜")
                    if (state.canManageKitchen && item.id.isNotBlank()) {
                        TextButton(onClick = { actions.toggleOrderItemCancelled(item.id) }) {
                            Text(if (item.status == "CANCELLED") "恢复" else "退菜")
                        }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text("本批共 ${order.itemCount} 份", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            if (state.canManageKitchen) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (order.status) {
                        "PENDING" -> PillButton("接单", { actions.updateOrderStatus(order.id, "ACCEPTED") })
                        "ACCEPTED" -> PillButton("出餐", { actions.updateOrderStatus(order.id, "COMPLETED") })
                        "COMPLETED" -> OutlinedButton(onClick = { actions.updateOrderStatus(order.id, "ACCEPTED") }) { Text("取消出餐") }
                    }
                    if (order.status != "CANCELLED") {
                        TextButton(onClick = { actions.updateOrderStatus(order.id, "CANCELLED") }) { Text("取消订单") }
                    }
                }
            }
            if (order.status != "CANCELLED") {
                Spacer(Modifier.height(8.dp))
                PillButton("按本批再次点菜", onRepeat)
            }
        }
    }
}
