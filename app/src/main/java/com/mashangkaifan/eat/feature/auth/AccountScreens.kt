package com.mashangkaifan.eat.feature.auth

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.ui.components.JellyTile
import com.mashangkaifan.eat.ui.components.TopBar
import com.mashangkaifan.eat.ui.components.copyText
import com.mashangkaifan.eat.ui.theme.MutedInk
import com.mashangkaifan.eat.ui.theme.Success

@Composable
fun RecoveryCodeScreen(code: String, notice: String?, onAcknowledge: () -> Unit) {
    val context = LocalContext.current
    var copied by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(48.dp))
        Text("请立即保存恢复码", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            notice ?: "恢复码只在此处显示一次。离开此页后无法再次查看。",
            style = MaterialTheme.typography.bodyMedium,
            color = MutedInk,
        )
        Spacer(Modifier.height(20.dp))
        JellyTile(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(24.dp)) {
                Text(
                    code,
                    modifier = Modifier.testTag("recovery-code"),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    "它用于找回密码，使用后立即失效并轮换。不要发送给不信任的人。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedInk,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = {
                copyText(context, "恢复码", code)
                copied = true
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(if (copied) "已复制恢复码" else "复制恢复码")
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onAcknowledge,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("recovery-acknowledge"),
        ) {
            Text("我已妥善保存")
        }
    }
}

@Composable
fun AccountHomeScreen(state: AuthUiState, actions: AuthActions) {
    var showChangePassword by rememberSaveable { mutableStateOf(false) }
    val session = state.session ?: return
    LazyColumn(
        modifier = Modifier.testTag("account-list"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
    ) {
        item { TopBar("账号与厨房") }
        item {
            JellyTile(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text(state.kitchen?.name ?: "默认厨房", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text("厨房 ID：${session.defaultKitchenId}", color = MutedInk)
                    Text("用户标识码：${session.publicCode}", color = MutedInk)
                    Spacer(Modifier.height(8.dp))
                    Text("已连接项目内 PocketBase 后端", color = Success)
                }
            }
        }
        item {
            JellyTile(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text("账号安全", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text("会话令牌由 Android Keystore 加密保存；密码和恢复码不写入普通偏好。", color = MutedInk)
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = { showChangePassword = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("change-password"),
                    ) {
                        Text("修改密码")
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = actions::logout,
                        enabled = !state.isWorking,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("logout"),
                    ) {
                        Text("退出登录")
                    }
                }
            }
        }
        item {
            Text(
                "旧演示菜谱与订单将在切片 C 按账号和厨房隔离后开放，此处不展示旧演示数据。",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedInk,
            )
        }
    }

    if (showChangePassword) {
        ChangePasswordDialog(
            working = state.isWorking,
            error = state.errorMessage,
            onDismiss = { showChangePassword = false },
            onSubmit = { old, new, confirmation ->
                actions.changePassword(old, new, confirmation)
            },
        )
    }
}

@Composable
fun ChangePasswordDialog(
    working: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSubmit: (String, String, String) -> Unit,
) {
    var oldPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改密码") },
        text = {
            Column {
                Text("验证旧密码后，现有令牌会失效，需要使用新密码重新登录。", color = MutedInk)
                Spacer(Modifier.height(12.dp))
                DialogPasswordField(oldPassword, { oldPassword = it }, "旧密码", "old-password")
                Spacer(Modifier.height(12.dp))
                DialogPasswordField(newPassword, { newPassword = it }, "新密码（至少 10 位）", "new-password")
                Spacer(Modifier.height(12.dp))
                DialogPasswordField(confirmation, { confirmation = it }, "再次输入新密码", "new-password-confirm")
                error?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(oldPassword, newPassword, confirmation) },
                enabled = !working,
                modifier = Modifier.testTag("change-password-submit"),
            ) {
                Text(if (working) "请稍候…" else "确认修改")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun DialogPasswordField(value: String, onChange: (String) -> Unit, label: String, tag: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().testTag(tag),
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
    )
}
