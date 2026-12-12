package com.mashangkaifan.eat.data

data class AccountScope(
    val ownerId: String,
    val kitchenId: String,
    val gatheringId: String = "",
)

val LegacyDemoScope = AccountScope(ownerId = "legacy-demo", kitchenId = "kitchen-family")
