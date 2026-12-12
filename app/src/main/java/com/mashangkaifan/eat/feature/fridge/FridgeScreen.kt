package com.mashangkaifan.eat.feature.fridge

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.mashangkaifan.eat.data.AppUiState
import com.mashangkaifan.eat.ui.AppActions
import com.mashangkaifan.eat.ui.components.*
import com.mashangkaifan.eat.ui.theme.*

@Composable
fun FridgeScreen(state: AppUiState, actions: AppActions, onBack: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        TopBar("厨房冰箱", onBack)
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FridgeStat("新鲜", state.fridge.count { !it.consumed && it.daysLeft >= 3 }, MintLight, Modifier.weight(1f))
            FridgeStat("临期", state.fridge.count { !it.consumed && it.daysLeft <= 2 }, HoneyLight, Modifier.weight(1f))
            FridgeStat("已消耗", state.fridge.count { it.consumed }, GrapeLight, Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        PillButton("添加食材", { adding = true }, Modifier.padding(horizontal = 20.dp), icon = Icons.Rounded.Add)
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(state.fridge, key = { it.id }) { item ->
                JellyTile(Modifier.fillMaxWidth(), colors = if (item.consumed) listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surface) else listOf(androidx.compose.ui.graphics.Color.White, androidx.compose.ui.graphics.Color.White.copy(alpha = .85f))) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = item.consumed, onCheckedChange = { actions.toggleFridgeConsumed(item.id) }, modifier = Modifier.size(48.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleMedium, textDecoration = if (item.consumed) TextDecoration.LineThrough else null)
                            Text(item.amount, style = MaterialTheme.typography.bodyMedium, color = MutedInk)
                        }
                        Text(if (item.consumed) "已消耗" else if (item.daysLeft <= 2) "还剩 ${item.daysLeft} 天" else "新鲜 ${item.daysLeft} 天", color = if (!item.consumed && item.daysLeft <= 2) Warning else Success, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
    if (adding) AddFridgeDialog(onDismiss = { adding = false }, onAdd = { name, amount ->
        scope.launch { if (actions.addFridgeItem(name, amount)) adding = false }
    })
}

@Composable
private fun FridgeStat(label: String, count: Int, tint: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    JellyTile(modifier.height(92.dp), colors = listOf(tint, tint.copy(alpha = .75f))) {
        Column(Modifier.padding(14.dp)) {
            Text("$count", style = MaterialTheme.typography.headlineSmall)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MutedInk)
        }
    }
}

@Composable
private fun AddFridgeDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("放入一种食材") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("食材名称") }, singleLine = true)
                OutlinedTextField(amount, { amount = it }, Modifier.fillMaxWidth(), label = { Text("数量，例如 2 盒") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(name, amount) }, enabled = name.isNotBlank()) { Text("放入冰箱") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
