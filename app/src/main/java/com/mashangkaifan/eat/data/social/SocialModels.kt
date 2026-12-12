package com.mashangkaifan.eat.data.social

data class Contact(val id: String, val userId: String, val publicCode: String,
    val nickname: String, val status: String, val direction: String)
data class ContactSearchResult(val userId: String, val publicCode: String, val nickname: String)
data class GatheringMember(val userId: String, val publicCode: String, val nickname: String,
    val role: String, val status: String)
data class Gathering(val id: String, val hostId: String, val kitchenId: String, val title: String,
    val visibility: String, val status: String, val inviteCode: String,
    val startsAt: String, val endsAt: String, val members: List<GatheringMember>)
data class SocialUiState(val contacts: List<Contact> = emptyList(),
    val gatherings: List<Gathering> = emptyList(), val searchResult: ContactSearchResult? = null,
    val isLoading: Boolean = false, val errorMessage: String? = null)
