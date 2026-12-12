package com.mashangkaifan.eat.feature.contacts

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.data.social.SocialUiState
import com.mashangkaifan.eat.feature.social.SocialActions
import com.mashangkaifan.eat.ui.components.JellyTile
import com.mashangkaifan.eat.ui.components.TopBar

@Composable
fun ContactsScreen(state: SocialUiState, actions: SocialActions, onGatherings: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { actions.refresh() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding=PaddingValues(20.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item { TopBar("联系人", actions={ TextButton(onClick=onGatherings) { Text("聚会") } }) }
        item {
            OutlinedTextField(query, { query=it }, Modifier.fillMaxWidth().testTag("contact-search"),
                label={ Text("用户标识码") }, singleLine=true)
        }
        item {
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Button(onClick={ actions.search(query) }, enabled=query.isNotBlank()) { Text("搜索") }
                OutlinedButton(onClick={ actions.sendRequest(query) }, enabled=query.isNotBlank()) { Text("发送联系人请求") }
            }
        }
        state.errorMessage?.let { message -> item {
            Row { Text(message, Modifier.weight(1f), color=MaterialTheme.colorScheme.error); TextButton(onClick=actions::clearError) { Text("关闭") } }
        } }
        state.searchResult?.let { result -> item {
            JellyTile(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                Text(result.nickname.ifBlank { "未命名用户" }, style=MaterialTheme.typography.titleMedium)
                Text("标识码：${result.publicCode}")
            } }
        } }
        if (state.contacts.isEmpty()) item { Text("还没有联系人，可通过唯一标识码添加。") }
        items(state.contacts, key={ it.id }) { contact ->
            JellyTile(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(contact.nickname.ifBlank { "未命名用户" }, style=MaterialTheme.typography.titleMedium)
                    Text("标识码：${contact.publicCode}")
                    when (contact.direction) {
                        "INCOMING" -> Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Button(onClick={ actions.accept(contact.id) }) { Text("接受") }
                            OutlinedButton(onClick={ actions.reject(contact.id) }) { Text("拒绝") }
                        }
                        "OUTGOING" -> Text("等待对方确认")
                        else -> Text("已确认联系人")
                    }
                }
            }
        }
    }
}
