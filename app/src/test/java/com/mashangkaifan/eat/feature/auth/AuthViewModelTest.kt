package com.mashangkaifan.eat.feature.auth

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mashangkaifan.eat.data.UserPreferencesRepository
import com.mashangkaifan.eat.data.auth.AuthApi
import com.mashangkaifan.eat.data.auth.AuthRepository
import com.mashangkaifan.eat.data.auth.AuthSession
import com.mashangkaifan.eat.data.auth.SessionStore
import com.mashangkaifan.eat.data.local.EatDatabase
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

private class ViewModelSessionStore : SessionStore {
    private val mutableSession = MutableStateFlow<AuthSession?>(null)
    override val session = mutableSession
    override suspend fun current() = mutableSession.value
    override suspend fun save(session: AuthSession) { mutableSession.value = session }
    override suspend fun clear() { mutableSession.value = null }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AuthViewModelTest {
    private val json = Json { ignoreUnknownKeys = true }
    private lateinit var server: MockWebServer
    private lateinit var database: EatDatabase
    private lateinit var viewModel: AuthViewModel

    @Before
    fun setUp() {
        val mainDispatcher = StandardTestDispatcher()
        Dispatchers.setMain(mainDispatcher)
        server = MockWebServer().apply { start() }
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, EatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val preferences = UserPreferencesRepository(PreferenceDataStoreFactory.create(
            produceFile = { java.io.File(context.filesDir, "vm-${UUID.randomUUID()}.preferences_pb") },
        ))
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        val repository = AuthRepository(
            retrofit.create(AuthApi::class.java),
            ViewModelSessionStore(),
            database,
            preferences,
            UnconfinedTestDispatcher(mainDispatcher.scheduler),
        )
        viewModel = AuthViewModel(repository)
    }

    @After
    fun tearDown() {
        database.close()
        server.shutdown()
        Dispatchers.resetMain()
    }

    @Test
    fun registerShowsRecoveryCodeUntilAcknowledged() = runTest {
        server.enqueue(MockResponse().setResponseCode(201).setBody(
            """{"token":"token","user":{"id":"u1","publicCode":"PUBLICCODE12","phone":"13800000001"},"defaultKitchen":{"id":"k1","name":"我的厨房","ownerId":"u1","visibility":"PRIVATE"},"recoveryCode":"ONETIMESECRET"}"""
        ))
        viewModel.state.first { it.isReady }

        viewModel.register("13800000001", "家人", "password123", "password123")
        viewModel.state.first { it.oneTimeRecoveryCode != null }

        assertEquals("ONETIMESECRET", viewModel.state.value.oneTimeRecoveryCode)
        assertEquals("u1", viewModel.state.value.session?.userId)
        viewModel.acknowledgeRecoveryCode()
        viewModel.state.first { it.oneTimeRecoveryCode == null && it.session != null }
        assertNull(viewModel.state.value.oneTimeRecoveryCode)
        assertNull(viewModel.state.value.session?.let { it.toString().takeIf { value -> value.contains("ONETIMESECRET") } })
    }

    @Test
    fun failedLoginShowsSafeErrorWithoutOpeningAccount() = runTest {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"message":"internal detail"}"""))
        viewModel.state.first { it.isReady }

        viewModel.login("13800000001", "wrong-password")
        viewModel.state.first { it.errorMessage != null }

        assertEquals("手机号或密码错误", viewModel.state.value.errorMessage)
        assertNull(viewModel.state.value.session)
        assertEquals(false, viewModel.state.value.isWorking)
    }

    @Test
    fun logoutClearsSessionAndKitchen() = runTest {
        server.enqueue(MockResponse().setBody("""{"token":"token","record":{"id":"u1","publicCode":"PUBLICCODE12"}}"""))
        server.enqueue(MockResponse().setBody("""{"totalItems":1,"items":[{"id":"k1","name":"我的厨房","ownerId":"u1","visibility":"PRIVATE"}]}"""))
        viewModel.state.first { it.isReady }
        viewModel.login("13800000001", "password123")
        viewModel.state.first { it.kitchen != null }
        assertEquals("k1", viewModel.state.value.kitchen?.id)

        viewModel.logout()
        viewModel.state.first { it.session == null && it.kitchen == null && !it.isWorking }

        assertNull(viewModel.state.value.session)
        assertNull(viewModel.state.value.kitchen)
    }
}
