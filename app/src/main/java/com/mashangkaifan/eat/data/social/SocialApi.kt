package com.mashangkaifan.eat.data.social

import kotlinx.serialization.Serializable
import retrofit2.http.*

@Serializable data class ApiPublicUser(val userId: String, val publicCode: String, val nickname: String = "")
@Serializable data class ApiContact(val id: String, val userId: String, val publicCode: String,
    val nickname: String = "", val status: String, val direction: String)
@Serializable data class ApiContactList(val items: List<ApiContact> = emptyList())
@Serializable data class ApiPublicCodeWrite(val publicCode: String)
@Serializable data class ApiGatheringMember(val userId: String, val publicCode: String = "",
    val nickname: String = "", val role: String, val status: String)
@Serializable data class ApiGathering(val id: String, val hostId: String, val kitchenId: String, val title: String,
    val visibility: String = "PRIVATE", val status: String = "ACTIVE", val inviteCode: String = "",
    val startsAt: String = "", val endsAt: String = "", val members: List<ApiGatheringMember> = emptyList())
@Serializable data class ApiGatheringList(val items: List<ApiGathering> = emptyList())
@Serializable data class ApiGatheringWrite(val title: String, val inviteeIds: List<String>, val visibility: String)
@Serializable data class ApiInviteWrite(val inviteCode: String)
@Serializable data class ApiGatheringPatch(val title: String, val visibility: String)
@Serializable data class ApiDeleteResponse(val deleted: Boolean = true)

interface SocialApi {
    @POST("api/eat/contacts/search") suspend fun search(@Header("Authorization") token: String, @Body body: ApiPublicCodeWrite): ApiPublicUser
    @POST("api/eat/contacts/requests") suspend fun sendRequest(@Header("Authorization") token: String, @Body body: ApiPublicCodeWrite): ApiContact
    @GET("api/eat/contacts") suspend fun contacts(@Header("Authorization") token: String): ApiContactList
    @POST("api/eat/contacts/requests/{id}/accept") suspend fun accept(@Header("Authorization") token: String, @Path("id") id: String): ApiContact
    @POST("api/eat/contacts/requests/{id}/reject") suspend fun reject(@Header("Authorization") token: String, @Path("id") id: String): ApiDeleteResponse
    @GET("api/eat/gatherings") suspend fun gatherings(@Header("Authorization") token: String): ApiGatheringList
    @POST("api/eat/gatherings") suspend fun createGathering(@Header("Authorization") token: String, @Body body: ApiGatheringWrite): ApiGathering
    @PATCH("api/eat/gatherings/{id}") suspend fun updateGathering(@Header("Authorization") token: String, @Path("id") id: String, @Body body: ApiGatheringPatch): ApiGathering
    @POST("api/eat/gatherings/join") suspend fun join(@Header("Authorization") token: String, @Body body: ApiInviteWrite): ApiGathering
    @POST("api/eat/gatherings/{id}/leave") suspend fun leave(@Header("Authorization") token: String, @Path("id") id: String): ApiGathering
    @POST("api/eat/gatherings/{id}/end") suspend fun end(@Header("Authorization") token: String, @Path("id") id: String): ApiGathering
}
