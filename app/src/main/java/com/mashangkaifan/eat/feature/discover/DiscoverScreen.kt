package com.mashangkaifan.eat.feature.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.data.AppUiState
import com.mashangkaifan.eat.ui.components.EmptyState
import com.mashangkaifan.eat.ui.components.InfoChip
import com.mashangkaifan.eat.ui.components.JellyTile
import com.mashangkaifan.eat.ui.components.MiniRecipe
import com.mashangkaifan.eat.ui.components.SectionHeader
import com.mashangkaifan.eat.ui.components.TopBar
import com.mashangkaifan.eat.ui.theme.Coral
import com.mashangkaifan.eat.ui.theme.CoralLight
import com.mashangkaifan.eat.ui.theme.GrapeLight
import com.mashangkaifan.eat.ui.theme.HoneyLight
import com.mashangkaifan.eat.ui.theme.MutedInk
import com.mashangkaifan.eat.ui.theme.SkyLight

@Composable
fun DiscoverScreen(state: AppUiState, onRecipe: (String) -> Unit) {
    var showPosts by rememberSaveable { mutableStateOf(true) }
    var editingDiary by remember { mutableStateOf(false) }
    var diary by rememberSaveable { mutableStateOf("") }
    val firstRecipe = state.recipes.firstOrNull()

    Column(Modifier.fillMaxSize()) {
        TopBar("探索发现")
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item {
                Text("今天吃点啥呀？", style = MaterialTheme.typography.headlineSmall)
                Text("逛菜谱、看分享，做顿热乎乎的饭", color = MutedInk, style = MaterialTheme.typography.bodyMedium)
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        QuickTile("发现灵感", "从当前厨房找灵感", Icons.Rounded.AutoAwesome, CoralLight, Modifier.weight(1f)) {
                            firstRecipe?.let { onRecipe(it.id) }
                        }
                        QuickTile("我的菜谱", "查看当前厨房菜谱", Icons.AutoMirrored.Rounded.MenuBook, GrapeLight, Modifier.weight(1f)) {
                            firstRecipe?.let { onRecipe(it.id) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        QuickTile("生活分享", if (showPosts) "点击收起分享" else "点击展开分享", Icons.Rounded.Forum, HoneyLight, Modifier.weight(1f)) { showPosts = !showPosts }
                        QuickTile("厨房日记", if (diary.isBlank()) "记下今天的小确幸" else "已写下今天的心情", Icons.Rounded.Edit, SkyLight, Modifier.weight(1f)) { editingDiary = true }
                    }
                }
            }
            if (diary.isNotBlank()) {
                item {
                    JellyTile(Modifier.fillMaxWidth(), colors = listOf(SkyLight, Color.White)) {
                        Column(Modifier.padding(18.dp)) {
                            Text("今天的厨房日记", style = MaterialTheme.typography.titleMedium)
                            Text(diary, style = MaterialTheme.typography.bodyMedium, color = MutedInk)
                        }
                    }
                }
            }
            item { SectionHeader("本周大家都爱吃") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.recipes.take(4), key = { it.id }) { recipe ->
                        MiniRecipe(recipe, onClick = { onRecipe(recipe.id) })
                    }
                }
            }
            if (showPosts) {
                item { SectionHeader("邻居们的烟火气") }
                items(state.posts.withIndex().toList(), key = { it.value.id }) { (index, post) ->
                    JellyTile(Modifier.fillMaxWidth(), onClick = {
                        state.recipes.getOrNull(index)?.let { onRecipe(it.id) }
                    }) {
                        Column(Modifier.padding(10.dp)) {
                            com.mashangkaifan.eat.ui.components.JellyImage(post.imageRes, post.title, Modifier.fillMaxWidth().height(176.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)), crop = true)
                            Column(Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
                                Row {
                                    InfoChip(post.tag)
                                    Spacer(Modifier.weight(1f))
                                    Icon(Icons.Rounded.Favorite, null, tint = Coral, modifier = Modifier.size(18.dp))
                                    Text(" ${post.likes}", color = MutedInk, style = MaterialTheme.typography.bodySmall)
                                }
                                Text(post.title, style = MaterialTheme.typography.titleMedium)
                                Text("${post.author} · 分享真实下厨灵感", style = MaterialTheme.typography.bodySmall, color = MutedInk)
                            }
                        }
                    }
                }
            } else {
                item { EmptyState("生活分享已收起", "点击上方“生活分享”可以重新展开。", actionText = "展开分享", onAction = { showPosts = true }) }
            }
        }
    }
    if (editingDiary) KitchenDiaryDialog(diary, onDismiss = { editingDiary = false }, onSave = { diary = it; editingDiary = false })
}

@Composable
private fun QuickTile(title: String, subtitle: String, icon: ImageVector, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    JellyTile(modifier.height(116.dp), colors = listOf(tint, Color.White.copy(alpha = .85f)), onClick = onClick) {
        Column(Modifier.padding(15.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(26.dp))
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MutedInk, maxLines = 1)
        }
    }
}
