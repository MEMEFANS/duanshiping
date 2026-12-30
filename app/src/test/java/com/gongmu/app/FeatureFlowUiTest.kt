package com.gongmu.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import com.gongmu.app.data.CreateProjectInput
import com.gongmu.app.data.CreateTierInput
import com.gongmu.app.data.DEMO_PHONE
import com.gongmu.app.data.DEMO_SMS_CODE
import com.gongmu.app.data.MainViewModel
import com.gongmu.app.data.OperationResult
import com.gongmu.app.data.REVIEW_APPROVED
import com.gongmu.app.data.REPORT_RESOLVED
import com.gongmu.app.data.REPORT_PENDING
import com.gongmu.app.data.isProjectPublished
import com.gongmu.app.data.seedCommentLikes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
class FeatureFlowUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun vm(): MainViewModel =
        ViewModelProvider(composeRule.activity)[MainViewModel::class.java]

    @Before
    fun resetToCleanDemoAccount() {
        composeRule.runOnUiThread {
            val viewModel = vm()
            viewModel.logout()
            viewModel.verifyPhoneCode(DEMO_PHONE, DEMO_SMS_CODE)
            viewModel.resetDemoData()
            viewModel.resetOperationsData()
            viewModel.logout()
            viewModel.verifyPhoneCode(DEMO_PHONE, DEMO_SMS_CODE)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("看剧").assertExists()
    }

    @Test
    fun watchNextEpisodePickerFollowAndResumeFromHistory() {
        composeRule.onNodeWithContentDescription("看剧").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1 / 16").assertIsDisplayed()

        composeRule.onAllNodes(hasTestTag("watch_next_episode")).onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("9 / 16").assertIsDisplayed()
        composeRule.onAllNodesWithText("雾中来客 · 古风悬疑").onFirst().assertExists()

        composeRule.onAllNodesWithContentDescription("追剧《雾隐长安》").onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("取消追剧《雾隐长安》").onFirst().assertExists()
        var followed = false
        composeRule.runOnUiThread { followed = "wu-yin-chang-an" in vm().extras.value.followedSlugs }
        assertTrue(followed)

        composeRule.onAllNodes(hasTestTag("watch_episodes")).onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("选集 ·《雾隐长安》").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_watch_fog").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1 / 16").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("我的").performClick()
        composeRule.waitForIdle()
        composeRule.runOnUiThread { vm().recordWatch("watch_fog", 4_800) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("me_tab_history").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("继续观看").assertIsDisplayed()
        composeRule.onNodeWithTag("history_watch_fog").performScrollTo()
        composeRule.waitForIdle()
        var historyPosition = -1L
        composeRule.runOnUiThread {
            historyPosition = vm().extras.value.watchHistory.firstOrNull { it.clipId == "watch_fog" }?.positionMs ?: -1L
        }
        assertEquals(4_800L, historyPosition)
        composeRule.onAllNodesWithText("已看 00:04 / 00:12").onFirst().assertExists()
        composeRule.onNodeWithText("我追的剧").assertExists()
        composeRule.onNodeWithTag("followed_watch_wu-yin-chang-an").performScrollTo().assertExists()

        composeRule.onNodeWithTag("history_watch_fog").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1 / 16").assertIsDisplayed()
        composeRule.onAllNodesWithText("雾里没有鬼，只有不愿被忘记的人。").onFirst().assertExists()
    }

    @Test
    fun creatorProfileShowsWorksAndFollowsPersistently() {
        composeRule.onAllNodesWithText("雾隐长安").onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_creator").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("TA 的故事").assertExists()
        composeRule.onNodeWithTag("creator_follow_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("已关注 · 点击取消").assertExists()
        var creatorId = ""
        composeRule.runOnUiThread {
            creatorId = vm().data.value.projects.first { it.slug == "wu-yin-chang-an" }.creatorId
            assertTrue(creatorId in vm().extras.value.followedCreatorIds)
        }
        composeRule.onNodeWithTag("creator_work_wu-yin-chang-an")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("项目详情").assertExists()
        assertTrue(creatorId.isNotBlank())
    }

    @Test
    fun notificationCenterMarksAllReadAndOpensProject() {
        composeRule.onNodeWithTag("topbar_notifications").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("消息通知").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("2 条未读 · 共 3 条").assertIsDisplayed()

        composeRule.onAllNodesWithText("全部已读").onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("共 3 条通知").assertIsDisplayed()
        var allRead = false
        composeRule.runOnUiThread { allRead = vm().extras.value.notifications.all { it.read } }
        assertTrue(allRead)

        composeRule.onNodeWithTag("notification_seed_update").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("项目详情").assertExists()
    }

    @Test
    fun commentLikeAndReplyWorkFromProjectDetail() {
        composeRule.onAllNodesWithText("雾隐长安").onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("留言").performScrollTo().performClick()
        composeRule.waitForIdle()

        var projectId = ""
        var commentId = ""
        var baseLikes = 0
        composeRule.runOnUiThread {
            val project = vm().data.value.projects.first { it.slug == "wu-yin-chang-an" }
            projectId = project.id
            commentId = project.comments.first().id
            baseLikes = seedCommentLikes(commentId)
        }

        composeRule.onNodeWithTag("comment_like_$commentId")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.runOnUiThread {
            assertTrue(commentId in vm().extras.value.likedCommentIds)
            assertEquals(baseLikes + 1, vm().ops.value.commentLikeCounts[commentId])
        }
        composeRule.onAllNodesWithContentDescription("取消点赞").onFirst().assertExists()

        composeRule.onNodeWithTag("comment_reply_$commentId")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reply_input")
            .performScrollTo()
            .performTextInput("这个回复真不错")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reply_send")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("这个回复真不错").onFirst().assertExists()
        var replyCount = 0
        composeRule.runOnUiThread {
            replyCount = vm().ops.value.commentReplies.count {
                it.projectId == projectId && it.parentCommentId == commentId
            }
        }
        assertEquals(1, replyCount)
    }

    @Test
    fun adminApprovesSubmissionHandlesReportAndPublishesHomeConfig() {
        val title = "后台审核测试项目"
        var projectId = ""
        composeRule.runOnUiThread {
            val result = vm().createProject(testProjectInput(title))
            assertTrue(result is OperationResult.Success)
            projectId = (result as OperationResult.Success).value.id
            assertFalse(isProjectPublished(projectId, vm().ops.value.projectReviews))
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("我的").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollAction()).onFirst()
            .performScrollToNode(hasTestTag("me_admin_button"))
        composeRule.onNodeWithTag("me_admin_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("本地管理后台").assertIsDisplayed()
        composeRule.onNodeWithText(title).assertExists()

        composeRule.onNodeWithTag("admin_review_approve_$projectId").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("没有待审核的项目").assertExists()
        var approved = false
        composeRule.runOnUiThread {
            approved = vm().ops.value.projectReviews[projectId]?.status == REVIEW_APPROVED &&
                isProjectPublished(projectId, vm().ops.value.projectReviews)
        }
        assertTrue(approved)

        composeRule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(0)
        composeRule.onAllNodesWithText("运营配置").onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_announcement_input")
            .performScrollTo()
            .performTextReplacement("今晚八点更新先导片")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_save_announcement")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_feature_p_sunset")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        var announcement = ""
        var featured = ""
        composeRule.runOnUiThread {
            announcement = vm().ops.value.announcement
            featured = vm().ops.value.featuredProjectId
        }
        assertEquals("今晚八点更新先导片", announcement)
        assertEquals("p_sunset", featured)

        var reportId = ""
        composeRule.runOnUiThread {
            val report = vm().submitReport("p_fog", "侵权 / 抄袭", "UI 测试举报")
            assertTrue(report is OperationResult.Success)
            reportId = (report as OperationResult.Success).value.id
            assertEquals(REPORT_PENDING, vm().ops.value.reports.first().status)
        }
        composeRule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(0)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("举报处理", substring = true).onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("举报原因：侵权 / 抄袭").assertExists()
        composeRule.onNodeWithTag("admin_report_resolve_$reportId")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        var resolved = false
        composeRule.runOnUiThread {
            resolved = vm().ops.value.reports.first { it.id == reportId }.status == REPORT_RESOLVED
        }
        assertTrue(resolved)

        composeRule.onAllNodesWithContentDescription("返回").onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("首页").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(2)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("今晚八点更新先导片").assertIsDisplayed()
    }

    private fun testProjectInput(title: String) = CreateProjectInput(
        title = title,
        tagline = "一个用来测试审核流程的故事。",
        genre = "都市奇谈",
        genres = listOf("都市奇谈", "都市", "温情"),
        synopsis = "这是一个用于自动化测试的完整故事梗概，长度超过三十个字符，确保创建项目时能通过所有必填校验。",
        cover = "midnight-letter",
        goal = 3000,
        endAt = System.currentTimeMillis() + 14L * 86_400_000L,
        episodeCount = 6,
        duration = "5–7 分钟 / 集",
        tools = listOf("Midjourney", "Suno"),
        creatorNote = "这是一段写给支持者的创作者的话，用来验证审核流程。",
        tiers = listOf(
            CreateTierInput(
                title = "抢先看票",
                description = "项目成功后解锁全季高清成片。",
                price = 39,
                limit = null,
                estimatedDelivery = "众筹成功后 60 天内",
                perks = listOf("全季高清成片抢先看", "片尾感谢名单"),
            ),
        ),
    )
}
