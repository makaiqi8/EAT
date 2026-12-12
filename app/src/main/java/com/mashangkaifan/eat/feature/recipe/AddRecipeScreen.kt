package com.mashangkaifan.eat.feature.recipe

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.R
import com.mashangkaifan.eat.data.AppUiState
import com.mashangkaifan.eat.data.Recipe
import com.mashangkaifan.eat.data.RecipeIngredient
import com.mashangkaifan.eat.data.RecipeNutrition
import com.mashangkaifan.eat.data.RecipeSpec
import com.mashangkaifan.eat.ui.AppActions
import com.mashangkaifan.eat.ui.components.*
import kotlinx.coroutines.launch

private fun ingredientsText(recipe: Recipe?): String = recipe?.allIngredients?.joinToString("\n") { "${it.name} | ${it.amount}" }.orEmpty()
private fun specsText(recipe: Recipe?): String = recipe?.specs?.joinToString("\n") { spec ->
    val ingredients = spec.ingredients.joinToString(";") { "${it.name}*${it.amount}" }
    "${spec.name} | ${spec.serving} | $ingredients"
}.orEmpty()

private fun parseIngredients(text: String): List<RecipeIngredient> = text.lines().mapNotNull { line ->
    val parts = line.split("|", limit = 2)
    val name = parts[0].trim()
    if (name.isEmpty()) null else RecipeIngredient(name, parts.getOrElse(1) { "" }.trim())
}

private fun parseSpecs(text: String): List<RecipeSpec> = text.lines().mapNotNull { line ->
    val parts = line.split("|", limit = 3)
    val name = parts[0].trim()
    if (name.isEmpty()) return@mapNotNull null
    val ingredients = parts.getOrElse(2) { "" }.split(";").mapNotNull { item ->
        val values = item.split("*", limit = 2)
        val ingredientName = values[0].trim()
        if (ingredientName.isEmpty()) null else RecipeIngredient(ingredientName, values.getOrElse(1) { "" }.trim())
    }
    RecipeSpec(name, parts.getOrElse(1) { "" }.trim(), ingredients)
}

