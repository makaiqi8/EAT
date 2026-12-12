package com.mashangkaifan.eat.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.feature.auth.AuthActions
import com.mashangkaifan.eat.feature.auth.AuthUiState
import com.mashangkaifan.eat.feature.auth.ChangePasswordDialog
import com.mashangkaifan.eat.ui.components.JellyTile
import com.mashangkaifan.eat.ui.components.SectionHeader
import com.mashangkaifan.eat.ui.components.TopBar
import com.mashangkaifan.eat.ui.theme.MutedInk

@Composable
fun ProfileScreen(
    authState: AuthUiState,
    authActions: AuthActions,
    onPlan: () -> Unit,
    onFridge: () -> Unit,
    onTheme: () -> Unit,
) {
    var showChangePassword by rememberSaveable { mutableStateOf(false) }
    val session = authState.session
    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { TopBar("我的厨房") }
        item {
            JellyTile(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text(authState.kitchen?.name ?: "默认厨房", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text("用户标识码：${session?.publicCode ?: "—"}", color = MutedInk)
                    Text("厨房 ID：${session?.defaultKitchenId ?: "—"}", color = MutedInk)
                }
            }
        }
        item { SectionHeader("厨房工具") }
        item {
            JellyTile(Modifier.fillMaxWidth()) {
                Column {
                    ProfileAction("饮食计划", "安排好每一餐", Icons.Rounded.CalendarMonth, onPlan)
                    ProfileAction("厨房冰箱", "看见新鲜，减少浪费", Icons.Rounded.Kitchen, onFridge)
                    ProfileAction("主题与外观", "果冻质感与主题色", Icons.Rounded.Palette, onTheme)
                }
            }
        }
        item { SectionHeader("账号安全") }
        item {
            JellyTile(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    OutlinedButton(
                        onClick = { showChangePassword = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text("修改密码")
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = authActions::logout,
                        enabled = !authState.isWorking,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text("退出登录")
                    }
                }
            }
        }
        item {
            Text(
                "账号由项目内 PocketBase 验证，业务数据按账号与厨房隔离；当前未连接云服务。",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedInk,
            )
        }
    }

    if (showChangePassword) {
        ChangePasswordDialog(
            working = authState.isWorking,
            error = authState.errorMessage,
            onDismiss = { showChangePassword = false },
            onSubmit = authActions::changePassword,
        )
    }
}

@Composable
private fun ProfileAction(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Color.Transparent, shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MutedInk)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "进入", tint = MutedInk)
        }
    }
}
