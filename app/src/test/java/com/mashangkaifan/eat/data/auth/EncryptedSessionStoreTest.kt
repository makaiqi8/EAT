package com.mashangkaifan.eat.data.auth

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EncryptedSessionStoreTest {
    companion object {
        @JvmStatic
        @BeforeClass
        fun installKeyStoreProvider() = FakeAndroidKeyStore.install()
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val preferencesName = "test_auth_session"
    private val session = AuthSession(
        token = "sensitive-token-value",
        userId = "u1",
        publicCode = "PUBLICCODE12",
        phone = "13800000001",
        defaultKitchenId = "k1",
    )

    @Test
    fun sessionSurvivesRecreationWithoutPlaintextToken() = runTest {
        context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE).edit().clear().commit()
        val store = EncryptedSessionStore(context, preferencesName)
        store.save(session)

        val recreated = EncryptedSessionStore(context, preferencesName)
        assertEquals(session, recreated.current())
        assertEquals(session, recreated.session.first())

        val preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        val payload = preferences.getString("payload", null)
        assertNotNull(payload)
        assertFalse(payload!!.contains(session.token))
        assertFalse(payload.contains(session.phone))
        assertNull(preferences.getString("token", null))
        assertNull(preferences.getString("password", null))
        assertNull(preferences.getString("recoveryCode", null))
    }

    @Test
    fun clearRemovesEncryptedPayloadAndState() = runTest {
        val store = EncryptedSessionStore(context, preferencesName)
        store.save(session)
        store.clear()

        assertNull(store.current())
        assertNull(store.session.first())
        assertNull(context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE).getString("payload", null))
    }
}
