package com.mashangkaifan.eat.data.auth

import android.annotation.SuppressLint
import android.content.Context
import androidx.core.content.edit
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

interface SessionStore {
    val session: Flow<AuthSession?>
    suspend fun current(): AuthSession?
    suspend fun save(session: AuthSession)
    suspend fun clear()
}

@SuppressLint("ApplySharedPref") // Session changes must be durable before returning.
class EncryptedSessionStore(
    context: Context,
    preferencesName: String = "eat_auth_session",
) : SessionStore {
    private val preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
    private val keyAlias = "eat_auth_session_key_$preferencesName"
    private val json = Json { ignoreUnknownKeys = true }
    private val mutableSession = MutableStateFlow(readSession())
    override val session: StateFlow<AuthSession?> = mutableSession.asStateFlow()

    override suspend fun current(): AuthSession? = mutableSession.value

    override suspend fun save(session: AuthSession) {
        val plaintext = json.encodeToString(AuthSession.serializer(), session)
            .toByteArray(StandardCharsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(plaintext)
        val payload = ByteArray(cipher.iv.size + encrypted.size)
        cipher.iv.copyInto(payload)
        encrypted.copyInto(payload, cipher.iv.size)
        val encoded = Base64.encodeToString(payload, Base64.NO_WRAP)
        preferences.edit(commit = true) { putString("payload", encoded) }
        mutableSession.value = session
    }

    override suspend fun clear() {
        preferences.edit(commit = true) { clear() }
        mutableSession.value = null
    }

    private fun readSession(): AuthSession? {
        val encoded = preferences.getString("payload", null) ?: return null
        return runCatching {
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            require(payload.size > 12) { "Invalid encrypted session" }
            val iv = payload.copyOfRange(0, 12)
            val encrypted = payload.copyOfRange(12, payload.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            val plaintext = cipher.doFinal(encrypted).toString(StandardCharsets.UTF_8)
            json.decodeFromString(AuthSession.serializer(), plaintext)
        }.getOrElse {
            preferences.edit(commit = true) { clear() }
            null
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }
}
