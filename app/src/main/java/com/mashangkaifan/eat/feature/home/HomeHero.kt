package com.mashangkaifan.eat.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.R
import com.mashangkaifan.eat.ui.components.*
import com.mashangkaifan.eat.ui.theme.*

@Composable
fun HomeHeader(onAddRecipe: () -> Unit, onCategories: () -> Unit, onManageRecipes: () -> Unit, canManage: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        JellyImage(R.drawable.jelly_chef, "饭团厨师", Modifier.size(54.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text("马上开饭", style = MaterialTheme.typography.titleLarge)
            Text("我们的小厨房 · 4 位成员", style = MaterialTheme.typography.bodySmall, color = MutedInk)
        }
        IconButton(onClick = onCategories) { Icon(Icons.AutoMirrored.Rounded.List, "分类管理") }
        if (canManage) {
            IconButton(onClick = onManageRecipes) { Icon(Icons.Rounded.Tune, "菜谱管理") }
            IconButton(onClick = onAddRecipe) { Icon(Icons.Rounded.Add, "添加菜谱") }
        }
    }
}

@Composable
fun HomeGreeting() {
    Column {
        Text("晚上好，今天想吃点什么？", style = MaterialTheme.typography.headlineSmall)
        Text("12 月 11 日 · 把平凡日子做成好味道", style = MaterialTheme.typography.bodyMedium, color = MutedInk)
    }
}

@Composable
fun HomeHero(onRandom: () -> Unit, onPlan: () -> Unit, onFridge: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(252.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        JellyTile(
            modifier = Modifier.weight(1.45f).fillMaxHeight(),
            colors = listOf(Color(0xFFFFD6C5), Color(0xFFFFB99F)),
            onClick = onRandom,
        ) {
            Column(Modifier.padding(18.dp)) {
                Box(Modifier.background(Color.White.copy(alpha = .65f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp)) {
                    Text("今日灵感", style = MaterialTheme.typography.labelMedium, color = Color(0xFF9D4C35))
                }
                Spacer(Modifier.height(10.dp))
                Text("一键决定\n马上开饭", style = MaterialTheme.typography.headlineSmall, color = Color(0xFF653224))
                Spacer(Modifier.height(4.dp))
                Text("给味蕾一个小惊喜", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8E4D3B))
            }
            JellyImage(R.drawable.jelly_hotpot, "果冻火锅", Modifier.align(Alignment.BottomEnd).size(172.dp))
            PillButton("帮我决定", onRandom, Modifier.align(Alignment.BottomStart).padding(16.dp), color = Color(0xFF6F3528), icon = Icons.Rounded.AutoAwesome)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            JellyTile(Modifier.fillMaxWidth().weight(1f), colors = listOf(SkyLight, Color(0xFFC8E6F8)), onClick = onPlan) {
                Column(Modifier.padding(14.dp)) {
                    Text("饮食计划", style = MaterialTheme.typography.titleMedium)
                    Text("今天已有 2 道安排", style = MaterialTheme.typography.bodySmall, color = MutedInk)
                }
                JellyImage(R.drawable.jelly_calendar, "饮食计划", Modifier.align(Alignment.BottomEnd).size(94.dp))
            }
            JellyTile(Modifier.fillMaxWidth().weight(1f), colors = listOf(MintLight, Color(0xFFC6EFDE)), onClick = onFridge) {
                Column(Modifier.padding(14.dp)) {
                    Text("厨房冰箱", style = MaterialTheme.typography.titleMedium)
                    Text("1 种食材临期", style = MaterialTheme.typography.bodySmall, color = MutedInk)
                }
                JellyImage(R.drawable.jelly_fridge, "厨房冰箱", Modifier.align(Alignment.BottomEnd).size(90.dp))
            }
        }
    }
}
