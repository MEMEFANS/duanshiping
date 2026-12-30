package com.gongmu.app

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.gongmu.app.data.CreateProjectInput
import com.gongmu.app.data.CreateTierInput
import com.gongmu.app.data.MainViewModel
import com.gongmu.app.data.OperationResult
import com.gongmu.app.data.PhoneAuthResult
import com.gongmu.app.data.REPORT_RESOLVED
import com.gongmu.app.data.remote.RemoteCacheStore
import com.gongmu.app.data.remote.RemoteResult
import com.gongmu.app.data.remote.RemoteSessionStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * End-to-end remote-mode coverage: MainViewModel + RemoteHydrator +
 * RemoteGateway + RemoteApiClient-shaped JSON envelopes, driven through an
 * in-memory backend that mirrors server/src/routes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class RemoteModeMigrationTest {
    private lateinit var app: Application
    private lateinit var backend: RemoteTestBackend
    private lateinit var sessionStore: RemoteSessionStore

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        listOf("gongmu_demo_store", "gongmu_remote_session_v1", "gongmu_remote_cache_v1").forEach {
            app.getSharedPreferences(it, 0).edit().clear().commit()
        }
        backend = RemoteTestBackend()
        sessionStore = RemoteSessionStore(app)
    }

    private fun newVm(): MainViewModel = MainViewModel(app, backend, sessionStore)

    private fun idleMain() {
        shadowOf(Looper.getMainLooper()).idle()
    }

    private suspend fun login(vm: MainViewModel, phone: String = backend.primary.phone!!) {
        val result = vm.verifyRemotePhoneCode(phone, "123456")
        assertTrue("verify should succeed: $result", result is OperationResult.Success)
        assertTrue((result as OperationResult.Success).value is PhoneAuthResult.LoggedIn)
        assertEquals(phone, vm.activePhone.value ?: "")
    }

    // ------------------------------------------------------------------
    // Hydration
    // ------------------------------------------------------------------

    @Test
    fun remoteLoginHydratesOnlyServerDataForEveryScreenDomain() = runBlocking {
        val vm = newVm()
        login(vm)

        val data = vm.data.value
        val extras = vm.extras.value
        val ops = vm.ops.value

        // Remote fixtures only: no local demo project id, title, order or notice.
        assertEquals(
            setOf(backend.favoriteProjectId, backend.mineProjectId, backend.pendingProjectId),
            data.projects.map { it.id }.toSet(),
        )
        assertTrue(data.projects.none { it.id == "p_fog" || it.id == "p_moon" })
        assertTrue(data.projects.none { it.title == "雾隐长安" || it.title == "纸月亮" })
        assertEquals(listOf(backend.remoteOrderId), data.orders.map { it.id })
        assertTrue(data.orders.all { it.orderNo == "GMREMOTE0001" })
        assertEquals(listOf(backend.favoriteProjectId), data.favorites)
        assertEquals("云端用户", data.user.name)
        assertEquals("@cloud_user", data.user.handle)

        val alpha = data.projects.first { it.id == backend.favoriteProjectId }
        assertEquals("云端长夜", alpha.title)
        assertEquals(50_000, alpha.goal)
        assertEquals(12_000, alpha.raised)
        assertEquals(69, alpha.tiers.single().price)
        assertEquals(10, alpha.tiers.single().limit)
        assertEquals(2, alpha.tiers.single().claimed)
        assertEquals("ms_alpha_1", alpha.milestones.single().id)
        assertEquals("先导片来了", alpha.updates.single().title)
        assertEquals("服务器上的留言", alpha.comments.single().content)
        assertEquals("追更人", alpha.comments.single().userName)
        assertFalse(alpha.comments.single().isSupporter)

        // Comment likes / replies are folded into ops, hydrated from the server.
        assertEquals(2, ops.commentLikeCounts["cmt_alpha_1"])
        assertEquals(1, ops.commentReplies.size)
        assertEquals("作者回复", ops.commentReplies.single().content)
        assertEquals("rpl_alpha_1", ops.commentReplies.single().id)
        assertEquals("云端公告：仅来自服务端", ops.announcement)
        assertEquals(backend.favoriteProjectId, ops.featuredProjectId)
        assertEquals("pending", ops.projectReviews[backend.pendingProjectId]?.status)
        assertNull(ops.projectReviews[backend.favoriteProjectId])

        // Social state.
        assertTrue(backend.creatorId in extras.followedCreatorIds)
        assertEquals(setOf(backend.favoriteSlug), extras.followedSlugs)
        assertEquals("watch_fog", extras.watchHistory.single().clipId)
        assertEquals(4200L, extras.watchHistory.single().positionMs)
        assertEquals(backend.remoteNotificationId, extras.notifications.single().id)
        assertEquals(backend.favoriteSlug, extras.notifications.single().projectSlug)
        assertEquals("watch_fog", extras.notifications.single().clipId)
        assertTrue(extras.likedCommentIds.isEmpty())

        // Creator directory + own analytics sample supporters.
        val creatorA = data.creators.first { it.id == backend.creatorId }
        assertEquals("远端作者", creatorA.name)
        assertEquals(7, creatorA.followers)
        assertEquals(2, creatorA.completedCount)
        assertEquals("远山工作室", creatorA.studio)
        val mine = data.projects.first { it.id == backend.mineProjectId }
        assertEquals("支持者甲", mine.backers.single().userName)
        assertEquals(39, mine.backers.single().amount)

        assertNull("hydration must not leave a warning: ${vm.remoteError.value}", vm.remoteError.value)

        // The exact documented paths were called (paginated lists + per-project detail).
        assertTrue(backend.calls.any { it.method == "GET" && it.path == "/api/v1/projects?page=1&limit=50" })
        assertTrue(backend.calls.any { it.method == "GET" && it.path == "/api/v1/me/projects?page=1&limit=50" })
        assertTrue(backend.calls.any { it.method == "GET" && it.path == "/api/v1/projects/${backend.favoriteSlug}" })
        assertTrue(backend.calls.any { it.method == "GET" && it.path == "/api/v1/projects/${backend.favoriteSlug}/comments" })
        assertTrue(backend.calls.any { it.method == "GET" && it.path == "/api/v1/me/orders?page=1&limit=50" })
        assertTrue(backend.calls.any { it.method == "GET" && it.path == "/api/v1/me/notifications" })
        assertTrue(backend.calls.any { it.method == "GET" && it.path == "/api/v1/projects/${backend.mineProjectId}/analytics" })
        // Auth-bearing calls include the session token; public ones do not leak it.
        assertTrue(backend.calls.any { it.path == "/api/v1/me/orders?page=1&limit=50" && it.token == backend.token })
        assertTrue(backend.calls.any { it.path == "/api/v1/projects?page=1&limit=50" && it.token == null })
    }

    // ------------------------------------------------------------------
    // Favorites / follows
    // ------------------------------------------------------------------

    @Test
    fun remoteFavoriteAndFollowTogglesCallServerAndFlipState() = runBlocking {
        val vm = newVm()
        login(vm)
        assertTrue(backend.favoriteProjectId in vm.data.value.favorites)

        val removed = vm.toggleFavoriteRemote(backend.favoriteProjectId)
        assertTrue(removed is OperationResult.Success)
        assertFalse((removed as OperationResult.Success).value)
        assertTrue(vm.data.value.favorites.isEmpty())
        assertEquals("DELETE", backend.calls.last { it.path.endsWith("/favorite") }.method)
        assertTrue(vm.toggleFavoriteRemote(backend.favoriteProjectId) is OperationResult.Success)
        assertTrue(backend.favoriteProjectId in vm.data.value.favorites)
        assertEquals("PUT", backend.calls.last { it.path.endsWith("/favorite") }.method)

        // Creator follow: hydrated as followed, then unfollow / follow again.
        assertTrue(backend.creatorId in vm.extras.value.followedCreatorIds)
        assertTrue(vm.toggleFollowCreatorRemote(backend.creatorId) is OperationResult.Success)
        assertFalse(backend.creatorId in vm.extras.value.followedCreatorIds)
        val refollow = vm.toggleFollowCreatorRemote(backend.creatorId)
        assertTrue(refollow is OperationResult.Success)
        assertTrue((refollow as OperationResult.Success).value)
        assertEquals(8, vm.data.value.creators.first { it.id == backend.creatorId }.followers)
        assertTrue(backend.calls.any { it.method == "PUT" && it.path == "/api/v1/creators/${backend.creatorId}/follow" })

        // Series follow is keyed by slug locally but calls the server with project id.
        assertTrue(backend.favoriteSlug in vm.extras.value.followedSlugs)
        val series = vm.toggleFollowSeriesRemote(backend.favoriteSlug)
        assertTrue(series is OperationResult.Success)
        assertFalse((series as OperationResult.Success).value)
        assertFalse(backend.favoriteSlug in vm.extras.value.followedSlugs)
        assertTrue(vm.toggleFollowSeriesRemote(backend.favoriteSlug) is OperationResult.Success)
        assertTrue(backend.favoriteSlug in vm.extras.value.followedSlugs)
        assertTrue(backend.calls.any { it.method == "PUT" && it.path == "/api/v1/projects/${backend.favoriteProjectId}/follow-series" })
    }

    @Test
    fun remoteFavoriteFailureIsReportedAndLeavesStateUntouched() = runBlocking {
        backend.favorites.clear()
        val vm = newVm()
        login(vm)
        assertTrue(vm.data.value.favorites.isEmpty())
        backend.failRules["PUT /api/v1/projects/${backend.favoriteProjectId}/favorite"] =
            RemoteResult.Failure("云端拒绝收藏", code = "FORBIDDEN", httpStatus = 403)

        val result = vm.toggleFavoriteRemote(backend.favoriteProjectId)
        assertTrue(result is OperationResult.Failure)
        assertEquals("云端拒绝收藏", (result as OperationResult.Failure).message)
        assertTrue(vm.data.value.favorites.isEmpty())
    }

    // ------------------------------------------------------------------
    // Support / orders
    // ------------------------------------------------------------------

    @Test
    fun remoteSupportSuccessUpdatesOrderProjectAndNotifications() = runBlocking {
        val vm = newVm()
        login(vm)
        val before = vm.data.value.projects.first { it.id == backend.favoriteProjectId }
        val beforeNotifications = vm.extras.value.notifications.size

        val result = vm.supportRemote(
            projectId = backend.favoriteProjectId,
            tierId = backend.tierAlphaId,
            amount = null,
            message = " 一起期待 ",
            anonymous = true,
        )
        assertTrue(result is OperationResult.Success)
        val outcome = (result as OperationResult.Success).value
        assertEquals(69, outcome.order.amount)
        assertEquals("提灯人", outcome.order.tierTitle)
        assertEquals("一起期待", outcome.order.message)
        assertTrue(outcome.order.anonymous)
        assertTrue(outcome.order.id.startsWith("ord_new_"))

        val after = vm.data.value.projects.first { it.id == backend.favoriteProjectId }
        assertEquals(before.raised + 69, after.raised)
        assertEquals(before.supporters + 1, after.supporters)
        assertEquals(3, after.tiers.single { it.id == backend.tierAlphaId }.claimed)
        assertEquals(outcome.order.id, vm.data.value.orders.first().id)
        assertEquals(beforeNotifications + 1, vm.extras.value.notifications.size)
        assertEquals("SUPPORT", vm.extras.value.notifications.first().type)

        val call = backend.calls.last { it.method == "POST" && it.path == "/api/v1/projects/${backend.favoriteProjectId}/support" }
        val body = call.body!!
        assertEquals(backend.tierAlphaId, body.getString("tierId"))
        assertEquals("一起期待", body.getString("message"))
        assertTrue(body.getBoolean("anonymous"))
        assertFalse("tier support must not send a mismatching amount", body.has("amount"))
        assertTrue(body.getString("idempotencyKey").isNotBlank())
        assertEquals(backend.token, call.token)
    }

    @Test
    fun remoteSupportServerFailureIsSurfacedWithoutChangingState() = runBlocking {
        val vm = newVm()
        login(vm)
        val before = vm.data.value.projects.first { it.id == backend.favoriteProjectId }
        val ordersBefore = vm.data.value.orders.map { it.id }
        backend.failRules["POST /api/v1/projects/${backend.favoriteProjectId}/support"] =
            RemoteResult.Failure("该档位名额已满", code = "TIER_SOLD_OUT", httpStatus = 409)

        val result = vm.supportRemote(backend.favoriteProjectId, backend.tierAlphaId)
        assertTrue(result is OperationResult.Failure)
        assertEquals("该档位名额已满", (result as OperationResult.Failure).message)
        val after = vm.data.value.projects.first { it.id == backend.favoriteProjectId }
        assertEquals(before.raised, after.raised)
        assertEquals(before.supporters, after.supporters)
        assertEquals(ordersBefore, vm.data.value.orders.map { it.id })
    }

    // ------------------------------------------------------------------
    // Comments / likes / replies
    // ------------------------------------------------------------------

    @Test
    fun remoteCommentLikeAndReplyRoundTripThroughServer() = runBlocking {
        val vm = newVm()
        login(vm)
        val added = vm.addCommentRemote(backend.favoriteProjectId, "来自 Android 的远端留言")
        assertTrue(added is OperationResult.Success)
        val comment = (added as OperationResult.Success).value
        assertEquals("来自 Android 的远端留言", comment.content)
        assertEquals(backend.primary.id, comment.userId)
        assertEquals("云端用户", comment.userName)
        assertEquals(comment.id, vm.data.value.projects.first { it.id == backend.favoriteProjectId }.comments.first().id)
        assertTrue(backend.calls.any { it.method == "POST" && it.path == "/api/v1/projects/${backend.favoriteProjectId}/comments" })

        val liked = vm.toggleCommentLikeRemote(backend.favoriteProjectId, comment.id)
        assertTrue(liked is OperationResult.Success)
        assertTrue((liked as OperationResult.Success).value)
        assertTrue(comment.id in vm.extras.value.likedCommentIds)
        assertEquals(1, vm.ops.value.commentLikeCounts[comment.id])
        assertTrue(backend.calls.any { it.method == "POST" && it.path == "/api/v1/comments/${comment.id}/like" })

        val replied = vm.addReplyRemote(backend.favoriteProjectId, comment.id, "这是一条远端回复")
        assertTrue(replied is OperationResult.Success)
        val reply = (replied as OperationResult.Success).value
        assertEquals("这是一条远端回复", reply.content)
        assertEquals(comment.id, reply.parentCommentId)
        assertEquals(reply.id, vm.ops.value.commentReplies.first().id)
        assertTrue(backend.calls.any { it.method == "POST" && it.path == "/api/v1/comments/${comment.id}/replies" })

        // Moderation-style server rejection is passed through, state untouched.
        backend.failRules["POST /api/v1/projects/${backend.favoriteProjectId}/comments"] =
            RemoteResult.Failure("内容包含敏感词", code = "MODERATION_BLOCKED", httpStatus = 422)
        val before = vm.data.value.projects.first { it.id == backend.favoriteProjectId }.comments.size
        val rejected = vm.addCommentRemote(backend.favoriteProjectId, "不该被发布的留言")
        assertTrue(rejected is OperationResult.Failure)
        assertEquals("内容包含敏感词", (rejected as OperationResult.Failure).message)
        assertEquals(before, vm.data.value.projects.first { it.id == backend.favoriteProjectId }.comments.size)
    }

    // ------------------------------------------------------------------
    // Watch progress / notifications / profile
    // ------------------------------------------------------------------

    @Test
    fun remoteWatchProgressAndNotificationReadsReachServer() = runBlocking {
        val vm = newVm()
        login(vm)
        assertEquals(4200L, vm.extras.value.watchHistory.first { it.clipId == "watch_fog" }.positionMs)

        // Player ticks call the synchronous entry point; remote mode routes it.
        vm.recordWatch("watch_fog", 6000L)
        idleMain()
        val watchCall = backend.calls.last { it.method == "PUT" && it.path == "/api/v1/projects/${backend.favoriteProjectId}/watch-history" }
        assertEquals("watch_fog", watchCall.body!!.getString("clipKey"))
        assertEquals(6000L, watchCall.body!!.getLong("positionMs"))
        assertEquals(6000L, vm.extras.value.watchHistory.first { it.clipId == "watch_fog" }.positionMs)

        val read = vm.markNotificationReadRemote(backend.remoteNotificationId)
        assertTrue(read is OperationResult.Success)
        assertTrue(vm.extras.value.notifications.first { it.id == backend.remoteNotificationId }.read)
        assertTrue(backend.calls.any { it.method == "POST" && it.path == "/api/v1/me/notifications/${backend.remoteNotificationId}/read" })

        val all = vm.markAllNotificationsReadRemote()
        assertTrue(all is OperationResult.Success)
        assertTrue(vm.extras.value.notifications.all { it.read })
        assertTrue(backend.calls.any { it.method == "POST" && it.path == "/api/v1/me/notifications/read-all" })
    }

    @Test
    fun remoteProfileUpdateSendsOnlyEditableFieldsAndAppliesServerResult() = runBlocking {
        val vm = newVm()
        login(vm)

        val result = vm.updateProfileRemote("云端新名", "new_handle", "新的简介")
        assertTrue(result is OperationResult.Success)
        assertEquals("云端新名", vm.data.value.user.name)
        assertEquals("@new_handle", vm.data.value.user.handle)
        assertEquals("新的简介", vm.data.value.user.bio)
        assertEquals("云端新名", vm.data.value.creators.first { it.id == backend.primary.id }.name)

        val body = backend.calls.last { it.method == "POST" && it.path == "/api/v1/me" }.body!!
        assertEquals("云端新名", body.getString("nickname"))
        assertEquals("@new_handle", body.getString("handle"))
        assertEquals("新的简介", body.getString("bio"))
        assertFalse("profile dialog must not overwrite avatarColor", body.has("avatarColor"))

        backend.failRules["POST /api/v1/me"] = RemoteResult.Failure("该共幕号已被使用", code = "HANDLE_TAKEN", httpStatus = 409)
        val failed = vm.updateProfileRemote("云端新名2", "taken_handle", "另一个简介")
        assertTrue(failed is OperationResult.Failure)
        assertEquals("该共幕号已被使用", (failed as OperationResult.Failure).message)
        assertEquals("云端新名", vm.data.value.user.name)
        assertEquals("@new_handle", vm.data.value.user.handle)

        // Local validation still blocks obviously invalid input before any network call.
        val callsBefore = backend.calls.size
        assertTrue(vm.updateProfileRemote("短", "handle_x", "") is OperationResult.Failure)
        assertEquals(callsBefore, backend.calls.size)
    }

    // ------------------------------------------------------------------
    // Creator operations
    // ------------------------------------------------------------------

    @Test
    fun remoteCreatorOperationsUpdateProjectsAndSendDocumentedBodies() = runBlocking {
        val vm = newVm()
        login(vm)
        val mine = vm.data.value.projects.first { it.id == backend.mineProjectId }

        val update = vm.addUpdateRemote(backend.mineProjectId, "云端进展标题", "这是来自 Android 的进展内容，足够长。")
        assertTrue(update is OperationResult.Success)
        assertEquals("云端进展标题", (update as OperationResult.Success).value.title)
        assertEquals("云端进展标题", vm.data.value.projects.first { it.id == backend.mineProjectId }.updates.first().title)
        val updateCall = backend.calls.last { it.method == "POST" && it.path == "/api/v1/projects/${backend.mineProjectId}/updates" }
        assertEquals("云端进展标题", updateCall.body!!.getString("title"))

        val milestone = vm.setMilestoneDoneRemote(backend.mineProjectId, "ms_mine_1", true)
        assertTrue(milestone is OperationResult.Success)
        assertTrue(vm.data.value.projects.first { it.id == backend.mineProjectId }.milestones.first().done)
        val milestoneCall = backend.calls.last { it.path.endsWith("/milestones/ms_mine_1/toggle") }
        assertTrue(milestoneCall.body!!.getBoolean("done"))

        val notice = vm.sendFulfillmentNoticeRemote(backend.mineProjectId)
        assertTrue(notice is OperationResult.Success)
        assertEquals(2, (notice as OperationResult.Success).value)
        assertTrue(backend.calls.any { it.method == "POST" && it.path == "/api/v1/projects/${backend.mineProjectId}/shipping-notices" })

        val report = vm.submitReportRemote(backend.favoriteProjectId, "侵权 / 抄袭", "云端举报详情")
        assertTrue(report is OperationResult.Success)
        val record = (report as OperationResult.Success).value
        assertTrue(record.id.startsWith("rep_new_"))
        assertEquals(record.id, vm.ops.value.reports.first().id)
        assertEquals("云端长夜", vm.ops.value.reports.first().projectTitle)
        assertEquals("云端用户", vm.ops.value.reports.first().reporterName)

        val endAt = System.currentTimeMillis() + 20L * 86_400_000L
        val input = CreateProjectInput(
            title = "云端新项目",
            tagline = "一个全新的云端众筹故事",
            genre = "科幻治愈",
            genres = listOf("科幻治愈", "悬疑"),
            synopsis = "这是通过 Android 端提交到服务器的完整故事梗概，长度超过三十个字符，用于检验创建项目请求体。",
            cover = "midnight-letter",
            goal = 5000,
            endAt = endAt,
            episodeCount = 6,
            duration = "5–7 分钟 / 集",
            tools = listOf("Midjourney"),
            creatorNote = "这是创作者的话，长度超过十个字符。",
            tiers = listOf(
                CreateTierInput(
                    title = "云端档位",
                    description = "来自 Android 的档位说明",
                    price = 39,
                    limit = null,
                    estimatedDelivery = "2026-12-01",
                    perks = listOf("全集"),
                ),
            ),
        )
        val created = vm.createProjectRemote(input)
        assertTrue(created is OperationResult.Success)
        val project = (created as OperationResult.Success).value
        assertTrue(project.id.startsWith("prj_remote_created_"))
        assertEquals("云端新项目", project.title)
        assertTrue(vm.data.value.projects.any { it.id == project.id })
        assertEquals("pending", vm.ops.value.projectReviews[project.id]?.status)

        val createCall = backend.calls.last { it.method == "POST" && it.path == "/api/v1/projects" }
        val body = createCall.body!!
        assertEquals("云端新项目", body.getString("title"))
        assertEquals(5000, body.getInt("goal"))
        assertEquals(4, body.getJSONArray("milestones").length())
        assertEquals(1, body.getJSONArray("tiers").length())
        assertEquals(39, body.getJSONArray("tiers").getJSONObject(0).getInt("price"))
        assertTrue(body.getJSONArray("milestones").getJSONObject(0).getLong("targetDate") > endAt)
    }

    // ------------------------------------------------------------------
    // Admin
    // ------------------------------------------------------------------

    @Test
    fun remoteAdminActionsUseAdminEndpointsAndUpdateOpsState() {
        backend.meUser = backend.primary.copy(role = "admin")
        sessionStore.save(backend.token, backend.primary.phone!!)
        val vm = newVm()
        idleMain()
        assertEquals(backend.primary.phone!!, vm.activePhone.value ?: "")
        assertNotNull("admin reports hydrate from /admin/reports", vm.ops.value.reports.firstOrNull { it.id == backend.remoteReportId })
        assertTrue(vm.ops.value.auditLogs.isNotEmpty())

        runBlocking {
            val reviewed = vm.reviewProjectRemote(backend.pendingProjectId, true)
            assertTrue(reviewed is OperationResult.Success)
            assertEquals("approved", vm.ops.value.projectReviews[backend.pendingProjectId]?.status)
            val reviewCall = backend.calls.last { it.path == "/api/v1/admin/projects/${backend.pendingProjectId}/review" }
            assertTrue(reviewCall.body!!.getBoolean("approve"))

            val handled = vm.handleReportRemote(backend.remoteReportId, false)
            assertTrue(handled is OperationResult.Success)
            assertEquals(REPORT_RESOLVED, vm.ops.value.reports.first { it.id == backend.remoteReportId }.status)
            val resolveCall = backend.calls.last { it.path == "/api/v1/admin/reports/${backend.remoteReportId}/resolve" }
            assertFalse(resolveCall.body!!.getBoolean("dismissed"))

            assertTrue(vm.updateAnnouncementRemote("新的云端公告") is OperationResult.Success)
            assertEquals("新的云端公告", vm.ops.value.announcement)

            assertTrue(vm.setFeaturedProjectRemote(backend.mineProjectId) is OperationResult.Success)
            assertEquals(backend.mineProjectId, vm.ops.value.featuredProjectId)

            assertTrue(vm.unpublishProjectRemote(backend.mineProjectId) is OperationResult.Success)
            assertEquals("unpublished", vm.ops.value.projectReviews[backend.mineProjectId]?.status)
            assertTrue(vm.restoreProjectRemote(backend.mineProjectId) is OperationResult.Success)
            assertEquals("approved", vm.ops.value.projectReviews[backend.mineProjectId]?.status)

            // Reject then resubmit (rejected -> pending).
            val pendingId = backend.pendingProjectId
            assertTrue(vm.reviewProjectRemote(pendingId, false) is OperationResult.Success)
            assertEquals("rejected", vm.ops.value.projectReviews[pendingId]?.status)
            val resubmitted = vm.submitProjectRemote(pendingId)
            assertTrue(resubmitted is OperationResult.Success)
            assertEquals("pending", vm.ops.value.projectReviews[pendingId]?.status)
            assertTrue(backend.calls.any { it.method == "POST" && it.path == "/api/v1/projects/$pendingId/submit" })
            assertTrue(vm.reviewProjectRemote(pendingId, true) is OperationResult.Success)
            assertEquals("approved", vm.ops.value.projectReviews[pendingId]?.status)
        }
    }

    // ------------------------------------------------------------------
    // Session lifecycle
    // ------------------------------------------------------------------

    @Test
    fun remoteSessionRestoreHydratesAndLogoutClearsEverythingThenAccountSwitchIsIsolated() {
        val vm = newVm()
        runBlocking { login(vm) }
        assertTrue(backend.favoriteProjectId in vm.data.value.favorites)
        assertNotNull(RemoteCacheStore(app).load(backend.primary.phone!!))

        val restored = newVm()
        idleMain()
        assertEquals(backend.primary.phone!!, restored.activePhone.value ?: "")
        assertEquals("云端用户", restored.data.value.user.name)
        assertEquals(3, restored.data.value.projects.size)
        assertEquals(listOf(backend.remoteOrderId), restored.data.value.orders.map { it.id })
        assertTrue(backend.calls.any { it.method == "GET" && it.path == "/api/v1/me" })

        restored.logout()
        idleMain()
        assertNull(restored.activePhone.value)
        assertNull(sessionStore.load())
        assertEquals("", restored.data.value.user.id)
        assertTrue(restored.data.value.projects.isEmpty())
        assertTrue(restored.data.value.orders.isEmpty())
        assertTrue(restored.data.value.favorites.isEmpty())
        assertTrue(restored.extras.value.notifications.isEmpty())
        assertTrue(restored.extras.value.watchHistory.isEmpty())
        assertTrue(restored.extras.value.followedCreatorIds.isEmpty())
        assertEquals("", restored.ops.value.announcement)
        assertTrue(restored.ops.value.projectReviews.isEmpty())
        assertEquals(backend.token, backend.logoutToken)

        runBlocking { login(restored, backend.secondary.phone!!) }
        assertEquals(backend.secondary.id, restored.data.value.user.id)
        assertEquals("另一账号", restored.data.value.user.name)
        assertTrue("secondary must not see primary's orders", restored.data.value.orders.isEmpty())
        assertTrue("secondary must not see primary's favorites", restored.data.value.favorites.isEmpty())
        assertTrue("secondary must not see primary's notifications", restored.extras.value.notifications.isEmpty())
        assertTrue("secondary must not see primary's follows", restored.extras.value.followedCreatorIds.isEmpty())
        assertTrue("secondary must not see primary's watch history", restored.extras.value.watchHistory.isEmpty())
        assertTrue(restored.data.value.projects.none { it.creatorId == backend.secondary.id })
        assertEquals(backend.secondary.phone!!, sessionStore.load()?.phone)
        assertEquals(backend.otherToken, sessionStore.load()?.token)
    }

    @Test
    fun remoteSessionRestoreUsesCachedSnapshotWhenOffline() {
        val vm = newVm()
        runBlocking { login(vm) }
        assertNotNull(RemoteCacheStore(app).load(backend.primary.phone!!))

        backend.meFailure = RemoteResult.Failure("无法连接共幕服务，请检查网络后重试", code = "NETWORK_ERROR")
        val offline = newVm()
        idleMain()
        assertEquals(backend.primary.phone!!, offline.activePhone.value ?: "")
        assertEquals("云端用户", offline.data.value.user.name)
        assertTrue(offline.data.value.projects.any { it.id == backend.favoriteProjectId })
        assertEquals(listOf(backend.remoteOrderId), offline.data.value.orders.map { it.id })
        assertNotNull(offline.remoteError.value)
        assertNotNull("offline fallback keeps the stored session", sessionStore.load())

        // A definitive 401 still clears the session and does not show stale data.
        backend.meFailure = RemoteResult.Failure("登录状态无效或已过期", code = "UNAUTHENTICATED", httpStatus = 401)
        val expired = newVm()
        idleMain()
        assertNull(expired.activePhone.value)
        assertNull(sessionStore.load())
        assertTrue(expired.data.value.projects.isEmpty())
    }
}
