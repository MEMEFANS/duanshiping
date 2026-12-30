package com.gongmu.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.gongmu.app.data.OperationResult
import com.gongmu.app.data.SeedData
import com.gongmu.app.data.remote.RemoteDeletionRequest
import com.gongmu.app.data.remote.RemoteSessionInfo
import com.gongmu.app.ui.screens.MeScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RemoteAccountSettingsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun remoteAccountEntryOpensExportSessionsAndDeletionFlow() {
        val data = SeedData.seed()
        var exported = false
        var deletionRequested = 0

        composeRule.setContent {
            MeScreen(
                data = data,
                initialTab = "orders",
                onSelectTab = {},
                onSearch = {},
                onOpenProject = {},
                onOpenManage = {},
                onOpenCreate = {},
                onToggleFavorite = {},
                onUpdateProfile = { _, _, _ -> OperationResult.Success(Unit) },
                onResetData = {},
                onLogout = {},
                isDemoAccount = false,
                onExportAccountData = {
                    exported = true
                    OperationResult.Success("{\"formatVersion\":1,\"exportedAt\":\"2026-01-01T00:00:00.000Z\"}")
                },
                onLoadSessions = {
                    OperationResult.Success(
                        listOf(
                            RemoteSessionInfo("ses_ui_current", "Android 测试设备", 1_767_000_000_000L, 1_767_000_100_000L, 1_769_000_000_000L, true),
                            RemoteSessionInfo("ses_ui_other", "另一台平板", 1_767_000_000_000L, 1_767_000_100_000L, 1_769_000_000_000L, false),
                        ),
                    )
                },
                onRevokeSession = { OperationResult.Success(Unit) },
                onRequestDeletion = {
                    deletionRequested++
                    OperationResult.Success(RemoteDeletionRequest(true, "account_delete", "mock", 300, 60, "123456"))
                },
                onConfirmDeletion = { OperationResult.Success(Unit) },
            )
        }
        composeRule.waitForIdle()

        // The remote-only account entry exists on Me and opens the account dialog.
        composeRule.onAllNodes(hasScrollAction()).onFirst()
            .performScrollToNode(hasTestTag("me_account_settings_button"))
        composeRule.onNodeWithTag("me_account_settings_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("account_settings_dialog").assertExists()
        composeRule.onNodeWithText("导出我的数据").assertExists()
        composeRule.onNodeWithTag("account_export_button").assertExists()

        // Export button calls back into the ViewModel and reports success.
        composeRule.onNodeWithTag("account_export_button").performClick()
        composeRule.waitForIdle()
        assertTrue("export callback should be invoked", exported)
        composeRule.onNodeWithTag("account_export_message").assertExists()

        // Sessions are loaded through the callback and shown in the dialog.
        composeRule.onAllNodes(hasScrollAction()).onLast()
            .performScrollToNode(hasTestTag("session_ses_ui_other"))
        composeRule.onNodeWithTag("session_ses_ui_current").assertExists()
        composeRule.onNodeWithTag("session_ses_ui_other").assertExists()
        composeRule.onNodeWithText("当前设备").assertExists()

        // Deletion needs the explicit warning confirmation before requesting an OTP.
        composeRule.onAllNodes(hasScrollAction()).onLast()
            .performScrollToNode(hasTestTag("account_delete_button"))
        composeRule.onNodeWithTag("account_delete_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("确认注销账号？").assertExists()
        composeRule.onNodeWithTag("account_delete_continue_button").performClick()
        composeRule.waitForIdle()
        assertTrue("deletion OTP should be requested after confirmation", deletionRequested == 1)
        composeRule.onAllNodes(hasScrollAction()).onLast()
            .performScrollToNode(hasText("开发/测试环境验证码：123456", substring = true))
        composeRule.onNodeWithText("开发/测试环境验证码：123456", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("account_delete_code_input").assertExists()
        composeRule.onNodeWithTag("account_delete_confirm_button").assertExists()
    }
}
