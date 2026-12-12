package com.mashangkaifan.eat.data.auth

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class AuthSession(
    val token: String,
    val userId: String,
    val publicCode: String,
    val phone: String,
    val defaultKitchenId: String,
)

data class AuthResult(
    val session: AuthSession,
    val recoveryCode: String? = null,
)

class AuthException(message: String) : Exception(message)

@Serializable
data class RegisterRequest(
    val phone: String,
    val nickname: String,
    val password: String,
    val passwordConfirm: String,
)

@Serializable
data class LoginRequest(
    val identity: String,
    val identityField: String = "username",
    val password: String,
)

@Serializable
data class RecoveryExchangeRequest(
    val phone: String,
    val recoveryCode: String,
)

@Serializable
data class PasswordResetRequest(
    val token: String,
    val password: String,
    val passwordConfirm: String,
)

@Serializable
data class ChangePasswordRequest(
    val oldPassword: String,
    val password: String,
    val passwordConfirm: String,
)

@Serializable
data class ApiUser(
    val id: String,
    val publicCode: String,
    val phone: String? = null,
)

@Serializable
data class ApiAuthRecord(
    val id: String,
    val publicCode: String,
)

@Serializable
data class ApiKitchen(
    val id: String,
    val name: String,
    val ownerId: String,
    val visibility: String,
)

@Serializable
data class RegisterResponse(
    val token: String,
    val user: ApiUser,
    val defaultKitchen: ApiKitchen,
    val recoveryCode: String,
)

@Serializable
data class LoginResponse(
    val token: String,
    val record: ApiAuthRecord,
)

@Serializable
data class KitchenListResponse(
    val totalItems: Int,
    val items: List<ApiKitchen>,
)

@Serializable
data class RecoveryExchangeResponse(
    val resetToken: String,
    val newRecoveryCode: String,
)

interface AuthApi {
    @POST("api/eat/auth/register")
    suspend fun register(@Body request: RegisterRequest): RegisterResponse

    @POST("api/collections/users/auth-with-password")
    suspend fun login(@Body request: LoginRequest): LoginResponse

    @GET("api/eat/kitchens")
    suspend fun kitchens(
        @Header("Authorization") token: String,
        @Query("perPage") perPage: Int = 50,
    ): KitchenListResponse

    @POST("api/eat/auth/recovery-token")
    suspend fun exchangeRecoveryCode(@Body request: RecoveryExchangeRequest): RecoveryExchangeResponse

    @POST("api/collections/users/confirm-password-reset")
    suspend fun confirmPasswordReset(@Body request: PasswordResetRequest)

    @PATCH("api/collections/users/records/{userId}")
    suspend fun changePassword(
        @Path("userId") userId: String,
        @Header("Authorization") token: String,
        @Body request: ChangePasswordRequest,
    ): ApiAuthRecord
}
