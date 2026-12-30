package com.gongmu.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.ViewModelProvider
import com.gongmu.app.data.DEMO_PHONE
import com.gongmu.app.data.DEMO_SMS_CODE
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
class SupportFlowUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun editableAt(index: Int) =
        composeRule.onAllNodes(hasSetTextAction())[index]

    @Before
    fun signInDemoAccount() {
        composeRule.runOnUiThread {
            val vm = ViewModelProvider(composeRule.activity)[MainViewModel::class.java]
            vm.logout()
            vm.verifyPhoneCode(DEMO_PHONE, DEMO_SMS_CODE)
            vm.resetDemoData()
            vm.resetOperationsData()
            vm.logout()
            vm.verifyPhoneCode(DEMO_PHONE, DEMO_SMS_CODE)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("看剧").assertExists()
    }

    @Test
    fun homeToDetailToSupportToMyOrders() {
        composeRule.onAllNodesWithText("雾隐长安").onFirst().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("支持这个项目").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("选择一份心意，让故事继续生长。").assertIsDisplayed()

        composeRule.onNodeWithText("下一步 · ¥69").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("确认你的支持").assertIsDisplayed()

        composeRule.onNodeWithText("确认支持 ¥69").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("支持成功", substring = true).assertIsDisplayed()

        composeRule.onNodeWithText("查看我的支持").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("支持记录").assertIsDisplayed()
        composeRule.onAllNodesWithText("提灯人").onFirst().assertIsDisplayed()
    }

    @Test
    fun discoverSearchFavoriteAndOpenFavoritesTab() {
        composeRule.onNodeWithContentDescription("发现").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("discover_search").performTextInput("猫")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("合租室友是只猫").assertIsDisplayed()
        composeRule.onNodeWithText("雾隐长安").assertDoesNotExist()

        composeRule.onAllNodesWithContentDescription("收藏").onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("取消收藏").onFirst().assertExists()

        composeRule.onNodeWithContentDescription("我的").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("me_tab_favorites").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("我的心愿单").assertIsDisplayed()
        composeRule.onNodeWithText("合租室友是只猫").assertIsDisplayed()
    }

    @Test
    fun creatorCanPublishAProgressUpdate() {
        composeRule.onNodeWithContentDescription("创作").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_todo_shortcut").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("项目工作台").assertIsDisplayed()

        composeRule.onNodeWithTag("manage_update_title")
            .performScrollTo()
            .performTextInput("先导片分镜完成")
        composeRule.onNodeWithTag("manage_update_content")
            .performScrollTo()
            .performTextInput("这周完成了先导片的全部四十个镜头分镜，下周开始生成动态画面。")
        composeRule.onNodeWithTag("manage_publish_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("先导片分镜完成")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun creatorCanCreateAndPublishANewProject() {
        composeRule.onNodeWithContentDescription("创作").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("发起新众筹").performClick()
        composeRule.waitForIdle()

        editableAt(0)
            .performScrollTo()
            .performTextInput("我的第一场众筹")
        editableAt(1)
            .performScrollTo()
            .performTextInput("一个关于告别与重逢的温柔故事。")
        composeRule.onNodeWithText("都市奇谈").performScrollTo().performClick()
        composeRule.onNodeWithText("# 悬疑").performScrollTo().performClick()
        editableAt(2)
            .performScrollTo()
            .performTextInput("这是一个关于城市里普通人的温柔奇谈：主人公在深夜收到一封来自未来的信，决定踏上寻找寄信人的旅程。")
        editableAt(3)
            .performScrollTo()
            .performTextInput("我想把这个故事拍给每一个还在等待回信的人，谢谢你的支持。")

        composeRule.onNodeWithText("下一步：众筹计划").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("设定目标，", substring = true).assertExists()

        composeRule.onNodeWithText("下一步：确认发布").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("create_agreement")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("确认发布众筹").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("项目工作台").assertIsDisplayed()
        composeRule.onNodeWithText("我的第一场众筹").assertIsDisplayed()
    }

    @Test
    fun watchFeedLikesAShowAndSwipesToTheNextClip() {
        composeRule.onNodeWithContentDescription("看剧").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("1 / 16").assertIsDisplayed()
        composeRule.onAllNodesWithText("子时起雾 · 古风悬疑").onFirst().assertExists()

        composeRule.onAllNodes(hasTestTag("watch_progress")).onFirst().performTouchInput {
            click(Offset(width * 0.9f, height / 2f))
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("这一次，换我们把长安的灯点亮。").onFirst().assertExists()

        composeRule.onAllNodesWithContentDescription("喜欢《雾隐长安》").onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("取消喜欢《雾隐长安》").onFirst().assertExists()

        composeRule.onNodeWithTag("watch_pager").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2 / 16").assertIsDisplayed()
        composeRule.onAllNodesWithText("宇宙尽头的日落 · 科幻治愈").onFirst().assertExists()
    }

    @Test
    fun projectDetailWatchButtonOpensTheMatchingClip() {
        composeRule.onAllNodesWithText("雾隐长安").onFirst().performClick()
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("看先导片").onFirst().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1 / 16").assertIsDisplayed()
        composeRule.onAllNodesWithText("子时起雾 · 古风悬疑").onFirst().assertExists()
    }
}
