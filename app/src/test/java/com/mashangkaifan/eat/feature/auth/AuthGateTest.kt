package com.mashangkaifan.eat.feature.auth

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.mashangkaifan.eat.data.auth.AuthSession
import com.mashangkaifan.eat.data.local.KitchenEntity
import com.mashangkaifan.eat.ui.theme.EatTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class RecordingActions : AuthActions {
    var login: Pair<String, String>? = null
    override fun login(phone: String, password: String) { login = phone to password }
    override fun register(phone: String, nickname: String, password: String, passwordConfirm: String) = Unit
    override fun recover(phone: String, recoveryCode: String, newPassword: String, passwordConfirm: String) = Unit
    override fun changePassword(oldPassword: String, newPassword: String, passwordConfirm: String) = Unit
    override fun logout() = Unit
    override fun acknowledgeRecoveryCode() = Unit
    override fun clearError() = Unit
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AuthGateTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun unauthenticatedShowsLoginWithoutLegacyKitchen() {
        compose.setContent { EatTheme { AuthGate(AuthUiState(isReady = true), RecordingActions()) } }

        compose.onNodeWithText("登录马上开饭").assertIsDisplayed()
        compose.onNodeWithTag("login-phone").assertIsDisplayed()
        compose.onNodeWithTag("login-password").assertIsDisplayed()
        compose.onNode(hasText("我们的温暖厨房", substring = true)).assertDoesNotExist()
        compose.onNode(hasText("Lv.3", substring = true)).assertDoesNotExist()
        compose.onNode(hasText("本地高保真原型", substring = true)).assertDoesNotExist()
    }

    @Test
    fun authenticatedShowsRealKitchenAndAccountActions() {
        val state = AuthUiState(
            isReady = true,
            session = AuthSession("token", "u1", "PUBLICCODE12", "13800000001", "k1"),
            kitchen = KitchenEntity("k1", "u1", "我的厨房", "PRIVATE"),
        )
        compose.setContent { EatTheme { AuthGate(state, RecordingActions()) } }

        compose.onNodeWithText("我的厨房").assertIsDisplayed()
        compose.onNodeWithText("PUBLICCODE12", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("account-list").performScrollToNode(hasText("退出登录"))
        compose.onNodeWithText("修改密码").assertIsDisplayed()
        compose.onNodeWithText("退出登录").assertIsDisplayed()
        compose.onNode(hasText("我们的温暖厨房", substring = true)).assertDoesNotExist()
        compose.onNode(hasText("Lv.3", substring = true)).assertDoesNotExist()
    }

    @Test
    fun recoveryCodeAppearsBeforeAccountHome() {
        val state = AuthUiState(
            isReady = true,
            session = AuthSession("token", "u1", "PUBLICCODE12", "13800000001", "k1"),
            oneTimeRecoveryCode = "ONETIMESECRET",
        )
        compose.setContent { EatTheme { AuthGate(state, RecordingActions()) } }

        compose.onNodeWithText("ONETIMESECRET").assertIsDisplayed()
        compose.onNodeWithText("请立即保存恢复码").assertIsDisplayed()
        compose.onNodeWithText("退出登录").assertDoesNotExist()
    }

    @Test
    fun authenticatedUsesProvidedAccountScopedContent() {
        val state = AuthUiState(
            isReady = true,
            session = AuthSession("token", "u1", "PUBLICCODE12", "13800000001", "k1"),
            kitchen = KitchenEntity("k1", "u1", "我的厨房", "PRIVATE"),
        )
        compose.setContent {
            EatTheme {
                AuthGate(state, RecordingActions()) {
                    androidx.compose.material3.Text("账号隔离后的五 Tab")
                }
            }
        }

        compose.onNodeWithText("账号隔离后的五 Tab").assertIsDisplayed()
        compose.onNodeWithText("退出登录").assertDoesNotExist()
    }

    @Test
    fun passwordVisibilityAndLoginSubmissionWork() {
        val actions = RecordingActions()
        compose.setContent { EatTheme { AuthGate(AuthUiState(isReady = true), actions) } }

        compose.onNodeWithContentDescription("显示密码").performClick()
        compose.onNodeWithContentDescription("隐藏密码").assertIsDisplayed()
        compose.onNodeWithTag("login-phone").performTextInput("13800000001")
        compose.onNodeWithTag("login-password").performTextInput("password123")
        compose.onNodeWithTag("login-submit").performClick()

        assertEquals("13800000001" to "password123", actions.login)
    }
}
