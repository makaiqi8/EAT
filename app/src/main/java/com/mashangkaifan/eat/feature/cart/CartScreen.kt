package com.mashangkaifan.eat.feature.cart

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.data.AppUiState
import com.mashangkaifan.eat.ui.AppActions
import com.mashangkaifan.eat.ui.components.*
import com.mashangkaifan.eat.ui.theme.MutedInk
import kotlinx.coroutines.launch

@Composable
fun CartScreen(state: AppUiState, actions: AppActions, onBack: () -> Unit, onGoHome: () -> Unit, onOrderComplete: () -> Unit) {
    var confirmClear by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        TopBar("我的菜篮", onBack, actions = {
            if (state.cart.isNotEmpty() && !state.isSourceReadOnly) IconButton(onClick = { confirmClear = true }) { Icon(Icons.Rounded.Delete, "清空菜篮") }
        })
        if (state.cart.isEmpty()) {
            EmptyState("菜篮还是空的", "挑几道想吃的菜，再邀请家人一起下单。", actionText = "去选菜", onAction = onGoHome)
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(state.cart, key = { it.recipeId }) { item ->
                    val recipe = state.recipes.firstOrNull { it.id == item.recipeId } ?: return@items
                    JellyTile(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            JellyImage(if (recipe.coverUrl.isBlank()) recipe.imageRes else recipe.coverUrl, recipe.title, Modifier.size(86.dp).clip(RoundedCornerShape(20.dp)), crop = true)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(recipe.title, style = MaterialTheme.typography.titleMedium)
                                Text("${recipe.minutes} 分钟 · ${recipe.difficulty}", style = MaterialTheme.typography.bodySmall, color = MutedInk)
                                if (recipe.mustOrder) Text("必点菜", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                                if (state.isSourceReadOnly) Text("× ${item.quantity}") else QuantityStepper(recipe.id, item.quantity) { actions.updateCart(recipe.id, it) }
                            }
                            IconButton(onClick = { actions.removeCartItem(recipe.id) }, enabled = !state.isSourceReadOnly && (!recipe.mustOrder || state.canManageOrders)) {
                                Icon(Icons.Rounded.Delete, "删除${recipe.title}")
                            }
                        }
                    }
                }
            }
            Surface(Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(26.dp), shadowElevation = 16.dp) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("共 ${state.cartCount} 份", style = MaterialTheme.typography.bodySmall, color = MutedInk)
                            Text(
                                when {
                                    state.failedSyncCount > 0 -> "同步失败 ${state.failedSyncCount} 批"
                                    state.pendingSyncCount > 0 -> "待同步 ${state.pendingSyncCount} 批"
                                    else -> "确认后生成订单批次"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        PillButton(
                            "提交订单",
                            { scope.launch { if (actions.submitOrder()) onOrderComplete() } },
                            Modifier.testTag("submit-order"),
                            icon = Icons.Rounded.ShoppingCart,
                            enabled = !state.isSourceReadOnly && state.pendingSyncCount == 0 && state.failedSyncCount == 0,
                        )
                    }
                    if (state.failedSyncCount > 0) {
                        Spacer(Modifier.height(12.dp))
                        PillButton("重试同步", { actions.retryFailedSync() }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Refresh)
                    }
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空菜篮？") },
            text = { Text(if (state.canManageKitchen) "已选的 ${state.cartCount} 份菜都会被移除。" else "非必点菜会被移除，必点菜将保留。") },
            confirmButton = { TextButton(onClick = { actions.clearCart(); confirmClear = false }) { Text("确认清空") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("保留") } },
        )
    }
}
