package com.mashangkaifan.eat.feature.plan

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.data.AppUiState
import com.mashangkaifan.eat.ui.AppActions
import com.mashangkaifan.eat.ui.components.*
import com.mashangkaifan.eat.ui.theme.MutedInk

@Composable
fun MealPlanScreen(state: AppUiState, actions: AppActions, onBack: () -> Unit) {
    var editingSlot by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val dates = listOf("2026-12-08" to "周二\n8", "2026-12-09" to "周三\n9", "2026-12-10" to "周四\n10", "2026-12-11" to "今天\n11", "2026-12-12" to "周六\n12", "2026-12-13" to "周日\n13", "2026-12-14" to "周一\n14")
    val dayPlans = state.plans.filter { it.date == state.selectedDate }

    Column(Modifier.fillMaxSize()) {
        TopBar("饮食计划", onBack)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(dates, key = { it.first }) { (date, label) ->
                FilterChip(selected = state.selectedDate == date, onClick = { actions.selectDate(date) }, label = { Text(label, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }, modifier = Modifier.height(58.dp))
            }
        }
        TextButton(onClick = {
            val text = dayPlans.joinToString("\n") { plan ->
                "${plan.slot}：${state.recipes.firstOrNull { it.id == plan.recipeId }?.title ?: "未知菜谱"}"
            }
            copyText(context, "饮食计划", "${state.selectedDate} 饮食计划\n$text")
            copied = true
        }, modifier = Modifier.padding(horizontal = 12.dp)) {
            Icon(Icons.Rounded.ContentCopy, null)
            Spacer(Modifier.width(6.dp))
            Text(if (copied) "已复制今日计划" else "复制今日计划")
        }
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(listOf("早餐", "午餐", "下午茶", "晚餐", "宵夜")) { slot ->
                val plan = dayPlans.firstOrNull { it.slot == slot }
                val recipe = state.recipes.firstOrNull { it.id == plan?.recipeId }
                JellyTile(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(slot, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                            if (plan != null) {
                                IconButton(onClick = { actions.removeMeal(state.selectedDate, slot) }) { Icon(Icons.Rounded.Close, "移除$slot") }
                            } else {
                                PillButton("添加", { editingSlot = slot }, icon = Icons.Rounded.Add)
                            }
                        }
                        if (recipe != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                JellyImage(recipe.imageRes, recipe.title, Modifier.size(76.dp), crop = true)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(recipe.title, style = MaterialTheme.typography.titleMedium)
                                    Text("${recipe.minutes} 分钟 · ${recipe.difficulty}", style = MaterialTheme.typography.bodySmall, color = MutedInk)
                                }
                            }
                        } else {
                            Text("还没有安排，点“添加”挑一道菜。", style = MaterialTheme.typography.bodyMedium, color = MutedInk)
                        }
                    }
                }
            }
        }
    }
    editingSlot?.let { slot ->
        RecipePickerDialog(state, onDismiss = { editingSlot = null }, onSelect = { recipeId ->
            actions.addMeal(state.selectedDate, slot, recipeId)
            editingSlot = null
        })
    }
}
