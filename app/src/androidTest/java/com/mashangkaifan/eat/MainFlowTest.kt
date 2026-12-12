package com.mashangkaifan.eat

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class MainFlowTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

    @Test fun fivePrimaryDestinationsAreReachable() {
        composeRule.onNodeWithTag("nav-订单").performClick()
        composeRule.onNodeWithText("厨房订单").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-发现").performClick()
        composeRule.onNodeWithText("探索发现").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-消息").performClick()
        composeRule.onNodeWithText("全部已读").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-我的").performClick()
        composeRule.onNodeWithText("我的厨房").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-菜谱").performClick()
        composeRule.onNodeWithText("马上开饭").assertIsDisplayed()
    }

    @Test fun recipeToOrderCreatesOrderAndClearsCart() {
        composeRule.onNodeWithTag("home-list").performScrollToNode(hasTestTag("add-r1"))
        composeRule.onNodeWithTag("add-r1").performClick()
        composeRule.onNodeWithText("去下单").performClick()
        composeRule.onNodeWithText("提交订单").performClick()
        composeRule.onNodeWithText("厨房订单").assertIsDisplayed()
        composeRule.onNodeWithText("ORD-1002").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-菜谱").performClick()
        composeRule.onNodeWithTag("basket-bar").assertDoesNotExist()
    }
}
