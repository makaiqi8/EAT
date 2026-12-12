package com.mashangkaifan.eat.feature.gathering

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.data.social.SocialUiState
import com.mashangkaifan.eat.feature.social.SocialActions
import com.mashangkaifan.eat.ui.components.JellyTile
import com.mashangkaifan.eat.ui.components.TopBar

@Composable
fun GatheringsScreen(state: SocialUiState, actions: SocialActions, onBack: () -> Unit,
    onGathering: (String) -> Unit, onScanQr: (() -> Unit)? = null) {
    var title by rememberSaveable { mutableStateOf("") }
    var inviteCode by rememberSaveable { mutableStateOf("") }
    var visibility by rememberSaveable { mutableStateOf("PRIVATE") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    val contacts = state.contacts.filter { it.status == "ACCEPTED" }
    LazyColumn(Modifier.fillMaxSize(), contentPadding=PaddingValues(20.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item { TopBar("聚会", onBack) }
        item { OutlinedTextField(title, { title=it }, Modifier.fillMaxWidth().testTag("gathering-title"), label={ Text("聚会名称") }, singleLine=true) }
        item { Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            listOf("PRIVATE" to "参与者", "CONTACTS" to "联系人", "PUBLIC" to "公开").forEach { (value,label) ->
                FilterChip(selected=visibility==value, onClick={ visibility=value }, label={ Text(label) })
            }
        } }
        items(contacts, key={ "invite-${it.id}" }) { contact ->
            Row(Modifier.fillMaxWidth()) {
                Text(contact.nickname, Modifier.weight(1f))
                Checkbox(checked=contact.userId in selected, onCheckedChange={ checked ->
                    selected = if (checked) selected + contact.userId else selected - contact.userId
                })
            }
        }
        item { Button(onClick={ actions.createGathering(title, selected.toList(), visibility) },
            enabled=title.isNotBlank(), modifier=Modifier.testTag("create-gathering")) { Text("创建聚会") } }
        item { HorizontalDivider() }
        item { OutlinedTextField(inviteCode, { inviteCode=it.uppercase() }, Modifier.fillMaxWidth(), label={ Text("聚会邀请码") }, singleLine=true) }
        item { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button(onClick={ actions.join(inviteCode) }, enabled=inviteCode.length==12) { Text("加入聚会") }
            onScanQr?.let { OutlinedButton(onClick=it) { Text("扫码加入") } }
        } }
        items(state.gatherings, key={ it.id }) { gathering ->
            JellyTile(Modifier.fillMaxWidth(), onClick={ onGathering(gathering.id) }) {
                Column(Modifier.padding(16.dp)) {
                    Text(gathering.title, style=MaterialTheme.typography.titleMedium)
                    Text(if (gathering.status == "ENDED") "历史只读" else "进行中 · ${gathering.members.size} 人")
                }
            }
        }
    }
}
