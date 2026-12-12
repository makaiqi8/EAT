package com.mashangkaifan.eat.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.mashangkaifan.eat.R
import com.mashangkaifan.eat.ui.components.JellyBackground
import com.mashangkaifan.eat.ui.components.JellyImage
import com.mashangkaifan.eat.ui.components.JellyTile
import com.mashangkaifan.eat.ui.theme.ErrorRed
import com.mashangkaifan.eat.ui.theme.MutedInk
import kotlinx.serialization.Serializable

@Serializable
sealed interface AuthDestination : NavKey {
    @Serializable data object Login : AuthDestination
    @Serializable data object Register : AuthDestination
    @Serializable data object ForgotPassword : AuthDestination
}

@Composable
fun AuthGate(
    state: AuthUiState,
    actions: AuthActions,
    authenticatedContent: @Composable () -> Unit = { AccountHomeScreen(state, actions) },
) {
    JellyBackground {
        when {
            !state.isReady -> {
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text("正在恢复登录状态…")
                }
            }
            state.oneTimeRecoveryCode != null -> {
                RecoveryCodeScreen(
                    code = state.oneTimeRecoveryCode,
                    notice = state.noticeMessage,
                    onAcknowledge = actions::acknowledgeRecoveryCode,
                )
            }
            state.session == null -> AuthNavigation(state, actions)
            else -> authenticatedContent()
        }
    }
}

@Composable
private fun AuthNavigation(state: AuthUiState, actions: AuthActions) {
    val backStack = rememberNavBackStack(AuthDestination.Login)
    NavDisplay(
        backStack = backStack,
        modifier = Modifier.fillMaxSize(),
        onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
        entryProvider = entryProvider {
            entry<AuthDestination.Login> {
                LoginScreen(
                    state = state,
                    onLogin = actions::login,
                    onRegister = { backStack.add(AuthDestination.Register) },
                    onForgot = { backStack.add(AuthDestination.ForgotPassword) },
                )
            }
            entry<AuthDestination.Register> {
                RegisterScreen(
                    state = state,
                    onRegister = actions::register,
                    onBackToLogin = {
                        if (backStack.size > 1) backStack.removeLastOrNull()
                    },
                )
            }
            entry<AuthDestination.ForgotPassword> {
                RecoveryScreen(
                    state = state,
                    onRecover = actions::recover,
                    onBackToLogin = {
                        if (backStack.size > 1) backStack.removeLastOrNull()
                    },
                )
            }
        },
    )
}

@Composable
private fun LoginScreen(
    state: AuthUiState,
    onLogin: (String, String) -> Unit,
    onRegister: () -> Unit,
    onForgot: () -> Unit,
) {
    var phone by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    AuthScreenFrame("登录马上开饭", "使用手机号和密码进入你的真实厨房", state) {
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            modifier = Modifier.fillMaxWidth().testTag("login-phone"),
            label = { Text("手机号") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        )
        Spacer(Modifier.height(12.dp))
        PasswordField(password, { password = it }, "密码", "login-password")
        Spacer(Modifier.height(20.dp))
        AuthPrimaryButton("登录", "login-submit", state.isWorking) { onLogin(phone, password) }
        TextButton(onClick = onForgot, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("忘记密码，使用恢复码")
        }
        TextButton(onClick = onRegister, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("注册新账号")
        }
    }
}

@Composable
private fun RegisterScreen(
    state: AuthUiState,
    onRegister: (String, String, String, String) -> Unit,
    onBackToLogin: () -> Unit,
) {
    var phone by rememberSaveable { mutableStateOf("") }
    var nickname by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    AuthScreenFrame("创建账号", "注册后会同事务创建默认厨房和创建者身份", state) {
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            modifier = Modifier.fillMaxWidth().testTag("register-phone"),
            label = { Text("手机号") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = nickname,
            onValueChange = { nickname = it },
            modifier = Modifier.fillMaxWidth().testTag("register-nickname"),
            label = { Text("昵称（可选）") },
            singleLine = true,
        )
        Spacer(Modifier.height(12.dp))
        PasswordField(password, { password = it }, "密码（至少 10 位）", "register-password")
        Spacer(Modifier.height(12.dp))
        PasswordField(confirmation, { confirmation = it }, "再次输入密码", "register-confirm")
        Spacer(Modifier.height(20.dp))
        AuthPrimaryButton("注册并创建厨房", "register-submit", state.isWorking) {
            onRegister(phone, nickname, password, confirmation)
        }
        TextButton(onClick = onBackToLogin, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("返回登录")
        }
    }
}

@Composable
private fun RecoveryScreen(
    state: AuthUiState,
    onRecover: (String, String, String, String) -> Unit,
    onBackToLogin: () -> Unit,
) {
    var phone by rememberSaveable { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    AuthScreenFrame("找回密码", "恢复码只能使用一次，成功后会轮换为新码", state) {
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            modifier = Modifier.fillMaxWidth().testTag("recover-phone"),
            label = { Text("手机号") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            modifier = Modifier.fillMaxWidth().testTag("recover-code"),
            label = { Text("一次性恢复码") },
            singleLine = true,
        )
        Spacer(Modifier.height(12.dp))
        PasswordField(password, { password = it }, "新密码（至少 10 位）", "recover-password")
        Spacer(Modifier.height(12.dp))
        PasswordField(confirmation, { confirmation = it }, "再次输入新密码", "recover-confirm")
        Spacer(Modifier.height(20.dp))
        AuthPrimaryButton("重置密码并轮换恢复码", "recover-submit", state.isWorking) {
            onRecover(phone, code, password, confirmation)
        }
        TextButton(onClick = onBackToLogin, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("返回登录")
        }
    }
}

@Composable
private fun AuthScreenFrame(
    title: String,
    subtitle: String,
    state: AuthUiState,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        JellyImage(R.drawable.jelly_chef, "饭团厨师", Modifier.size(96.dp))
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MutedInk, textAlign = TextAlign.Center)
        state.noticeMessage?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(20.dp))
        JellyTile(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                state.errorMessage?.let {
                    Text(it, color = ErrorRed, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                }
                content()
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "不会保存密码或明文令牌；手机号所有权未通过短信核验。",
            style = MaterialTheme.typography.bodySmall,
            color = MutedInk,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    tag: String,
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth().testTag(tag),
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (visible) "隐藏密码" else "显示密码",
                )
            }
        },
    )
}

@Composable
private fun AuthPrimaryButton(text: String, tag: String, working: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = !working,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag),
    ) {
        Text(if (working) "请稍候…" else text)
    }
}
