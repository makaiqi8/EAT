package com.mashangkaifan.eat.feature.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.data.AppUiState
import com.mashangkaifan.eat.ui.AppActions
import com.mashangkaifan.eat.ui.components.*
import com.mashangkaifan.eat.ui.theme.*

@Composable
fun MessagesScreen(state: AppUiState, actions: AppActions) {
    Column(Modifier.fillMaxSize()) {
        TopBar("消息", actions = {
            TextButton(onClick = actions::markAllMessagesRead) { Text("全部已读") }
        })
        val unread = state.messages.count { it.unread }
        Text(if (unread > 0) "$unread 条未读消息" else "所有消息都已读", Modifier.padding(horizontal = 20.dp), color = MutedInk, style = MaterialTheme.typography.bodyMedium)
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(state.messages, key = { it.id }) { message ->
                val tint = when (message.kind) {
                    "协作" -> Grape
                    "提醒" -> Honey
                    else -> Mint
                }
                JellyTile(Modifier.fillMaxWidth(), onClick = { actions.markMessageRead(message.id) }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                        Box(Modifier.size(46.dp).background(tint.copy(alpha = .28f), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(if (message.kind == "提醒") Icons.Rounded.Notifications else if (message.kind == "协作") Icons.Rounded.Group else Icons.Rounded.Receipt, null, tint = MaterialTheme.colorScheme.onSurface)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(message.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                if (message.unread) Box(Modifier.size(9.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(message.body, style = MaterialTheme.typography.bodyMedium, color = MutedInk)
                            Spacer(Modifier.height(7.dp))
                            Text("${message.kind} · ${message.time}", style = MaterialTheme.typography.bodySmall, color = MutedInk)
                        }
                    }
                }
            }
        }
    }
}
