package com.gongmu.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.gongmu.app.data.CreateProjectInput
import com.gongmu.app.data.CreateTierInput
import com.gongmu.app.data.AVATAR_COLORS
import com.gongmu.app.data.DEMO_PHONE
import com.gongmu.app.data.DEMO_SMS_CODE
import com.gongmu.app.data.MainViewModel
import com.gongmu.app.data.NOTIF_SHIPPING
import com.gongmu.app.data.NOTIF_SUPPORT
import com.gongmu.app.data.NOTIF_UPDATE
import com.gongmu.app.data.OperationResult
import com.gongmu.app.data.PhoneAuthResult
import com.gongmu.app.data.ProjectStatus
import com.gongmu.app.data.REPORT_PENDING
import com.gongmu.app.data.REPORT_RESOLVED
import com.gongmu.app.data.REVIEW_PENDING
import com.gongmu.app.data.REVIEW_REJECTED
import com.gongmu.app.data.isProjectPublished
import com.gongmu.app.data.seedCommentLikes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class MainViewModelTest {
    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("gongmu_demo_store", 0).edit().clear().commit()
    }

    private fun newViewModel() = MainViewModel(app)

    private fun loggedInDemo(): MainViewModel {
        val vm = MainViewModel(app)
        val result = vm.verifyPhoneCode(DEMO_PHONE, DEMO_SMS_CODE)
        assertTrue(result is OperationResult.Success)
        assertTrue((result as OperationResult.Success).value is PhoneAuthResult.LoggedIn)
        return vm
    }

    private fun minimalInput(
        title: String = "测试新故事",
        goal: Int = 3000,
        price: Int = 39,
        limit: Int? = null,
    ) = CreateProjectInput(
        title = title,
        tagline = "一个用来测试众筹流程的故事。",
        genre = "都市奇谈",
        genres = listOf("都市奇谈", "都市", "温情"),
        synopsis = "这是一个用于自动化测试的完整故事梗概，长度超过三十个字符，确保创建项目时能通过所有必填校验。",
        cover = "midnight-letter",
        goal = goal,
        endAt = System.currentTimeMillis() + 14L * 86_400_000L,
        episodeCount = 6,
        duration = "5–7 分钟 / 集",
        tools = listOf("Midjourney", "Suno"),
        creatorNote = "这是一段写给支持者的创作者的话，用来验证创建项目流程。",
        tiers = listOf(
            CreateTierInput(
                title = "抢先看票",
                description = "项目成功后解锁全季高清成片。",
                price = price,
                limit = limit,
                estimatedDelivery = "众筹成功后 60 天内",
                perks = listOf("全季高清成片抢先看", "片尾感谢名单"),
            ),
        ),
    )

    @Test
    fun phoneVerificationLogsInDemoAccountAndGuardsLoggedOutActions() {
        val vm = newViewModel()
        assertNull(vm.activePhone.value)
        assertTrue(vm.support("p_fog", "t_fog_2") is OperationResult.Failure)
        assertTrue(vm.updateProfile("测试", "@test", "") is OperationResult.Failure)
        assertTrue(vm.verifyPhoneCode(DEMO_PHONE, "000000") is OperationResult.Failure)
        assertTrue(vm.requestVerificationCode("12345") is OperationResult.Failure)

        val auth = vm.verifyPhoneCode(DEMO_PHONE, DEMO_SMS_CODE)
        assertTrue(auth is OperationResult.Success)
        assertTrue((auth as OperationResult.Success).value is PhoneAuthResult.LoggedIn)
        assertEquals(DEMO_PHONE, vm.activePhone.value)

        val data = vm.data.value
        assertEquals(8, data.projects.size)
        assertEquals("林小满", data.user.name)
        assertTrue(data.projects.any { it.creatorId == data.user.id })
        assertTrue(data.orders.isEmpty())
        assertTrue(data.favorites.isEmpty())
    }

    @Test
    fun supportingTierUpdatesProjectOrderAndPersists() {
        val vm = loggedInDemo()
        val before = vm.data.value
        val project = before.projects.first { it.id == "p_fog" }
        val tier = project.tiers.first { it.id == "t_fog_2" }

        val result = vm.support(project.id, tier.id, message = "期待先导片", anonymous = false)

        assertTrue(result is OperationResult.Success)
        val outcome = (result as OperationResult.Success).value
        assertFalse(outcome.reachedGoal)
        assertEquals(69, outcome.order.amount)
        assertEquals("提灯人", outcome.order.tierTitle)
        assertEquals("期待先导片", outcome.order.message)
        assertEquals("已支持", outcome.order.status)

        val after = vm.data.value
        val updated = after.projects.first { it.id == project.id }
        assertEquals(project.raised + 69, updated.raised)
        assertEquals(project.supporters + 1, updated.supporters)
        assertEquals(tier.claimed + 1, updated.tiers.first { it.id == tier.id }.claimed)
        assertEquals(1, after.orders.size)
        assertEquals(outcome.order.orderNo, after.orders.first().orderNo)
        assertEquals("林小满", updated.backers.first().userName)

        val reloaded = loggedInDemo()
        assertEquals(updated.raised, reloaded.data.value.projects.first { it.id == project.id }.raised)
        assertEquals(1, reloaded.data.value.orders.size)
    }

    @Test
    fun anonymousSupportHidesNameAndCustomSupportValidatesMinimum() {
        val vm = loggedInDemo()
        val projectId = "p_sunset"

        val tooSmall = vm.support(projectId, null, amount = 9)
        assertTrue(tooSmall is OperationResult.Failure)

        val custom = vm.support(projectId, null, amount = 25, anonymous = true)
        assertTrue(custom is OperationResult.Success)
        val outcome = (custom as OperationResult.Success).value
        assertEquals("随心支持", outcome.order.tierTitle)
        assertEquals(25, outcome.order.amount)
        assertEquals("匿名支持者", vm.data.value.projects.first { it.id == projectId }.backers.first().userName)
        assertTrue(vm.data.value.orders.first().anonymous)
    }

    @Test
    fun soldOutTierIsRejectedAfterLimitIsReached() {
        val vm = loggedInDemo()
        val created = vm.createProject(minimalInput(limit = 1))
        assertTrue(created is OperationResult.Success)
        val project = (created as OperationResult.Success).value
        val tier = project.tiers.first()

        val first = vm.support(project.id, tier.id)
        val second = vm.support(project.id, tier.id)

        assertTrue(first is OperationResult.Success)
        assertTrue(second is OperationResult.Failure)
        assertEquals("这个档位已经被支持完了，换一个档位试试", (second as OperationResult.Failure).message)
        assertEquals(1, vm.data.value.projects.first { it.id == project.id }.supporters)
        assertEquals(39, vm.data.value.projects.first { it.id == project.id }.raised)
    }

    @Test
    fun reachingGoalAddsPinnedUpdateAndReportsReachedGoal() {
        val vm = loggedInDemo()
        val created = vm.createProject(minimalInput(goal = 3000, price = 3000))
        val project = (created as OperationResult.Success).value

        val result = vm.support(project.id, project.tiers.first().id)

        assertTrue(result is OperationResult.Success)
        val outcome = (result as OperationResult.Success).value
        assertTrue(outcome.reachedGoal)
        val updated = vm.data.value.projects.first { it.id == project.id }
        assertEquals(3000, updated.raised)
        assertTrue(updated.updates.first().pinned)
        assertEquals("我们达成众筹目标了！", updated.updates.first().title)
        assertTrue(vm.data.value.orders.isNotEmpty())
    }

    @Test
    fun createUpdateMilestoneAndCommentFlowWorksForOwnedProject() {
        val vm = loggedInDemo()
        val created = vm.createProject(minimalInput(title = "我的新故事"))
        val project = (created as OperationResult.Success).value
        assertEquals(project.id, vm.data.value.projects.last().id)
        assertEquals(ProjectStatus.CROWDFUNDING, project.status)
        assertEquals(4, project.milestones.size)
        assertEquals(1, project.updates.size)

        val update = vm.addUpdate(project.id, "先导片分镜完成", "这周完成了先导片的全部四十个镜头分镜，下周开始生成动态画面。")
        assertTrue(update is OperationResult.Success)
        assertEquals(2, vm.data.value.projects.first { it.id == project.id }.updates.size)
        assertEquals("先导片分镜完成", vm.data.value.projects.first { it.id == project.id }.updates.first().title)

        val milestoneId = project.milestones.first().id
        val milestone = vm.setMilestoneDone(project.id, milestoneId, true)
        assertTrue(milestone is OperationResult.Success)
        assertTrue(vm.data.value.projects.first { it.id == project.id }.milestones.first().done)

        val comment = vm.addComment(project.id, "期待第一集上线！")
        assertTrue(comment is OperationResult.Success)
        val storedComment = vm.data.value.projects.first { it.id == project.id }.comments.first()
        assertEquals("林小满", storedComment.userName)
        assertFalse(storedComment.isSupporter)
    }

    @Test
    fun nonOwnerCannotUpdateOrManageOtherCreatorProject() {
        val vm = loggedInDemo()

        val update = vm.addUpdate("p_fog", "越权发布进展", "这不是我发起的项目，不应该允许发布这条进展。")
        val milestone = vm.setMilestoneDone("p_fog", "m_fog_3", true)

        assertTrue(update is OperationResult.Failure)
        assertTrue(milestone is OperationResult.Failure)
        assertFalse(vm.data.value.projects.first { it.id == "p_fog" }.milestones.first { it.id == "m_fog_3" }.done)
    }

    @Test
    fun commentingAsNonSupporterThenAfterSupporting() {
        val vm = loggedInDemo()
        val created = vm.createProject(minimalInput())
        val project = (created as OperationResult.Success).value

        val before = (vm.addComment(project.id, "先留个言") as OperationResult.Success).value
        assertFalse(before.isSupporter)
        assertTrue(vm.support(project.id, project.tiers.first().id) is OperationResult.Success)
        val after = (vm.addComment(project.id, "已经支持啦") as OperationResult.Success).value
        assertTrue(after.isSupporter)
        assertEquals(2, vm.data.value.projects.first { it.id == project.id }.comments.size)
    }

    @Test
    fun favoritesProfileAndResetArePersistedLocally() {
        val vm = loggedInDemo()

        assertTrue(vm.toggleFavorite("p_fog"))
        assertTrue("p_fog" in vm.data.value.favorites)
        assertFalse(vm.toggleFavorite("p_fog"))
        assertTrue(vm.toggleFavorite("p_moon"))

        val saved = vm.updateProfile("满月", "小满工作室", "重新介绍一下我自己。")
        assertTrue(saved is OperationResult.Success)
        assertEquals("满月", vm.data.value.user.name)
        assertEquals("@小满工作室", vm.data.value.user.handle)
        assertEquals("满月", vm.data.value.creators.first { it.id == "me" }.name)

        val reloaded = loggedInDemo()
        assertEquals("满月", reloaded.data.value.user.name)
        assertEquals(listOf("p_moon"), reloaded.data.value.favorites)

        vm.support("p_fog", "t_fog_2")
        vm.resetDemoData()
        assertEquals("林小满", vm.data.value.user.name)
        assertTrue(vm.data.value.orders.isEmpty())
        assertTrue(vm.data.value.favorites.isEmpty())
        assertEquals(8, vm.data.value.projects.size)
        assertNotNull(vm.data.value.projects.firstOrNull { it.id == "p_fog" })
    }

    @Test
    fun createProjectRejectsInvalidInputsAndNormalizesHandle() {
        val vm = loggedInDemo()

        assertTrue(vm.createProject(minimalInput(title = "短")) is OperationResult.Failure)
        assertTrue(vm.createProject(minimalInput(goal = 2999)) is OperationResult.Failure)

        val withHandle = vm.updateProfile("小满", "abc", "热爱故事。")
        assertTrue(withHandle is OperationResult.Success)
        assertEquals("@abc", vm.data.value.user.handle)
        assertTrue(vm.updateProfile("x", "@abc", "bio") is OperationResult.Failure)
    }

    @Test
    fun phoneRegistrationCreatesIsolatedPersistentAccountAndCanSwitchBack() {
        val vm = newViewModel()
        val newPhone = "13900001111"

        assertTrue(
            vm.completeRegistration(newPhone, "新作者阿满", AVATAR_COLORS[2]) is OperationResult.Failure,
        )
        val verified = vm.verifyPhoneCode(newPhone, DEMO_SMS_CODE)
        assertTrue(verified is OperationResult.Success)
        assertTrue((verified as OperationResult.Success).value is PhoneAuthResult.NeedsProfile)
        assertNull(vm.activePhone.value)

        val completed = vm.completeRegistration(newPhone, "新作者阿满", AVATAR_COLORS[2])
        assertTrue(completed is OperationResult.Success)
        assertEquals(newPhone, vm.activePhone.value)
        val fresh = vm.data.value
        assertEquals("新作者阿满", fresh.user.name)
        assertEquals(AVATAR_COLORS[2], fresh.user.avatarColor)
        assertTrue(fresh.orders.isEmpty())
        assertTrue(fresh.favorites.isEmpty())
        assertTrue(fresh.projects.none { it.creatorId == fresh.user.id })
        assertEquals("c_demo", fresh.projects.first { it.id == "p_midnight" }.creatorId)
        assertNotNull(fresh.creators.firstOrNull { it.id == "c_demo" })
        assertNotNull(fresh.creators.firstOrNull { it.id == "me" })

        val created = vm.createProject(minimalInput(title = "阿满的新故事"))
        assertTrue(created is OperationResult.Success)
        assertTrue(vm.support("p_fog", "t_fog_1") is OperationResult.Success)
        assertTrue(vm.toggleFavorite("p_sunset"))
        assertEquals(1, vm.data.value.orders.size)
        assertEquals(listOf("p_sunset"), vm.data.value.favorites)

        vm.logout()
        assertNull(vm.activePhone.value)
        val demoAgain = vm.verifyPhoneCode(DEMO_PHONE, DEMO_SMS_CODE)
        assertTrue(demoAgain is OperationResult.Success)
        assertTrue((demoAgain as OperationResult.Success).value is PhoneAuthResult.LoggedIn)
        assertEquals("林小满", vm.data.value.user.name)
        assertTrue(vm.data.value.orders.isEmpty())
        assertTrue(vm.data.value.favorites.isEmpty())
        assertTrue(vm.data.value.projects.none { it.title == "阿满的新故事" })
        assertTrue(
            vm.data.value.projects.any { it.id == "p_midnight" && it.creatorId == vm.data.value.user.id },
        )

        vm.logout()
        val newAgain = vm.verifyPhoneCode(newPhone, DEMO_SMS_CODE)
        assertTrue(newAgain is OperationResult.Success)
        assertTrue((newAgain as OperationResult.Success).value is PhoneAuthResult.LoggedIn)
        assertEquals("新作者阿满", vm.data.value.user.name)
        assertEquals(1, vm.data.value.orders.size)
        assertEquals(listOf("p_sunset"), vm.data.value.favorites)
        assertTrue(vm.data.value.projects.any { it.title == "阿满的新故事" })

        val restored = MainViewModel(app)
        assertEquals(newPhone, restored.activePhone.value)
        assertEquals("新作者阿满", restored.data.value.user.name)
        assertEquals(1, restored.data.value.orders.size)
    }

    @Test
    fun phoneRegistrationValidatesInputsAndRejectsDuplicates() {
        val vm = newViewModel()

        assertTrue(vm.requestVerificationCode("12345") is OperationResult.Failure)
        assertTrue(vm.requestVerificationCode("12800138000") is OperationResult.Failure)
        val requested = vm.requestVerificationCode("13912345678")
        assertTrue(requested is OperationResult.Success)
        assertEquals(DEMO_SMS_CODE, (requested as OperationResult.Success).value)

        assertTrue(vm.verifyPhoneCode("13912345678", "654321") is OperationResult.Failure)
        assertTrue(
            vm.completeRegistration("13912345678", "张三", AVATAR_COLORS.first()) is OperationResult.Failure,
        )
        val verified = vm.verifyPhoneCode("13912345678", DEMO_SMS_CODE)
        assertTrue(verified is OperationResult.Success)
        assertTrue((verified as OperationResult.Success).value is PhoneAuthResult.NeedsProfile)

        assertTrue(vm.completeRegistration("13912345678", "张", AVATAR_COLORS.first()) is OperationResult.Failure)
        assertTrue(vm.completeRegistration("13912345678", "张三", "#000000") is OperationResult.Failure)
        assertTrue(vm.completeRegistration("13912345678", "张三", AVATAR_COLORS.first()) is OperationResult.Success)

        vm.logout()
        val existing = vm.verifyPhoneCode("13912345678", DEMO_SMS_CODE)
        assertTrue(existing is OperationResult.Success)
        assertTrue((existing as OperationResult.Success).value is PhoneAuthResult.LoggedIn)
        assertTrue(vm.completeRegistration("13912345678", "另一个名字", AVATAR_COLORS[1]) is OperationResult.Failure)
    }

    @Test
    fun watchHistoryFollowAndCreatorFollowPersistPerAccount() {
        val vm = loggedInDemo()
        vm.recordWatch("watch_fog", 4_800)
        vm.recordWatch("watch_sunset", 2_100)
        assertEquals(listOf("watch_sunset", "watch_fog"), vm.extras.value.watchHistory.map { it.clipId })
        assertEquals(4_800L, vm.extras.value.watchHistory.first { it.clipId == "watch_fog" }.positionMs)

        vm.recordWatch("watch_fog", 12_000)
        vm.recordWatch("watch_fog", 300)
        assertEquals(
            "A completed episode must not rewind when the 12s sample loops",
            12_000L,
            vm.extras.value.watchHistory.first { it.clipId == "watch_fog" }.positionMs,
        )

        assertTrue(vm.toggleFollowSeries("wu-yin-chang-an"))
        assertTrue("wu-yin-chang-an" in vm.extras.value.followedSlugs)
        assertFalse(vm.toggleFollowSeries("wu-yin-chang-an"))
        assertTrue(vm.toggleFollowSeries("wu-yin-chang-an"))

        val creatorId = vm.data.value.projects.first { it.slug == "wu-yin-chang-an" }.creatorId
        assertTrue(vm.toggleFollowCreator(creatorId))
        assertTrue(creatorId in vm.extras.value.followedCreatorIds)

        val restored = MainViewModel(app)
        assertEquals(listOf("watch_fog", "watch_sunset"), restored.extras.value.watchHistory.map { it.clipId })
        assertTrue(creatorId in restored.extras.value.followedCreatorIds)
        assertTrue("wu-yin-chang-an" in restored.extras.value.followedSlugs)

        restored.logout()
        val newPhone = "13900004444"
        val verified = restored.verifyPhoneCode(newPhone, DEMO_SMS_CODE)
        assertTrue(verified is OperationResult.Success)
        assertTrue(restored.completeRegistration(newPhone, "追剧的新朋友", AVATAR_COLORS[4]) is OperationResult.Success)
        assertTrue("A new account must not inherit another account's history", restored.extras.value.watchHistory.isEmpty())
        assertTrue(restored.extras.value.followedSlugs.isEmpty())
        assertTrue(restored.extras.value.followedCreatorIds.isEmpty())
        assertFalse(restored.toggleFollowCreator("not-a-creator"))
    }

    @Test
    fun commentsSupportLikeToggleRepliesAndValidation() {
        val vm = loggedInDemo()
        val project = vm.data.value.projects.first { it.slug == "wu-yin-chang-an" }
        val comment = project.comments.first()
        val baseLikes = seedCommentLikes(comment.id)

        val liked = vm.toggleCommentLike(project.id, comment.id)
        assertTrue(liked is OperationResult.Success)
        assertTrue((liked as OperationResult.Success).value)
        assertEquals(baseLikes + 1, vm.ops.value.commentLikeCounts[comment.id])
        assertTrue(comment.id in vm.extras.value.likedCommentIds)

        val unliked = vm.toggleCommentLike(project.id, comment.id)
        assertTrue(unliked is OperationResult.Success)
        assertFalse((unliked as OperationResult.Success).value)
        assertEquals(baseLikes, vm.ops.value.commentLikeCounts[comment.id])
        assertFalse(comment.id in vm.extras.value.likedCommentIds)
        assertTrue(vm.toggleCommentLike(project.id, "missing-comment") is OperationResult.Failure)

        assertTrue(vm.addReply(project.id, comment.id, "短") is OperationResult.Failure)
        assertTrue(vm.addReply(project.id, "missing-comment", "回复不存在的留言") is OperationResult.Failure)
        val reply = vm.addReply(project.id, comment.id, "我也在等下一集！")
        assertTrue(reply is OperationResult.Success)
        val savedReply = (reply as OperationResult.Success).value
        assertEquals(comment.id, savedReply.parentCommentId)
        assertEquals(vm.data.value.user.name, savedReply.userName)
        assertEquals(savedReply.id, vm.ops.value.commentReplies.first().id)

        val restored = MainViewModel(app)
        assertEquals(1, restored.ops.value.commentReplies.count { it.parentCommentId == comment.id })
        assertEquals(baseLikes, restored.ops.value.commentLikeCounts[comment.id])
    }

    @Test
    fun notificationsCoverSupportUpdateShippingAndReadState() {
        val vm = loggedInDemo()
        assertTrue(vm.support("p_fog", "t_fog_1") is OperationResult.Success)
        assertEquals(NOTIF_SUPPORT, vm.extras.value.notifications.first().type)
        val supportNotice = vm.extras.value.notifications.first()
        assertFalse(supportNotice.read)

        assertTrue(vm.markNotificationRead(supportNotice.id) is OperationResult.Success)
        assertTrue(vm.extras.value.notifications.first { it.id == supportNotice.id }.read)
        assertTrue(vm.markAllNotificationsRead() is OperationResult.Success)
        assertTrue(vm.extras.value.notifications.all { it.read })

        assertTrue(vm.toggleFollowSeries("ling-dian-lai-xin"))
        val update = vm.addUpdate(
            "p_midnight",
            "第 2 集配音完成",
            "第二集的全部配音已经完成，接下来进入混音与字幕制作阶段。",
        )
        assertTrue(update is OperationResult.Success)
        assertTrue(vm.extras.value.notifications.any { it.type == NOTIF_UPDATE && it.title.contains("零点来信") })
        assertTrue(vm.extras.value.notifications.any { !it.read })

        vm.logout()
        val newPhone = "13900006666"
        assertTrue(vm.verifyPhoneCode(newPhone, DEMO_SMS_CODE) is OperationResult.Success)
        assertTrue(vm.completeRegistration(newPhone, "支持者小周", AVATAR_COLORS[3]) is OperationResult.Success)
        val midnight = vm.data.value.projects.first { it.id == "p_midnight" }
        assertTrue(vm.support(midnight.id, midnight.tiers.first().id) is OperationResult.Success)
        assertTrue(vm.extras.value.notifications.any { it.type == NOTIF_SUPPORT })

        vm.logout()
        assertTrue(vm.verifyPhoneCode(DEMO_PHONE, DEMO_SMS_CODE) is OperationResult.Success)
        val sent = vm.sendFulfillmentNotice("p_midnight")
        assertTrue(sent is OperationResult.Success)
        assertEquals(1, (sent as OperationResult.Success).value)
        assertTrue(vm.sendFulfillmentNotice("p_fog") is OperationResult.Failure)

        vm.logout()
        assertTrue(vm.verifyPhoneCode(newPhone, DEMO_SMS_CODE) is OperationResult.Success)
        assertTrue(vm.extras.value.notifications.any { it.type == NOTIF_SHIPPING && it.title.contains("零点来信") })

        val restored = MainViewModel(app)
        assertTrue(restored.extras.value.notifications.any { it.type == NOTIF_SHIPPING })
    }

    @Test
    fun adminReviewReportsAndOperationsConfigPersist() {
        val vm = loggedInDemo()
        val created = vm.createProject(minimalInput(title = "待审核的新故事"))
        assertTrue(created is OperationResult.Success)
        val pendingProject = (created as OperationResult.Success).value
        assertEquals(REVIEW_PENDING, vm.ops.value.projectReviews[pendingProject.id]?.status)
        assertFalse(isProjectPublished(pendingProject.id, vm.ops.value.projectReviews))
        assertTrue(vm.setFeaturedProject(pendingProject.id) is OperationResult.Failure)

        assertTrue(vm.reviewProject(pendingProject.id, true) is OperationResult.Success)
        assertTrue(isProjectPublished(pendingProject.id, vm.ops.value.projectReviews))
        assertTrue(vm.extras.value.notifications.any { it.title.contains("项目审核通过") })

        val rejected = vm.createProject(minimalInput(title = "待驳回的新故事"))
        assertTrue(rejected is OperationResult.Success)
        val rejectedProject = (rejected as OperationResult.Success).value
        assertTrue(vm.reviewProject(rejectedProject.id, false) is OperationResult.Success)
        assertEquals(REVIEW_REJECTED, vm.ops.value.projectReviews[rejectedProject.id]?.status)
        assertFalse(isProjectPublished(rejectedProject.id, vm.ops.value.projectReviews))

        val eligible = vm.data.value.projects.first {
            it.id != "p_fog" && it.status == ProjectStatus.CROWDFUNDING && isProjectPublished(it.id, vm.ops.value.projectReviews)
        }
        assertTrue(vm.setFeaturedProject(eligible.id) is OperationResult.Success)
        assertEquals(eligible.id, vm.ops.value.featuredProjectId)
        assertTrue(vm.updateAnnouncement("测试公告：今晚八点更新先导片") is OperationResult.Success)
        assertTrue(vm.updateAnnouncement("a".repeat(81)) is OperationResult.Failure)

        assertTrue(vm.submitReport("p_fog", "", "补充说明") is OperationResult.Failure)
        val report = vm.submitReport("p_fog", "侵权 / 抄袭", "请核实封面素材来源")
        assertTrue(report is OperationResult.Success)
        val reportId = (report as OperationResult.Success).value.id
        assertEquals(REPORT_PENDING, vm.ops.value.reports.first().status)
        assertTrue(vm.handleReport(reportId, false) is OperationResult.Success)
        assertEquals(REPORT_RESOLVED, vm.ops.value.reports.first { it.id == reportId }.status)
        assertTrue(vm.handleReport("missing-report", false) is OperationResult.Failure)
        assertTrue(vm.ops.value.auditLogs.size >= 3)

        val restored = MainViewModel(app)
        assertEquals("测试公告：今晚八点更新先导片", restored.ops.value.announcement)
        assertEquals(eligible.id, restored.ops.value.featuredProjectId)
        assertTrue(isProjectPublished(pendingProject.id, restored.ops.value.projectReviews))
        assertEquals(REPORT_RESOLVED, restored.ops.value.reports.first { it.id == reportId }.status)
    }
}
