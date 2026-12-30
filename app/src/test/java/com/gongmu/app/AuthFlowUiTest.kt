package com.gongmu.app

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.gongmu.app.data.MainViewModel
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AuthFlowUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun editableAt(index: Int) =
        composeRule.onAllNodes(hasSetTextAction())[index]

    @Before
    fun resetAuthState() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("gongmu_demo_store", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        composeRule.runOnUiThread {
            ViewModelProvider(composeRule.activity)[MainViewModel::class.java].logout()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun newPhoneRegistersThenLogsOutAndLogsBackIn() {
        composeRule.onNodeWithText("手机号登录 / 注册").assertIsDisplayed()
        editableAt(0).performTextInput("13900002222")
        composeRule.onNodeWithTag("auth_agree_checkbox").performClick()
        composeRule.onNodeWithTag("auth_send_code").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("输入验证码").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_fill_demo_code").performClick()
        composeRule.onNodeWithTag("auth_verify").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("完善资料，开始造梦").assertIsDisplayed()
        editableAt(0).performTextInput("新作者阿满")
        composeRule.onNodeWithTag("auth_color_2").performClick()
        composeRule.onNodeWithTag("auth_complete").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("我的").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("新作者阿满").onFirst().assertIsDisplayed()
        composeRule.onNodeWithTag("me_tab_creations").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("你还没有发起项目").assertIsDisplayed()

        composeRule.onAllNodes(hasScrollAction()).onFirst()
            .performScrollToNode(hasTestTag("me_logout_button"))
        composeRule.onNodeWithTag("me_logout_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_logout_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("手机号登录 / 注册").assertIsDisplayed()

        editableAt(0).performTextInput("13900002222")
        composeRule.onNodeWithTag("auth_agree_checkbox").performClick()
        composeRule.onNodeWithTag("auth_send_code").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_fill_demo_code").performClick()
        composeRule.onNodeWithTag("auth_verify").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("我的").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("新作者阿满").onFirst().assertIsDisplayed()
        composeRule.onNodeWithTag("me_tab_creations").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("你还没有发起项目").assertIsDisplayed()
    }
}
