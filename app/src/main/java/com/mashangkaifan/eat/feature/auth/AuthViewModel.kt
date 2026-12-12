package com.mashangkaifan.eat.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mashangkaifan.eat.data.auth.AuthException
import com.mashangkaifan.eat.data.auth.AuthRepository
import com.mashangkaifan.eat.data.auth.AuthSession
import com.mashangkaifan.eat.data.local.KitchenEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val isReady: Boolean = false,
    val session: AuthSession? = null,
    val kitchen: KitchenEntity? = null,
    val isWorking: Boolean = false,
    val errorMessage: String? = null,
    val oneTimeRecoveryCode: String? = null,
    val noticeMessage: String? = null,
)

interface AuthActions {
    fun login(phone: String, password: String)
    fun register(phone: String, nickname: String, password: String, passwordConfirm: String)
    fun recover(phone: String, recoveryCode: String, newPassword: String, passwordConfirm: String)
    fun changePassword(oldPassword: String, newPassword: String, passwordConfirm: String)
    fun logout()
    fun acknowledgeRecoveryCode()
    fun clearError()
}

private data class AuthOperation(
    val isWorking: Boolean = false,
    val errorMessage: String? = null,
    val oneTimeRecoveryCode: String? = null,
    val noticeMessage: String? = null,
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val repository: AuthRepository,
) : ViewModel(), AuthActions {
    private val operation = MutableStateFlow(AuthOperation())

    val state: StateFlow<AuthUiState> = combine(
        repository.session,
        repository.observeDefaultKitchen(),
        operation,
    ) { session, kitchen, current ->
        AuthUiState(
            isReady = true,
            session = session,
            kitchen = kitchen,
            isWorking = current.isWorking,
            errorMessage = current.errorMessage,
            oneTimeRecoveryCode = current.oneTimeRecoveryCode,
            noticeMessage = current.noticeMessage,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AuthUiState())

    override fun login(phone: String, password: String) = launchRequest {
        repository.login(phone, password)
        AuthOperation(noticeMessage = "登录成功")
    }

    override fun register(phone: String, nickname: String, password: String, passwordConfirm: String) = launchRequest {
        val result = repository.register(phone, nickname, password, passwordConfirm)
        AuthOperation(
            oneTimeRecoveryCode = result.recoveryCode,
            noticeMessage = "注册成功，默认厨房已创建",
        )
    }

    override fun recover(phone: String, recoveryCode: String, newPassword: String, passwordConfirm: String) = launchRequest {
        val rotated = repository.recover(phone, recoveryCode, newPassword, passwordConfirm)
        AuthOperation(
            oneTimeRecoveryCode = rotated,
            noticeMessage = "密码已重置，请保存新恢复码并用新密码登录",
        )
    }

    override fun changePassword(oldPassword: String, newPassword: String, passwordConfirm: String) = launchRequest {
        repository.changePassword(oldPassword, newPassword, passwordConfirm)
        AuthOperation(noticeMessage = "密码已修改，请使用新密码登录")
    }

    override fun logout() = launchRequest {
        repository.logout()
        AuthOperation(noticeMessage = "已退出登录")
    }

    override fun acknowledgeRecoveryCode() {
        operation.update { it.copy(oneTimeRecoveryCode = null) }
    }

    override fun clearError() {
        operation.update { it.copy(errorMessage = null) }
    }

    private fun launchRequest(block: suspend () -> AuthOperation) {
        viewModelScope.launch {
            operation.update { it.copy(isWorking = true, errorMessage = null) }
            try {
                operation.value = block().copy(isWorking = false)
            } catch (error: AuthException) {
                operation.update { it.copy(isWorking = false, errorMessage = error.message) }
            } catch (_: Exception) {
                operation.update { it.copy(isWorking = false, errorMessage = "操作失败，请稍后重试") }
            }
        }
    }
}
