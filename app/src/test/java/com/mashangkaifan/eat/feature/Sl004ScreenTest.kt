package com.mashangkaifan.eat.feature

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.mashangkaifan.eat.data.social.*
import com.mashangkaifan.eat.data.AppUiState
import com.mashangkaifan.eat.data.Order
import com.mashangkaifan.eat.feature.orders.OrdersScreen
import com.mashangkaifan.eat.feature.contacts.ContactsScreen
import com.mashangkaifan.eat.feature.gathering.GatheringDetailScreen
import com.mashangkaifan.eat.feature.gathering.GatheringsScreen
import com.mashangkaifan.eat.feature.social.SocialActions
import com.mashangkaifan.eat.ui.components.AppBottomBar
import com.mashangkaifan.eat.ui.navigation.AppDestination
import com.mashangkaifan.eat.ui.theme.EatTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class RecordingSocialActions : SocialActions {
    var searched = ""; var createdTitle = ""; var joined = ""; var refreshes = 0
    override fun search(publicCode: String) { searched = publicCode }
    override fun sendRequest(publicCode: String) = Unit
    override fun accept(contactId: String) = Unit
    override fun reject(contactId: String) = Unit
    override fun createGathering(title: String, inviteeIds: List<String>, visibility: String) { createdTitle = title }
    override fun updateGathering(gatheringId: String, title: String, visibility: String) = Unit
    override fun join(inviteCode: String) { joined = inviteCode }
    override fun leave(gatheringId: String) = Unit
    override fun end(gatheringId: String) = Unit
    override fun refresh() { refreshes += 1 }
    override fun clearError() = Unit
}

private fun testGathering() = Gathering("g1", "host", "k1", "周末家庭聚餐", "PRIVATE", "ACTIVE", "", "", "",
    listOf(GatheringMember("host", "HOSTCODE", "主人", "HOST", "ACTIVE"),
        GatheringMember("me", "MECODE", "我", "PARTICIPANT", "ACTIVE")))

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Sl004ScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun contactsSearchWorksWithoutChatEntry() {
        val actions = RecordingSocialActions()
        val state = SocialUiState(contacts=listOf(Contact("c1","u1","CODE","朋友","ACCEPTED","CONTACT")))
        compose.setContent { EatTheme { ContactsScreen(state, actions, onGatherings={}) } }
        compose.onNodeWithTag("contact-search").performTextInput("ABCDEFGHJKLM")
        compose.onNodeWithText("搜索").performClick()
        assertEquals("ABCDEFGHJKLM", actions.searched)
        assertEquals(1, actions.refreshes)
        compose.onNodeWithText("朋友").assertIsDisplayed()
        compose.onNodeWithText("发消息").assertDoesNotExist()
    }

    @Test fun gatheringCreationValidatesTitleAndUsesAcceptedContacts() {
        val actions = RecordingSocialActions()
        val state = SocialUiState(contacts=listOf(Contact("c1","u1","CODE","朋友","ACCEPTED","CONTACT"),
            Contact("c2","u2","CODE2","待确认","PENDING","OUTGOING")))
        compose.setContent { EatTheme { GatheringsScreen(state, actions, onBack={}, onGathering={}) } }
        compose.onNodeWithTag("create-gathering").assertIsNotEnabled()
        compose.onNodeWithTag("gathering-title").performTextInput("周五一起吃饭")
        compose.onNodeWithTag("create-gathering").performClick()
        assertEquals("周五一起吃饭", actions.createdTitle)
        compose.onNodeWithText("待确认").assertDoesNotExist()
    }

    @Test fun participantCannotManageAndCanEnterGathering() {
        var entered = ""
        compose.setContent { EatTheme { GatheringDetailScreen(testGathering(), "me", onBack={},
            onEnter={ entered=it }, onLeave={}, onEnd={}, onQr=null) } }
        compose.onNodeWithText("结束聚会").assertDoesNotExist()
        compose.onNodeWithText("邀请码", substring=true).assertDoesNotExist()
        compose.onNodeWithText("进入点菜").performClick()
        assertEquals("g1", entered)
    }


    @Test fun gatheringOrdersShowSubmittersAndRespectRoleAndReadOnly() {
        val orders = listOf(
            Order("o1", emptyList(), "now", "ACCEPTED", "b1", 1, "1000", "user-a", "g1", "成员 A"),
            Order("o2", emptyList(), "now", "ACCEPTED", "b2", 1, "1001", "user-b", "g1", "成员 B"),
        )
        val ui = mutableStateOf(AppUiState(ownerId="host", gatheringId="g1", orders=orders, canManageOrders=true))
        compose.setContent { EatTheme { OrdersScreen(ui.value, RecordingAppActions(), onGoHome={}) } }
        compose.onNodeWithText("成员 A", substring=true).assertExists()
        compose.onNodeWithText("出餐").assertExists()
        compose.runOnUiThread { ui.value = ui.value.copy(ownerId="user-a", canManageOrders=false, isSourceReadOnly=true) }
        compose.onNodeWithText("出餐").assertDoesNotExist()
        compose.onNodeWithText("按本批再次点菜").assertDoesNotExist()
    }

    @Test fun bottomBarUsesContactsInsteadOfMessages() {
        compose.setContent { EatTheme { AppBottomBar(AppDestination.Contacts) {} } }
        compose.onNodeWithTag("nav-联系人").assertIsDisplayed()
        compose.onNodeWithTag("nav-消息").assertDoesNotExist()
    }
}