@Composable
fun AddRecipeScreen(
    actions: AppActions,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    state: AppUiState = AppUiState(),
    recipeId: String? = null,
) {
    val existing = state.recipes.firstOrNull { it.id == recipeId }
    var coverUrl by rememberSaveable(recipeId) { mutableStateOf(existing?.coverUrl.orEmpty()) }
    var name by rememberSaveable(recipeId) { mutableStateOf(existing?.title.orEmpty()) }
    var description by rememberSaveable(recipeId) { mutableStateOf(existing?.description.orEmpty()) }
    var category by rememberSaveable(recipeId) { mutableStateOf(existing?.category ?: "热菜") }
    var minutes by rememberSaveable(recipeId) { mutableStateOf(existing?.minutes?.toString() ?: "20") }
    var difficulty by rememberSaveable(recipeId) { mutableStateOf(existing?.difficulty ?: "简单") }
    var rating by rememberSaveable(recipeId) { mutableStateOf(existing?.rating?.toString() ?: "5.0") }
    var status by rememberSaveable(recipeId) { mutableStateOf(existing?.status ?: "PUBLISHED") }
    var visibility by rememberSaveable(recipeId) { mutableStateOf(existing?.visibility ?: "PRIVATE") }
    var servings by rememberSaveable(recipeId) { mutableStateOf(existing?.servings?.toString() ?: "1") }
    var tags by rememberSaveable(recipeId) { mutableStateOf(existing?.tags?.joinToString("、").orEmpty()) }
    var ingredients by rememberSaveable(recipeId) { mutableStateOf(ingredientsText(existing)) }
    var steps by rememberSaveable(recipeId) { mutableStateOf(existing?.steps?.joinToString("\n").orEmpty()) }
    var specs by rememberSaveable(recipeId) { mutableStateOf(specsText(existing)) }
    var calories by rememberSaveable(recipeId) { mutableStateOf(existing?.nutrition?.calories?.toString() ?: "0") }
    var protein by rememberSaveable(recipeId) { mutableStateOf(existing?.nutrition?.protein?.toString() ?: "0") }
    var carbs by rememberSaveable(recipeId) { mutableStateOf(existing?.nutrition?.carbs?.toString() ?: "0") }
    var fat by rememberSaveable(recipeId) { mutableStateOf(existing?.nutrition?.fat?.toString() ?: "0") }
    var mustOrder by rememberSaveable(recipeId) { mutableStateOf(existing?.mustOrder ?: false) }
    var showError by rememberSaveable(recipeId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        TopBar(if (recipeId == null) "添加菜谱" else "编辑菜谱", onBack)
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Text(if (recipeId == null) "记录一道家的味道" else "完善这道家的味道", style = MaterialTheme.typography.headlineSmall)
                Text("食材每行填写“名称 | 用量”；规格每行填写“名称 | 份量 | 食材*用量;食材*用量”。", color = com.mashangkaifan.eat.ui.theme.MutedInk)
                if (showError) Text("请检查名称、封面地址、时间和营养数值。", color = MaterialTheme.colorScheme.error)
            }
            item { OutlinedTextField(name, { name = it; showError = false }, Modifier.fillMaxWidth(), label = { Text("菜谱名称 *") }, singleLine = true, isError = showError && name.isBlank()) }
            item { OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(), label = { Text("描述") }, minLines = 2, maxLines = 4) }
            item { OutlinedTextField(coverUrl, { coverUrl = it }, Modifier.fillMaxWidth(), label = { Text("封面图片 URL（可选）") }, placeholder = { Text("https://…/cover.webp") }, singleLine = true) }
            item {
                Text("菜谱分类", style = MaterialTheme.typography.titleMedium)
                val choices = (state.categories.map { it.name } + listOf("热菜", "凉菜", "主食", "汤", category)).distinct()
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    choices.forEach { item -> FilterChip(selected = category == item, onClick = { category = item }, label = { Text(item) }) }
                }
            }
            item {
                Text("推荐星级", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3, 4, 5).forEach { value -> FilterChip(selected = rating.toDoubleOrNull()?.toInt() == value, onClick = { rating = value.toString() }, label = { Text("$value 星") }) }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(minutes, { minutes = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f), label = { Text("用时（分钟）") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    OutlinedTextField(servings, { servings = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f), label = { Text("份量（人份）") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                }
            }
            item {
                Text("制作难度", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("简单", "家常", "进阶").forEach { item -> FilterChip(selected = difficulty == item, onClick = { difficulty = item }, label = { Text(item) }) }
                }
            }
            item {
                Text("上架状态", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = status == "PUBLISHED", onClick = { status = "PUBLISHED" }, label = { Text("正常上架") })
                    FilterChip(selected = status == "HIDDEN", onClick = { status = "HIDDEN" }, label = { Text("下架／隐藏") })
                }
            }
            item {
                Text("公开范围", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = visibility == "PRIVATE", onClick = { visibility = "PRIVATE" }, label = { Text("仅自己") })
                    FilterChip(selected = visibility == "KITCHEN", onClick = { visibility = "KITCHEN" }, label = { Text("仅厨房") })
                    FilterChip(selected = visibility == "GATHERING", onClick = { visibility = "GATHERING" }, label = { Text("仅聚会") })
                }
            }
            item { OutlinedTextField(tags, { tags = it }, Modifier.fillMaxWidth(), label = { Text("标签（用、分隔）") }, singleLine = true) }
            item { OutlinedTextField(ingredients, { ingredients = it }, Modifier.fillMaxWidth(), label = { Text("食材与用量") }, placeholder = { Text("番茄 | 2 个\n鸡蛋 | 3 枚") }, minLines = 4) }
            item { OutlinedTextField(steps, { steps = it }, Modifier.fillMaxWidth(), label = { Text("步骤（每行一步）") }, minLines = 5) }
            item { OutlinedTextField(specs, { specs = it }, Modifier.fillMaxWidth(), label = { Text("多规格（可选）") }, placeholder = { Text("大份 | 3 人份 | 番茄*3 个;鸡蛋*4 枚") }, minLines = 3) }
            item {
                Text("营养成分（每份参考）", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(calories, { calories = it }, Modifier.weight(1f), label = { Text("kcal") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(protein, { protein = it }, Modifier.weight(1f), label = { Text("蛋白质 g") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(carbs, { carbs = it }, Modifier.weight(1f), label = { Text("碳水 g") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(fat, { fat = it }, Modifier.weight(1f), label = { Text("脂肪 g") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("设为必点菜", style = MaterialTheme.typography.titleMedium)
                        Text("普通成员不可移除，管理员可调整", color = com.mashangkaifan.eat.ui.theme.MutedInk)
                    }
                    Switch(checked = mustOrder, onCheckedChange = { mustOrder = it })
                }
            }
            item {
                PillButton("保存菜谱", {
                    val time = minutes.toIntOrNull()
                    val servingCount = servings.toIntOrNull()
                    val star = rating.toDoubleOrNull()
                    val nutrition = listOf(calories, protein, carbs, fat).map { it.toDoubleOrNull() }
                    val validCover = coverUrl.isBlank() || coverUrl.startsWith("http://") || coverUrl.startsWith("https://")
                    if (name.isBlank() || time == null || time <= 0 || servingCount == null || servingCount <= 0 || star == null || star !in 0.0..5.0 || nutrition.any { it == null || it!! < 0.0 } || !validCover) {
                        showError = true
                    } else {
                        scope.launch {
                            val recipe = Recipe(
                                id = existing?.id.orEmpty(),
                                title = name.trim(),
                                description = description.trim(),
                                category = category,
                                imageRes = existing?.imageRes ?: R.drawable.recipe_spread,
                                minutes = time,
                                rating = star,
                                difficulty = difficulty,
                                tags = tags.split("、", ",", "，").map(String::trim).filter(String::isNotEmpty),
                                ingredientDetails = parseIngredients(ingredients),
                                steps = steps.lines().map(String::trim).filter(String::isNotEmpty),
                                coverUrl = coverUrl.trim(),
                                status = status,
                                visibility = visibility,
                                servings = servingCount,
                                specs = parseSpecs(specs),
                                nutrition = RecipeNutrition(nutrition[0]!!, nutrition[1]!!, nutrition[2]!!, nutrition[3]!!),
                                mustOrder = mustOrder,
                                position = existing?.position ?: 0,
                                sales = existing?.sales ?: 0,
                            )
                            val id = actions.saveRecipe(recipeId, recipe)
                            if (id != null) onSaved(id)
                        }
                    }
                }, Modifier.fillMaxWidth())
            }
        }
    }
}
