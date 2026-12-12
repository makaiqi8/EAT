package com.mashangkaifan.eat.data.auth

import androidx.room.withTransaction
import com.mashangkaifan.eat.data.UserPreferencesRepository
import com.mashangkaifan.eat.data.local.EatDatabase
import com.mashangkaifan.eat.data.local.KitchenEntity
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import retrofit2.HttpException

class AuthRepository(
    private val api: AuthApi,
    private val sessionStore: SessionStore,
    private val database: EatDatabase,
    private val preferences: UserPreferencesRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    val session: Flow<AuthSession?> = sessionStore.session

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDefaultKitchen(): Flow<KitchenEntity?> = session.flatMapLatest { current ->
        if (current == null) flowOf(null) else database.kitchenDao().observeById(current.defaultKitchenId)
    }

    suspend fun register(
        phone: String,
        nickname: String,
        password: String,
        passwordConfirm: String,
    ): AuthResult = withContext(ioDispatcher) {
        val normalized = normalizePhone(phone)
        validatePassword(password, passwordConfirm)
        val response = request("注册失败，请检查手机号是否已注册或输入是否有误") {
            api.register(RegisterRequest(normalized, nickname.trim(), password, passwordConfirm))
        }
        val session = AuthSession(
            token = response.token,
            userId = response.user.id,
            publicCode = response.user.publicCode,
            phone = response.user.phone ?: normalized,
            defaultKitchenId = response.defaultKitchen.id,
        )
        persistSession(session, response.defaultKitchen)
        AuthResult(session, response.recoveryCode)
    }

    suspend fun login(phone: String, password: String): AuthResult = withContext(ioDispatcher) {
        val normalized = normalizePhone(phone)
        val auth = request("手机号或密码错误") {
            api.login(LoginRequest(normalized, password = password))
        }
        val kitchens = request("默认厨房读取失败，请稍后重试") {
            api.kitchens(auth.token)
        }
        val kitchen = kitchens.items.firstOrNull { it.ownerId == auth.record.id }
            ?: kitchens.items.firstOrNull()
            ?: throw AuthException("账号未找到默认厨房，请联系管理员")
        val session = AuthSession(
            token = auth.token,
            userId = auth.record.id,
            publicCode = auth.record.publicCode,
            phone = normalized,
            defaultKitchenId = kitchen.id,
        )
        persistSession(session, kitchen)
        AuthResult(session)
    }

    suspend fun recover(
        phone: String,
        recoveryCode: String,
        newPassword: String,
        passwordConfirm: String,
    ): String = withContext(ioDispatcher) {
        val normalized = normalizePhone(phone)
        validatePassword(newPassword, passwordConfirm)
        val exchange = request("恢复码无效或已过期") {
            api.exchangeRecoveryCode(RecoveryExchangeRequest(normalized, recoveryCode.trim()))
        }
        request("重置令牌无效或已过期，请重新使用恢复码") {
            api.confirmPasswordReset(PasswordResetRequest(exchange.resetToken, newPassword, passwordConfirm))
        }
        clearPrivateState()
        exchange.newRecoveryCode
    }

    suspend fun changePassword(
        oldPassword: String,
        newPassword: String,
        passwordConfirm: String,
    ) = withContext(ioDispatcher) {
        val current = sessionStore.current() ?: throw AuthException("登录状态已失效，请重新登录")
        validatePassword(newPassword, passwordConfirm)
        request("旧密码或新密码输入有误") {
            api.changePassword(
                userId = current.userId,
                token = current.token,
                request = ChangePasswordRequest(oldPassword, newPassword, passwordConfirm),
            )
        }
        clearPrivateState()
    }

    suspend fun logout() = withContext(ioDispatcher) {
        clearPrivateState()
    }

    private suspend fun persistSession(session: AuthSession, kitchen: ApiKitchen) {
        val previous = sessionStore.current()
        if (previous != null && previous.userId != session.userId) {
            sessionStore.clear()
        }
        database.withTransaction {
            if (previous != null && previous.userId != session.userId) {
                database.kitchenDao().deleteByOwner(previous.userId)
            }
            database.kitchenDao().upsert(
                KitchenEntity(
                    id = kitchen.id,
                    ownerId = kitchen.ownerId,
                    name = kitchen.name,
                    visibility = kitchen.visibility,
                ),
            )
        }
        preferences.setCurrentKitchenId(kitchen.id)
        sessionStore.save(session)
    }

    private suspend fun clearPrivateState() {
        val current = sessionStore.current()
        sessionStore.clear()
        if (current != null) {
            database.kitchenDao().deleteByOwner(current.userId)
        }
        preferences.clearCurrentKitchenId()
    }

    private suspend fun <T> request(invalidMessage: String, block: suspend () -> T): T {
        return try {
            block()
        } catch (error: AuthException) {
            throw error
        } catch (error: HttpException) {
            val message = when (error.code()) {
                400 -> invalidMessage
                401 -> "登录状态已失效，请重新登录"
                403 -> "没有权限执行此操作"
                404 -> "请求的内容不存在"
                429 -> "操作过于频繁，请稍后重试"
                in 500..599 -> "服务暂时不可用，请稍后重试"
                else -> "请求失败，请稍后重试"
            }
            throw AuthException(message)
        } catch (_: IOException) {
            throw AuthException("无法连接本地服务，请确认后端已启动")
        }
    }

    private fun normalizePhone(raw: String): String {
        var value = raw.trim().replace(Regex("[\\s()\\-]"), "")
        if (value.startsWith("+86")) {
            value = value.substring(3)
        } else if (value.startsWith("0086")) {
            value = value.substring(4)
        }
        if (value.startsWith("+")) value = value.substring(1)
        if (!Regex("^[0-9]{5,15}$").matches(value)) throw AuthException("手机号格式无效")
        return value
    }

    private fun validatePassword(password: String, confirmation: String) {
        if (password.length !in 10..71 || password != confirmation) {
            throw AuthException("密码需为 10～71 个字符，且两次输入一致")
        }
    }
}
