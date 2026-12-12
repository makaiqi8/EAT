package com.mashangkaifan.eat.feature.gathering

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.data.social.Gathering
import com.mashangkaifan.eat.ui.components.JellyTile
import com.mashangkaifan.eat.ui.components.TopBar

@Composable
fun GatheringDetailScreen(gathering: Gathering, currentUserId: String, onBack: () -> Unit,
    onEnter: (String) -> Unit, onLeave: (String) -> Unit, onEnd: (String) -> Unit,
    onQr: (() -> Unit)? = null, onUpdate: (String, String) -> Unit = { _, _ -> }) {
    val isHost = gathering.hostId == currentUserId
    val active = gathering.status == "ACTIVE"
    LazyColumn(Modifier.fillMaxSize(), contentPadding=PaddingValues(20.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item { TopBar("聚会详情", onBack) }
        item {
            Text(gathering.title, style=MaterialTheme.typography.headlineSmall)
            Text(if (active) "进行中" else "历史只读", color=MaterialTheme.colorScheme.primary)
        }
        if (isHost && active) item {
            Text("公开范围")
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                listOf("PRIVATE" to "参与者", "CONTACTS" to "联系人", "PUBLIC" to "公开").forEach { (value,label) ->
                    FilterChip(selected=gathering.visibility==value, onClick={ onUpdate(gathering.title, value) }, label={ Text(label) })
                }
            }
        }
        if (isHost && gathering.inviteCode.isNotBlank()) item {
            JellyTile(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                Text("邀请码：${gathering.inviteCode}")
                if (active && onQr != null) Button(onClick=onQr) { Text("邀请二维码") }
            } }
        }
        item { Text("成员 ${gathering.members.size} 人", style=MaterialTheme.typography.titleMedium) }
        items(gathering.members, key={ it.userId }) { member ->
            JellyTile(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                Text(member.nickname.ifBlank { "未命名用户" })
                Text("${if (member.role == "HOST") "创建者" else "参与者"} · ${if (member.status == "ACTIVE") "已加入" else "已退出"}")
            } }
        }
        item {
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Button(onClick={ onEnter(gathering.id) }) { Text(if (active) "进入点菜" else "查看历史订单") }
                if (active && !isHost) OutlinedButton(onClick={ onLeave(gathering.id) }) { Text("退出聚会") }
                if (active && isHost) OutlinedButton(onClick={ onEnd(gathering.id) }, colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.error)) { Text("结束聚会") }
            }
        }
    }
}
