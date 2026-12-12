package com.mashangkaifan.eat.feature.plan

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.data.AppUiState
import com.mashangkaifan.eat.ui.components.JellyImage

@Composable
fun RecipePickerDialog(state: AppUiState, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择一道菜") },
        text = {
            LazyColumn(Modifier.fillMaxWidth().height(420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.recipes, key = { it.id }) { recipe ->
                    Surface(onClick = { onSelect(recipe.id) }, shape = MaterialTheme.shapes.medium) {
                        Row(Modifier.padding(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            JellyImage(recipe.imageRes, recipe.title, Modifier.size(58.dp), crop = true)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(recipe.title, style = MaterialTheme.typography.titleMedium)
                                Text("${recipe.minutes} 分钟 · ${recipe.category}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
