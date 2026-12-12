package com.mashangkaifan.eat.data.auth

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mashangkaifan.eat.data.UserPreferencesRepository
import com.mashangkaifan.eat.data.local.EatDatabase
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

private class FakeSessionStore : SessionStore {
    private val mutableSession = MutableStateFlow<AuthSession?>(null)
    override val session = mutableSession
    override suspend fun current(): AuthSession? = mutableSession.value
    override suspend fun save(session: AuthSession) { mutableSession.value = session }
    override suspend fun clear() { mutableSession.value = null }
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AuthRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var database: EatDatabase
    private lateinit var preferences: UserPreferencesRepository
    private lateinit var store: FakeSessionStore
    private lateinit var repository: AuthRepository
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, EatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dataStore = PreferenceDataStoreFactory.create(
            produceFile = { java.io.File(context.filesDir, "auth-test-${UUID.randomUUID()}.preferences_pb") },
        )
        preferences = UserPreferencesRepository(dataStore)
        store = FakeSessionStore()
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json; charset=utf-8".toMediaType()))
            .build()
        repository = AuthRepository(
            api = retrofit.create(AuthApi::class.java),
            sessionStore = store,
            database = database,
            preferences = preferences,
            ioDispatcher = UnconfinedTestDispatcher(),
        )
    }

    @After
    fun tearDown() {
        database.close()
        server.shutdown()
    }

    @Test
    fun registerSavesSessionAndDefaultKitchenButNotRecoveryCode() = runTest {
        server.enqueue(MockResponse().setResponseCode(201).setBody(
            """{"token":"register-token","user":{"id":"u1","publicCode":"PUBLICCODE12","phone":"13800000001"},"defaultKitchen":{"id":"k1","name":"我的厨房","ownerId":"u1","visibility":"PRIVATE"},"recoveryCode":"ONETIMESECRET"}"""
        ))

        val result = repository.register("138-0000-0001", "家人", "password123", "password123")

        assertEquals("ONETIMESECRET", result.recoveryCode)
        assertEquals(AuthSession("register-token", "u1", "PUBLICCODE12", "13800000001", "k1"), store.current())
        val kitchen = database.kitchenDao().observeById("k1").first()
        assertEquals("我的厨房", kitchen?.name)
        assertEquals("u1", kitchen?.ownerId)
        assertEquals("k1", preferences.currentKitchenId.first())
        assertFalse(store.current()!!.toString().contains("ONETIMESECRET"))
        val request = server.takeRequest()
        assertEquals("/api/eat/auth/register", request.path)
        val body = json.parseToJsonElement(request.body.readUtf8()).jsonObject
        assertEquals("13800000001", body.getValue("phone").jsonPrimitive.content)
        assertEquals("家人", body.getValue("nickname").jsonPrimitive.content)
    }

    @Test
    fun loginFetchesKitchenAndLogoutClearsPrivateState() = runTest {
        enqueueLoginAndKitchen()

        val result = repository.login("13800000001", "password123")
        assertEquals("login-token", result.session.token)
        assertEquals("k1", result.session.defaultKitchenId)
        assertEquals("k1", database.kitchenDao().observeById("k1").first()?.id)
        server.takeRequest()
        val kitchenRequest = server.takeRequest()
        assertEquals("login-token", kitchenRequest.getHeader("Authorization"))

        repository.logout()
        assertNull(store.current())
        assertNull(database.kitchenDao().observeById("k1").first())
        assertEquals("", preferences.currentKitchenId.first())
    }

    @Test
    fun recoveryUsesOfficialConfirmAndClearsOldSession() = runTest {
        enqueueLoginAndKitchen()
        repository.login("13800000001", "password123")
        server.takeRequest()
        server.takeRequest()
        server.enqueue(MockResponse().setBody("""{"resetToken":"official-reset-token","newRecoveryCode":"ROTATEDCODE"}"""))
        server.enqueue(MockResponse().setResponseCode(204))

        val rotated = repository.recover("13800000001", "OLDCODE", "newpassword123", "newpassword123")

        assertEquals("ROTATEDCODE", rotated)
        assertNull(store.current())
        val exchange = server.takeRequest()
        assertEquals("/api/eat/auth/recovery-token", exchange.path)
        val confirm = server.takeRequest()
        assertEquals("/api/collections/users/confirm-password-reset", confirm.path)
        val body = json.parseToJsonElement(confirm.body.readUtf8()).jsonObject
        assertEquals("official-reset-token", body.getValue("token").jsonPrimitive.content)
        assertEquals("newpassword123", body.getValue("password").jsonPrimitive.content)
    }

    @Test
    fun changePasswordSendsOldPasswordAndClearsInvalidSession() = runTest {
        enqueueLoginAndKitchen()
        repository.login("13800000001", "password123")
        server.takeRequest()
        server.takeRequest()
        server.enqueue(MockResponse().setBody("""{"id":"u1","publicCode":"PUBLICCODE12"}"""))

        repository.changePassword("password123", "newpassword123", "newpassword123")

        val request = server.takeRequest()
        assertEquals("/api/collections/users/records/u1", request.path)
        val body = json.parseToJsonElement(request.body.readUtf8()).jsonObject
        assertEquals("password123", body.getValue("oldPassword").jsonPrimitive.content)
        assertEquals("newpassword123", body.getValue("password").jsonPrimitive.content)
        assertNull(store.current())
    }

    @Test
    fun loginPrefersOwnedDefaultKitchenAmongMemberships() = runTest {
        server.enqueue(MockResponse().setBody("""{"token":"login-token","record":{"id":"u1","publicCode":"PUBLICCODE12"}}"""))
        server.enqueue(MockResponse().setBody(
            """{"totalItems":2,"items":[{"id":"member-kitchen","name":"加入的厨房","ownerId":"other","visibility":"PRIVATE"},{"id":"owned-kitchen","name":"我的厨房","ownerId":"u1","visibility":"PRIVATE"}]}"""
        ))

        val result = repository.login("13800000001", "password123")

        assertEquals("owned-kitchen", result.session.defaultKitchenId)
        server.takeRequest()
        assertEquals("/api/eat/kitchens?perPage=50", server.takeRequest().path)
    }

    @Test
    fun loginSecondAccountReplacesFirstAccountPrivateCache() = runTest {
        enqueueLoginAndKitchen()
        repository.login("13800000001", "password123")
        server.takeRequest()
        server.takeRequest()
        server.enqueue(MockResponse().setBody("""{"token":"token-b","record":{"id":"u2","publicCode":"PUBLICCODE22"}}"""))
        server.enqueue(MockResponse().setBody("""{"totalItems":1,"items":[{"id":"k2","name":"B 的厨房","ownerId":"u2","visibility":"PRIVATE"}]}"""))

        val result = repository.login("13800000002", "password456")

        assertEquals("u2", result.session.userId)
        assertEquals("token-b", store.current()?.token)
        assertNull(database.kitchenDao().observeById("k1").first())
        assertEquals("B 的厨房", database.kitchenDao().observeById("k2").first()?.name)
        assertEquals("k2", preferences.currentKitchenId.first())
    }

    @Test
    fun invalidPasswordMapsToSafeError() = runTest {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"message":"server implementation detail"}"""))
        try {
            repository.login("13800000001", "wrong-password")
            fail("Expected AuthException")
        } catch (error: AuthException) {
            assertEquals("手机号或密码错误", error.message)
            assertFalse(error.message!!.contains("wrong-password"))
            assertFalse(error.message!!.contains("implementation detail"))
        }
        assertNull(store.current())
    }

    @Test
    fun networkFailureHasActionableLocalMessage() = runTest {
        server.shutdown()
        try {
            repository.login("13800000001", "password123")
            fail("Expected AuthException")
        } catch (error: AuthException) {
            assertEquals("无法连接本地服务，请确认后端已启动", error.message)
        }
    }

    private fun enqueueLoginAndKitchen() {
        server.enqueue(MockResponse().setBody(
            """{"token":"login-token","record":{"id":"u1","publicCode":"PUBLICCODE12"}}"""
        ))
        server.enqueue(MockResponse().setBody(
            """{"page":1,"perPage":50,"totalItems":1,"totalPages":1,"items":[{"id":"k1","name":"我的厨房","ownerId":"u1","visibility":"PRIVATE"}]}"""
        ))
    }
}
