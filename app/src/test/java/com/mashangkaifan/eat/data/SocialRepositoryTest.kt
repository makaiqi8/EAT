package com.mashangkaifan.eat.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mashangkaifan.eat.data.auth.AuthSession
import com.mashangkaifan.eat.data.local.EatDatabase
import com.mashangkaifan.eat.data.social.*
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private suspend inline fun <reified T : Throwable> assertFailsWith(crossinline block: suspend () -> Unit): T {
    try { block() } catch (error: Throwable) {
        if (error is T) return error
        throw error
    }
    throw AssertionError("Expected ${T::class.java.name}")
}

private class FakeSocialApi : SocialApi {
    val contacts = mutableListOf<ApiContact>()
    val gatherings = mutableListOf<ApiGathering>()
    var error: Exception? = null
    var userId = "host"
    private fun check() { error?.let { throw it } }
    override suspend fun search(token: String, body: ApiPublicCodeWrite): ApiPublicUser { check(); return ApiPublicUser("guest", body.publicCode, "朋友") }
    override suspend fun sendRequest(token: String, body: ApiPublicCodeWrite): ApiContact {
        check(); val item = ApiContact("c1", "guest", body.publicCode, "朋友", "PENDING", "OUTGOING"); contacts += item; return item
    }
    override suspend fun contacts(token: String): ApiContactList { check(); return ApiContactList(contacts.toList()) }
    override suspend fun accept(token: String, id: String): ApiContact {
        check(); val updated = contacts.first { it.id == id }.copy(status="ACCEPTED", direction="CONTACT"); contacts.replaceAll { if (it.id == id) updated else it }; return updated
    }
    override suspend fun reject(token: String, id: String): ApiDeleteResponse { check(); contacts.removeAll { it.id == id }; return ApiDeleteResponse() }
    override suspend fun gatherings(token: String): ApiGatheringList { check(); return ApiGatheringList(gatherings.toList()) }
    override suspend fun createGathering(token: String, body: ApiGatheringWrite): ApiGathering {
        check(); val members = listOf(ApiGatheringMember(userId, "HOSTCODE", "主人", "HOST", "ACTIVE")) + body.inviteeIds.map { ApiGatheringMember(it, "GUESTCODE", "朋友", "PARTICIPANT", "ACTIVE") }
        val item = ApiGathering("g${gatherings.size+1}", userId, "kitchen-host", body.title, body.visibility, "ACTIVE", "ABCDEFGHJKLM", "now", "", members)
        gatherings += item; return item
    }
    override suspend fun updateGathering(token: String, id: String, body: ApiGatheringPatch): ApiGathering {
        check(); val updated = gatherings.first { it.id == id }.copy(title=body.title, visibility=body.visibility); gatherings.replaceAll { if (it.id == id) updated else it }; return updated
    }
    override suspend fun join(token: String, body: ApiInviteWrite): ApiGathering {
        check(); val current = gatherings.first { it.inviteCode == body.inviteCode }; val updated = current.copy(members=current.members + ApiGatheringMember(userId, "GUESTCODE", "朋友", "PARTICIPANT", "ACTIVE")); gatherings.replaceAll { if (it.id == current.id) updated else it }; return updated
    }
    override suspend fun leave(token: String, id: String): ApiGathering {
        check(); val current = gatherings.first { it.id == id }; val updated = current.copy(members=current.members.map { if (it.userId == userId) it.copy(status="LEFT") else it }); gatherings.replaceAll { if (it.id == id) updated else it }; return updated
    }
    override suspend fun end(token: String, id: String): ApiGathering {
        check(); val updated = gatherings.first { it.id == id }.copy(status="ENDED", endsAt="later"); gatherings.replaceAll { if (it.id == id) updated else it }; return updated
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SocialRepositoryTest {
    private lateinit var database: EatDatabase
    private lateinit var session: FakeSessionStore
    private lateinit var api: FakeSocialApi
    private lateinit var repository: SocialRepository

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, EatDatabase::class.java).allowMainThreadQueries().build()
        session = FakeSessionStore(); api = FakeSocialApi(); repository = SocialRepository(api, session, database)
    }
    @After fun tearDown() = database.close()
    private suspend fun login(id: String) { session.save(AuthSession("token", id, "CODE", "", "kitchen-$id")); api.userId = id }

    @Test fun acceptedContactSurvivesOfflineRefreshWithoutPhoneColumn() = runTest {
        login("host")
        api.contacts += ApiContact("c1", "guest", "GUESTCODE", "朋友", "ACCEPTED", "CONTACT")
        repository.refresh()
        api.error = IOException("offline")
        assertFailsWith<IOException> { repository.refresh() }
        val state = repository.observe().first { it.contacts.isNotEmpty() }
        assertEquals("朋友", state.contacts.single().nickname)
        database.openHelper.readableDatabase.query("SELECT * FROM contacts").use { assertEquals(-1, it.getColumnIndex("phone")) }
    }

    @Test fun switchingAccountsOnlyExposesOwnCachedContacts() = runTest {
        login("host"); api.contacts += ApiContact("c1", "guest", "GUESTCODE", "朋友", "ACCEPTED", "CONTACT"); repository.refresh()
        repository.search("ABCDEFGHJKLM")
        login("other"); api.contacts.clear(); repository.refresh()
        assertTrue(repository.observe().first().contacts.isEmpty())
        assertNull(repository.observe().first().searchResult)
        login("host")
        assertEquals("朋友", repository.observe().first { it.contacts.isNotEmpty() }.contacts.single().nickname)
    }

    @Test fun gatheringCreateUpdateJoinLeaveAndEndUseRoomCache() = runTest {
        login("host")
        val created = repository.createGathering("周末聚餐", emptyList(), "PRIVATE")
        repository.updateGathering(created.id, "家庭聚餐", "CONTACTS")
        assertEquals("家庭聚餐", repository.observe().first { it.gatherings.isNotEmpty() }.gatherings.single().title)
        login("guest"); repository.join(created.inviteCode)
        assertEquals(2, repository.observe().first { it.gatherings.isNotEmpty() }.gatherings.single().members.size)
        repository.leave(created.id)
        assertEquals("LEFT", repository.observe().first { it.gatherings.isNotEmpty() }.gatherings.single().members.single { it.userId == "guest" }.status)
        login("host"); repository.end(created.id)
        assertEquals("ENDED", repository.observe().first { it.gatherings.isNotEmpty() }.gatherings.single().status)
    }

    @Test fun searchRequestAcceptAndValidation() = runTest {
        login("host")
        assertEquals("朋友", repository.search("ABCDEFGHJKLM")?.nickname)
        repository.sendRequest("ABCDEFGHJKLM"); repository.accept("c1")
        assertEquals("ACCEPTED", repository.observe().first { it.contacts.isNotEmpty() }.contacts.single().status)
        assertFailsWith<IllegalArgumentException> { repository.search("bad") }
    }
}
