package com.mashangkaifan.eat.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.R
import com.mashangkaifan.eat.data.AppUiState
import com.mashangkaifan.eat.ui.AppActions
import com.mashangkaifan.eat.ui.components.*
import com.mashangkaifan.eat.ui.theme.*

@Composable
fun ThemeScreen(state: AppUiState, actions: AppActions, onBack: () -> Unit) {
    val choices = listOf(
        "珊瑚橙" to 0xFFC84C35,
        "薄荷绿" to 0xFF16795A,
        "晴空蓝" to 0xFF256A99,
        "葡萄紫" to 0xFF6E4FB4,
        "蜂蜜黄" to 0xFF8A5B0A,
    )
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item { TopBar("主题与外观", onBack) }
        item {
            Text("给厨房换种心情", style = MaterialTheme.typography.headlineSmall)
            Text("选择后立即预览。生产版将通过 DataStore 保存偏好。", color = MutedInk)
        }
        item {
            JellyTile(Modifier.fillMaxWidth().height(190.dp), colors = listOf(CoralLight, Color.White)) {
                JellyImage(R.drawable.jelly_hotpot, "主题预览", Modifier.align(Alignment.BottomEnd).size(170.dp))
                Column(Modifier.padding(20.dp)) {
                    Text("马上开饭", style = MaterialTheme.typography.headlineSmall)
                    Text("今天也好好吃饭", color = MutedInk)
                    Spacer(Modifier.height(14.dp))
                    PillButton("返回厨房", onBack, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        items(choices.size) { index ->
            val (name, colorValue) = choices[index]
            val selected = state.themeColor == colorValue
            JellyTile(Modifier.fillMaxWidth(), onClick = { actions.setThemeColor(colorValue) }) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).padding(2.dp), contentAlignment = Alignment.Center) {
                        Surface(shape = CircleShape, color = Color(colorValue), modifier = Modifier.fillMaxSize()) {
                            if (selected) Icon(Icons.Rounded.Check, "已选择", Modifier.padding(10.dp), tint = Color.White)
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    RadioButton(selected = selected, onClick = { actions.setThemeColor(colorValue) })
                }
            }
        }
    }
}
