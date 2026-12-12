package com.mashangkaifan.eat.data.social

import androidx.room.withTransaction
import com.mashangkaifan.eat.data.auth.AuthSession
import com.mashangkaifan.eat.data.auth.SessionStore
import com.mashangkaifan.eat.data.local.*
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*

private data class SocialTransient(val searchResult: ContactSearchResult? = null,
    val isLoading: Boolean = false, val errorMessage: String? = null)

@Singleton
class SocialRepository @Inject constructor(
    private val api: SocialApi,
    private val sessionStore: SessionStore,
    private val database: EatDatabase,
) {
    private val transient = MutableStateFlow(SocialTransient())
    private val codeRegex = Regex("^[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{12}$")

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(): Flow<SocialUiState> = sessionStore.session.flatMapLatest { session ->
        transient.update { it.copy(searchResult=null, errorMessage=null, isLoading=false) }
        if (session == null) flowOf(SocialUiState())
        else combine(
            database.socialDao().observeContacts(session.userId),
            database.socialDao().observeGatherings(session.userId),
            database.socialDao().observeAllMembers(session.userId),
            transient,
        ) { contacts, gatherings, members, ui ->
            SocialUiState(
                contacts = contacts.map { it.toDomain() },
                gatherings = gatherings.map { gathering -> gathering.toDomain(members.filter { it.gatheringId == gathering.id }) },
                searchResult = ui.searchResult, isLoading = ui.isLoading, errorMessage = ui.errorMessage,
            )
        }
    }

    fun setTransientError(message: String) { transient.update { it.copy(errorMessage = message, isLoading = false) } }
    fun clearTransientError() { transient.update { it.copy(errorMessage = null) } }
    private suspend fun session(): AuthSession = sessionStore.current() ?: throw IllegalStateException("需要登录后继续")
    private fun cleanCode(value: String): String {
        val code = value.trim().uppercase()
        require(codeRegex.matches(code)) { "用户或聚会标识码格式无效" }
        return code
    }

    suspend fun search(publicCode: String): ContactSearchResult? {
        val result = api.search(session().token, ApiPublicCodeWrite(cleanCode(publicCode))).toDomain()
        transient.update { it.copy(searchResult = result, errorMessage = null) }
        return result
    }
    suspend fun sendRequest(publicCode: String) { api.sendRequest(session().token, ApiPublicCodeWrite(cleanCode(publicCode))); refresh() }
    suspend fun accept(contactId: String) { api.accept(session().token, contactId); refresh() }
    suspend fun reject(contactId: String) { api.reject(session().token, contactId); refresh() }

    suspend fun createGathering(title: String, inviteeIds: List<String>, visibility: String): Gathering {
        val cleanTitle = title.trim(); require(cleanTitle.length in 1..80) { "聚会标题需为 1～80 字" }
        require(visibility in setOf("PRIVATE", "CONTACTS", "PUBLIC")) { "聚会公开范围无效" }
        val result = api.createGathering(session().token, ApiGatheringWrite(cleanTitle, inviteeIds.distinct(), visibility)).toDomain()
        refresh(); return result
    }
    suspend fun updateGathering(gatheringId: String, title: String, visibility: String) {
        val cleanTitle = title.trim(); require(cleanTitle.length in 1..80) { "聚会标题需为 1～80 字" }
        require(visibility in setOf("PRIVATE", "CONTACTS", "PUBLIC")) { "聚会公开范围无效" }
        api.updateGathering(session().token, gatheringId, ApiGatheringPatch(cleanTitle, visibility)); refresh()
    }
    suspend fun join(inviteCode: String): Gathering {
        val result = api.join(session().token, ApiInviteWrite(cleanCode(inviteCode))).toDomain(); refresh(); return result
    }
    suspend fun leave(gatheringId: String) { api.leave(session().token, gatheringId); refresh() }
    suspend fun end(gatheringId: String) { api.end(session().token, gatheringId); refresh() }

    suspend fun refresh() {
        val current = sessionStore.current() ?: return
        transient.update { it.copy(isLoading = true) }
        try {
            val remoteContacts = api.contacts(current.token).items
            val remoteGatherings = api.gatherings(current.token).items
            val contacts = remoteContacts.map { it.toEntity(current.userId) }
            val gatherings = remoteGatherings.map { it.toEntity(current.userId) }
            val members = remoteGatherings.flatMap { gathering -> gathering.members.map { it.toEntity(current.userId, gathering.id) } }
            database.withTransaction {
                database.socialDao().replaceContacts(current.userId, contacts)
                database.socialDao().replaceGatherings(current.userId, gatherings, members)
            }
            transient.update { it.copy(isLoading = false, errorMessage = null) }
        } catch (error: Exception) {
            transient.update { it.copy(isLoading = false) }
            throw error
        }
    }
}

private fun ApiPublicUser.toDomain() = ContactSearchResult(userId, publicCode, nickname)
private fun ApiContact.toDomain() = Contact(id, userId, publicCode, nickname, status, direction)
private fun ApiContact.toEntity(ownerId: String) = ContactEntity(ownerId, id, userId, publicCode, nickname, status, direction)
private fun ContactEntity.toDomain() = Contact(id, userId, publicCode, nickname, status, direction)
private fun ApiGatheringMember.toDomain() = GatheringMember(userId, publicCode, nickname, role, status)
private fun ApiGatheringMember.toEntity(ownerId: String, gatheringId: String) = GatheringMemberEntity(ownerId, gatheringId, userId, publicCode, nickname, role, status)
private fun GatheringMemberEntity.toDomain() = GatheringMember(userId, publicCode, nickname, role, status)
private fun ApiGathering.toDomain() = Gathering(id, hostId, kitchenId, title, visibility, status, inviteCode, startsAt, endsAt, members.map { it.toDomain() })
private fun ApiGathering.toEntity(ownerId: String) = GatheringEntity(ownerId, id, hostId, kitchenId, title, visibility, status, inviteCode, startsAt, endsAt)
private fun GatheringEntity.toDomain(members: List<GatheringMemberEntity>) = Gathering(id, hostId, kitchenId, title, visibility, status, inviteCode, startsAt, endsAt, members.map { it.toDomain() })
