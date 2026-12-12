package com.mashangkaifan.eat.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.ui.navigation.AppDestination
import com.mashangkaifan.eat.ui.theme.MutedInk

data class BottomItem(val destination: AppDestination, val label: String, val icon: ImageVector)

val bottomItems = listOf(
    BottomItem(AppDestination.Home, "菜谱", Icons.Rounded.Restaurant),
    BottomItem(AppDestination.Orders, "订单", Icons.Rounded.Receipt),
    BottomItem(AppDestination.Discover, "发现", Icons.Rounded.Explore),
    BottomItem(AppDestination.Messages, "消息", Icons.Rounded.ChatBubble),
    BottomItem(AppDestination.Profile, "我的", Icons.Rounded.Person),
)

@Composable
fun AppBottomBar(selected: AppDestination, onSelect: (AppDestination) -> Unit) {
    Surface(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth(), shape = RoundedCornerShape(26.dp), color = Color.White.copy(alpha = .96f), shadowElevation = 18.dp, border = BorderStroke(1.dp, Color.White)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp)) {
            bottomItems.forEach { item ->
                val active = selected == item.destination
                Column(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable { onSelect(item.destination) }.padding(vertical = 7.dp).testTag("nav-${item.label}").semantics { contentDescription = item.label; role = Role.Tab },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.width(44.dp).height(30.dp).background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = .16f) else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(item.icon, null, tint = if (active) MaterialTheme.colorScheme.primary else MutedInk, modifier = Modifier.size(22.dp))
                    }
                    Text(item.label, style = MaterialTheme.typography.labelMedium, color = if (active) MaterialTheme.colorScheme.primary else MutedInk, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}
