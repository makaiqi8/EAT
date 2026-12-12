package com.mashangkaifan.eat.feature.recipe

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.mashangkaifan.eat.ui.AppActions
import com.mashangkaifan.eat.ui.components.*

@Composable
fun AddRecipeScreen(actions: AppActions, onBack: () -> Unit, onSaved: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("热菜") }
    var minutes by rememberSaveable { mutableStateOf("20") }
    var difficulty by rememberSaveable { mutableStateOf("简单") }
    var ingredients by rememberSaveable { mutableStateOf("") }
    var steps by rememberSaveable { mutableStateOf("") }
    var showError by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        TopBar("添加菜谱", onBack)
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Text("记录一道家的味道", style = MaterialTheme.typography.headlineSmall)
                Text("每行填写一种食材或一个步骤，保存后会出现在菜谱列表。", color = com.mashangkaifan.eat.ui.theme.MutedInk)
            }
            item {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; showError = false },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("菜谱名称 *") },
                    isError = showError,
                    supportingText = { if (showError) Text("请输入菜谱名称") },
                    singleLine = true,
                )
            }
            item {
                OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(), label = { Text("一句话描述") }, minLines = 2, maxLines = 4)
            }
            item {
                Text("菜谱分类", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("热菜", "凉菜", "主食", "汤").forEach { item ->
                        FilterChip(selected = category == item, onClick = { category = item }, label = { Text(item) })
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = minutes,
                    onValueChange = { minutes = it.filter(Char::isDigit).take(3) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("预计用时（分钟）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
            }
            item {
                Text("制作难度", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("简单", "进阶").forEach { item ->
                        FilterChip(selected = difficulty == item, onClick = { difficulty = item }, label = { Text(item) })
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = ingredients,
                    onValueChange = { ingredients = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("食材（每行一项）") },
                    placeholder = { Text("番茄 2 个\n鸡蛋 3 枚") },
                    minLines = 4,
                )
            }
            item {
                OutlinedTextField(
                    value = steps,
                    onValueChange = { steps = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("步骤（每行一步）") },
                    placeholder = { Text("鸡蛋打散备用\n番茄炒出汁后拌入鸡蛋") },
                    minLines = 5,
                )
            }
            item {
                PillButton("保存菜谱", {
                    val time = minutes.toIntOrNull()
                    if (name.isBlank() || time == null || time <= 0) {
                        showError = true
                    } else {
                        scope.launch {
                            val id = actions.addRecipe(
                                name, description, category, time, difficulty,
                                ingredients.lines().map(String::trim).filter(String::isNotEmpty),
                                steps.lines().map(String::trim).filter(String::isNotEmpty),
                            )
                            if (id != null) onSaved(id)
                        }
                    }
                }, Modifier.fillMaxWidth())
            }
        }
    }
}
