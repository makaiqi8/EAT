package com.mashangkaifan.eat.feature.orders

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Remove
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
    var sortByUser by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(listOf<String>()) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    LaunchedEffect(state.ownerId, state.kitchenId, state.gatheringId) { actions.refreshCurrentSource() }
    val orders = state.orders.filter {
        when (filter) {
            "进行中" -> it.status != "COMPLETED" && it.status != "CANCELLED"
            "已完成" -> it.status == "COMPLETED"
            "我下单的" -> it.ownerId == state.ownerId
            else -> true
        }
    }.sortedWith(if (sortByUser) compareBy<Order> { it.ownerId }.thenBy { it.batchNumber } else compareByDescending { it.createdAt })
    val orderIds = state.orders.map { it.id }.distinct()
    Column(Modifier.fillMaxSize()) {
        TopBar(if (state.gatheringId.isBlank()) "厨房订单" else "聚会订单")
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("全部", "进行中", "已完成", "我下单的").forEach { label ->
                FilterChip(selected = filter == label, onClick = { filter = label }, label = { Text(label) })
            }
            FilterChip(selected = sortByUser, onClick = { sortByUser = !sortByUser }, label = { Text(if (sortByUser) "按用户" else "按时间") })
        }
        if (state.canManageOrders && !state.isSourceReadOnly && orderIds.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("批量管理（已选 ${selected.size} 单）", Modifier.weight(1f))
                    TextButton(onClick = { selected = if (selected.size == orderIds.size) emptyList() else orderIds }) {
                        Text(if (selected.size == orderIds.size) "取消全选" else "全选")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { actions.bulkUpdateOrders(selected, "COMPLETED"); selected = emptyList() }, enabled = selected.isNotEmpty()) { Text("完成") }
                    OutlinedButton(onClick = { actions.bulkUpdateOrders(selected, "CANCELLED"); selected = emptyList() }, enabled = selected.isNotEmpty()) { Text("取消") }
                    OutlinedButton(onClick = { actions.bulkUpdateOrders(selected, "ACCEPTED"); selected = emptyList() }, enabled = selected.isNotEmpty()) { Text("取消出餐") }
                    TextButton(onClick = { confirmBulkDelete = true }, enabled = selected.isNotEmpty()) { Text("删除") }
                }
            }
        }
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (orders.isEmpty()) {
                item { EmptyState("还没有这类订单", "去菜谱里挑几道喜欢的菜，厨房马上准备。", actionText = "去选菜", onAction = onGoHome) }
            } else {
                items(orders, key = { it.batchId }) { order ->
                    OrderCard(
                        order = order,
                        state = state,
                        actions = actions,
                        selected = order.id in selected,
                        onSelected = { checked -> selected = if (checked) selected + order.id else selected - order.id },
                        onRepeat = { actions.repeatOrder(order.batchId); onGoHome() },
                    )
                }
            }
        }
    }
    if (confirmBulkDelete) {
        AlertDialog(
            onDismissRequest = { confirmBulkDelete = false },
            title = { Text("删除所选订单？") },
            text = { Text("所选订单将进入回收站，历史明细快照不会被改写。") },
            confirmButton = { TextButton(onClick = { actions.bulkUpdateOrders(selected, "DELETE"); selected = emptyList(); confirmBulkDelete = false }) { Text("确认删除") } },
            dismissButton = { TextButton(onClick = { confirmBulkDelete = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun OrderCard(
    order: Order,
    state: AppUiState,
    actions: AppActions,
    selected: Boolean,
    onSelected: (Boolean) -> Unit,
    onRepeat: () -> Unit,
) {
    var deleteItemId by remember { mutableStateOf<String?>(null) }
    val statusLabel = when (order.status) {
        "PENDING" -> "待接单"
        "ACCEPTED" -> "已接单"
        "COMPLETED" -> "已完成"
        "CANCELLED" -> "已取消"
        else -> order.status
    }
    JellyTile(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                if (state.canManageOrders && !state.isSourceReadOnly) Checkbox(checked = selected, onCheckedChange = onSelected)
                Column(Modifier.weight(1f)) {
                    Text("取餐码 ${order.pickupCode} · 第 ${order.batchNumber} 批", style = MaterialTheme.typography.titleMedium)
                    if (order.ownerId.isNotBlank()) Text("下单人：${order.ownerDisplayName.ifBlank { order.ownerId }}", style = MaterialTheme.typography.bodySmall, color = MutedInk)
                }
                InfoChip(statusLabel)
            }
            Text(order.createdAt, style = MaterialTheme.typography.bodySmall, color = MutedInk)
            Spacer(Modifier.height(12.dp))
            order.items.forEach { item ->
                val recipe = state.recipes.firstOrNull { it.id == item.recipeId }
                val title = item.titleSnapshot.ifBlank { recipe?.title ?: "已下架菜谱" }
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.bodyMedium)
                        if (item.specSnapshot.isNotBlank()) Text(item.specSnapshot, style = MaterialTheme.typography.bodySmall, color = MutedInk)
                        if (item.status == "CANCELLED") InfoChip("已退菜")
                    }
                    if (state.canManageOrders && !state.isSourceReadOnly && item.id.isNotBlank()) {
                        IconButton(onClick = { actions.updateOrderItemQuantity(item.id, item.quantity - 1) }, enabled = item.quantity > 1) {
                            Icon(Icons.Rounded.Remove, "减少${title}数量")
                        }
                        Text("${item.quantity}")
                        IconButton(onClick = { actions.updateOrderItemQuantity(item.id, item.quantity + 1) }) {
                            Icon(Icons.Rounded.Add, "增加${title}数量")
                        }
                        TextButton(onClick = { actions.toggleOrderItemCancelled(item.id) }) { Text(if (item.status == "CANCELLED") "恢复" else "退菜") }
                        IconButton(onClick = { deleteItemId = item.id }) { Icon(Icons.Rounded.Delete, "删除${title}明细") }
                    } else {
                        Text("× ${item.quantity}")
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text("本批共 ${order.itemCount} 份", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            if (state.canManageOrders && !state.isSourceReadOnly) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (order.status) {
                        "PENDING" -> PillButton("接单", { actions.updateOrderStatus(order.id, "ACCEPTED") })
                        "ACCEPTED" -> PillButton("出餐", { actions.updateOrderStatus(order.id, "COMPLETED") })
                        "COMPLETED" -> OutlinedButton(onClick = { actions.updateOrderStatus(order.id, "ACCEPTED") }) { Text("取消出餐") }
                    }
                    if (order.status != "CANCELLED") TextButton(onClick = { actions.updateOrderStatus(order.id, "CANCELLED") }) { Text("取消订单") }
                }
            }
            if (order.status != "CANCELLED" && !state.isSourceReadOnly) {
                Spacer(Modifier.height(8.dp))
                PillButton("按本批再次点菜", onRepeat)
            }
        }
    }
    deleteItemId?.let { itemId ->
        AlertDialog(
            onDismissRequest = { deleteItemId = null },
            title = { Text("删除这条订单明细？") },
            text = { Text("删除只修改当前订单，不影响菜谱内容。") },
            confirmButton = { TextButton(onClick = { actions.deleteOrderItem(itemId); deleteItemId = null }) { Text("确认删除") } },
            dismissButton = { TextButton(onClick = { deleteItemId = null }) { Text("取消") } },
        )
    }
}
