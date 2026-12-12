package com.mashangkaifan.eat.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.data.Recipe
import com.mashangkaifan.eat.ui.theme.Honey
import com.mashangkaifan.eat.ui.theme.MutedInk

@Composable
fun RecipeCard(
    recipe: Recipe,
    quantity: Int,
    onQuantityChange: (Int) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    actionsEnabled: Boolean = true,
) {
    JellyTile(modifier = modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            JellyImage(
                model = if (recipe.coverUrl.isBlank()) recipe.imageRes else recipe.coverUrl,
                contentDescription = recipe.title,
                crop = true,
                modifier = Modifier.size(width = 112.dp, height = 136.dp).clip(RoundedCornerShape(20.dp)),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(recipe.category, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                if (recipe.mustOrder) Text("必点菜", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                if (recipe.status != "PUBLISHED") Text("已下架", style = MaterialTheme.typography.labelMedium, color = MutedInk)
                Spacer(Modifier.height(2.dp))
                Text(recipe.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(recipe.description, style = MaterialTheme.typography.bodySmall, color = MutedInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AccessTime, null, Modifier.size(14.dp), tint = MutedInk)
                    Text(" ${recipe.minutes} 分钟", style = MaterialTheme.typography.labelMedium, color = MutedInk)
                    Spacer(Modifier.width(10.dp))
                    Icon(Icons.Rounded.Star, null, Modifier.size(15.dp), tint = Honey)
                    Text(" ${recipe.rating}", style = MaterialTheme.typography.labelMedium, color = MutedInk)
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(recipe.difficulty, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    if (recipe.status == "PUBLISHED" && actionsEnabled) QuantityStepper(recipe.id, quantity, onQuantityChange)
                    else if (!actionsEnabled) Text("历史只读", style=MaterialTheme.typography.labelMedium, color=MutedInk)
                }
            }
        }
    }
}

@Composable
fun MiniRecipe(recipe: Recipe, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.width(150.dp).clip(RoundedCornerShape(22.dp)).clickable(onClick = onClick).background(Color.White).padding(8.dp)) {
        JellyImage(if (recipe.coverUrl.isBlank()) recipe.imageRes else recipe.coverUrl, recipe.title, Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(17.dp)), crop = true)
        Spacer(Modifier.height(8.dp))
        Text(recipe.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${recipe.minutes} 分钟 · ${recipe.difficulty}", style = MaterialTheme.typography.bodySmall, color = MutedInk)
    }
}
