package com.flowers.app.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.flowers.app.ui.lia.LiaJadeSpace
import com.flowers.app.ui.lia.LiaSpaceChat
import com.flowers.app.ui.theme.FlowersTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class LiaJadeSpaceTest {
    @Test
    fun historyOpensOnDemandAndSelectsTheRequestedConversation() = runComposeUiTest {
        val chat = LiaSpaceChat("Орхідея Мія", "Зелений кінчик", 42, plantId = 15)
        var opened: LiaSpaceChat? = null
        var started = false
        setContent {
            FlowersTheme {
                LiaJadeSpace(listOf(chat), onNewChat = { started = true }, onOpenChat = { opened = it })
            }
        }

        onNodeWithTag("lia_jade_touch").assertIsDisplayed()
        onNodeWithTag("lia_space_new_chat").performClick()
        runOnIdle { assertTrue(started) }
        onNodeWithText(chat.title).assertDoesNotExist()
        onNodeWithTag("lia_space_history").performClick()
        onNodeWithTag("lia_space_history_list").assertIsDisplayed()
        onNodeWithText(chat.title).performClick()
        runOnIdle { assertEquals(chat, opened) }
    }
}
