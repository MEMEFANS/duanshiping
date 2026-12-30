package com.gongmu.app

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.gongmu.app.data.AVATAR_COLORS
import com.gongmu.app.data.MainViewModel
import com.gongmu.app.data.OperationResult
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class RemoteAccountLifecycleTest {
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
    }

    @Test
    fun remoteExportAndSessionManagementUseBearerEndpoints() = runBlocking {
        val vm = newVm()
        login(vm)

        val export = vm.exportRemoteData()
        assertTrue(export is OperationResult.Success)
        val json = (export as OperationResult.Success).value
        assertTrue(json.contains("\"formatVersion\""))
        assertTrue(json.contains("\"exportedAt\""))
        assertTrue(json.contains("云端用户"))
        val exportCall = backend.calls.last { it.method == "GET" && it.path == "/api/v1/me/export" }
        assertEquals(backend.token, exportCall.token)
        assertTrue(exportCall.token != null)

        val loaded = vm.loadRemoteSessions()
        assertTrue(loaded is OperationResult.Success)
        val sessions = (loaded as OperationResult.Success).value
        assertEquals(2, sessions.size)
        assertEquals("ses_current_1", sessions.first { it.current }.id)
        assertEquals("另一台平板", sessions.first { !it.current }.device)
        assertTrue(backend.calls.any { it.method == "GET" && it.path == "/api/v1/me/sessions" && it.token == backend.token })

        val revoked = vm.revokeRemoteSession("ses_other_2")
        assertTrue("revoke should succeed: $revoked", revoked is OperationResult.Success)
        val after = vm.loadRemoteSessions()
        assertTrue(after is OperationResult.Success)
        assertEquals(listOf("ses_current_1"), (after as OperationResult.Success).value.map { it.id })
        val revokeCall = backend.calls.last { it.method == "DELETE" && it.path == "/api/v1/me/sessions/ses_other_2" }
        assertEquals(backend.token, revokeCall.token)

        backend.failRules["GET /api/v1/me/sessions"] =
            RemoteResult.Failure("会话不存在", code = "SESSION_NOT_FOUND", httpStatus = 404)
        val failed = vm.loadRemoteSessions()
        assertTrue(failed is OperationResult.Failure)
        assertEquals("会话不存在", (failed as OperationResult.Failure).message)
    }

    @Test
    fun remoteDeletionNeedsOtpAndClearsLocalStateOnSuccess() = runBlocking {
        val vm = newVm()
        login(vm)
        assertEquals(3, vm.data.value.projects.size)
        assertNotNull(RemoteCacheStore(app).load(backend.primary.phone!!))

        val requested = vm.requestAccountDeletionRemote()
        assertTrue(requested is OperationResult.Success)
        val request = (requested as OperationResult.Success).value
        assertTrue(request.requested)
        assertEquals("account_delete", request.purpose)
        assertEquals("123456", request.devCode)
        assertEquals(300, request.expiresInSeconds)
        assertEquals(60, request.resendAfterSeconds)
        val requestCall = backend.calls.last { it.method == "POST" && it.path == "/api/v1/me/deletion/request" }
        assertEquals(backend.token, requestCall.token)

        // Wrong code: the server does not delete anything and the app keeps the session.
        backend.failRules["POST /api/v1/me/deletion/confirm"] =
            RemoteResult.Failure("验证码不正确或已过期", code = "OTP_INVALID", httpStatus = 400)
        val wrong = vm.confirmAccountDeletionRemote("000000")
        assertTrue(wrong is OperationResult.Failure)
        assertEquals("验证码不正确或已过期", (wrong as OperationResult.Failure).message)
        assertEquals(backend.primary.phone, vm.activePhone.value ?: "")
        assertEquals(3, vm.data.value.projects.size)
        assertFalse(backend.accountDeleted)
        assertEquals(backend.token, sessionStore.load()?.token)

        // Client-side format validation never calls the network.
        backend.failRules.remove("POST /api/v1/me/deletion/confirm")
        val callsBefore = backend.calls.size
        assertTrue(vm.confirmAccountDeletionRemote("123") is OperationResult.Failure)
        assertEquals(callsBefore, backend.calls.size)

        val confirmed = vm.confirmAccountDeletionRemote("123456")
        assertTrue(confirmed is OperationResult.Success)
        assertTrue(backend.accountDeleted)
        assertNull(vm.activePhone.value)
        assertNull(sessionStore.load())
        assertEquals("", vm.data.value.user.id)
        assertTrue(vm.data.value.projects.isEmpty())
        assertTrue(vm.data.value.orders.isEmpty())
        assertTrue(vm.extras.value.notifications.isEmpty())
        assertTrue(vm.ops.value.projectReviews.isEmpty())
        assertNull("deleted account snapshot must not stay cached", RemoteCacheStore(app).load(backend.primary.phone!!))

        // A fresh launch has no session and must not silently restore anything.
        val fresh = newVm()
        idleMain()
        assertNull(fresh.activePhone.value)
        assertNull(fresh.data.value.projects.firstOrNull())
    }

    @Test
    fun remoteDeletionAdminProtectionErrorIsSurfaced() = runBlocking {
        backend.meUser = backend.primary.copy(role = "admin")
        sessionStore.save(backend.token, backend.primary.phone!!)
        val vm = newVm()
        idleMain()
        assertNotNull(vm.activePhone.value)
        backend.failRules["POST /api/v1/me/deletion/request"] = RemoteResult.Failure(
            "管理员账号不能通过自助流程注销，请先由运营人员完成管理员交接",
            code = "ADMIN_ACCOUNT_PROTECTED",
            httpStatus = 409,
        )
        val result = vm.requestAccountDeletionRemote()
        assertTrue(result is OperationResult.Failure)
        assertEquals("管理员账号不能通过自助流程注销，请先由运营人员完成管理员交接", (result as OperationResult.Failure).message)
        assertNotNull(vm.activePhone.value)
        assertEquals(backend.primary.phone, sessionStore.load()?.phone)
    }

    @Test
    fun remoteProfileUpdateCanSendAvatarColor() = runBlocking {
        val vm = newVm()
        login(vm)
        val color = AVATAR_COLORS[1]
        val result = vm.updateProfileRemote("彩色昵称", "color_handle", "彩色简介", color)
        assertTrue(result is OperationResult.Success)
        assertEquals(color, vm.data.value.user.avatarColor)
        assertEquals(color, vm.data.value.creators.first { it.id == backend.primary.id }.avatarColor)
        val body = backend.calls.last { it.method == "POST" && it.path == "/api/v1/me" }.body!!
        assertEquals(color, body.getString("avatarColor"))
        assertEquals("@color_handle", body.getString("handle"))

        val before = backend.calls.size
        val invalid = vm.updateProfileRemote("彩色昵称", "color_handle", "彩色简介", "#000000")
        assertTrue(invalid is OperationResult.Failure)
        assertEquals(before, backend.calls.size)
        assertEquals(color, vm.data.value.user.avatarColor)

        // Omitting the color (legacy 3-arg call) must not send avatarColor.
        val legacy = vm.updateProfileRemote("彩色昵称2", "color_handle", "彩色简介")
        assertTrue(legacy is OperationResult.Success)
        val legacyBody = backend.calls.last { it.method == "POST" && it.path == "/api/v1/me" }.body!!
        assertFalse(legacyBody.has("avatarColor"))
    }

    @Test
    fun remoteAdminUsersAndModerationQueueEndpoints() {
        backend.meUser = backend.primary.copy(role = "admin")
        sessionStore.save(backend.token, backend.primary.phone!!)
        val vm = newVm()
        idleMain()
        assertEquals(backend.primary.phone, vm.activePhone.value ?: "")

        runBlocking {
            val users = vm.loadAdminUsersRemote("")
            assertTrue(users is OperationResult.Success)
            val page = (users as OperationResult.Success).value
            assertEquals(3, page.items.size)
            assertEquals(3, page.total)
            assertTrue(page.items.any { it.role == "admin" })
            val disabled = page.items.first { it.id == backend.secondary.id }
            assertEquals("disabled", disabled.status)

            val searched = vm.loadAdminUsersRemote("管理员")
            assertTrue(searched is OperationResult.Success)
            assertEquals(listOf("usr_admin_remote"), (searched as OperationResult.Success).value.items.map { it.id })
            assertTrue(backend.calls.any { it.path.startsWith("/api/v1/admin/users?") && it.path.contains("q=") })

            val enabled = vm.setAdminUserStatusRemote(backend.secondary.id, "active")
            assertTrue(enabled is OperationResult.Success)
            assertEquals("active", (enabled as OperationResult.Success).value.status)
            val statusCall = backend.calls.last { it.method == "POST" && it.path == "/api/v1/admin/users/${backend.secondary.id}/status" }
            assertEquals("active", statusCall.body!!.getString("status"))

            val moderation = vm.loadAdminModerationRemote("pending")
            assertTrue(moderation is OperationResult.Success)
            val pending = (moderation as OperationResult.Success).value
            assertEquals(1, pending.size)
            assertEquals(backend.moderationId, pending.single().id)
            assertEquals("comment", pending.single().contentType)
            assertEquals("禁用词", pending.single().matchedTerm)
            assertTrue(backend.calls.any { it.path == "/api/v1/admin/moderation?status=pending" })

            val resolved = vm.resolveAdminModerationRemote(backend.moderationId, true)
            assertTrue(resolved is OperationResult.Success)
            assertEquals("approved", (resolved as OperationResult.Success).value.status)
            val resolveCall = backend.calls.last { it.method == "POST" && it.path == "/api/v1/admin/moderation/${backend.moderationId}/resolve" }
            assertTrue(resolveCall.body!!.getBoolean("approve"))

            val after = vm.loadAdminModerationRemote("pending")
            assertTrue(after is OperationResult.Success)
            assertTrue((after as OperationResult.Success).value.isEmpty())

            // Server rejection is passed through (no admin role / protected account).
            backend.failRules["POST /api/v1/admin/users/${backend.primary.id}/status"] =
                RemoteResult.Failure("管理员账号状态不能通过此接口修改", code = "ADMIN_ACCOUNT_PROTECTED", httpStatus = 409)
            val denied = vm.setAdminUserStatusRemote(backend.primary.id, "disabled")
            assertTrue(denied is OperationResult.Failure)
            assertEquals("管理员账号状态不能通过此接口修改", (denied as OperationResult.Failure).message)
        }
    }

    @Test
    fun rejectedProjectCanBeResubmittedByOwner() = runBlocking {
        // Server admin rejected the pending project before the owner opens the app.
        val rejected = backend.details[backend.pendingSlug]!!
        rejected.put("reviewStatus", "rejected")
        rejected.put("reviewNote", "请补充故事梗概")
        backend.summaries[backend.pendingSlug]!!.put("reviewStatus", "rejected")
        backend.summaries[backend.pendingSlug]!!.put("reviewNote", "请补充故事梗概")

        val vm = newVm()
        login(vm)
        val record = vm.ops.value.projectReviews[backend.pendingProjectId]
        assertNotNull(record)
        assertEquals("rejected", record?.status)
        assertEquals("请补充故事梗概", record?.note)

        val submitted = vm.submitProjectRemote(backend.pendingProjectId)
        assertTrue(submitted is OperationResult.Success)
        assertEquals(backend.pendingProjectId, (submitted as OperationResult.Success).value.id)
        assertEquals("pending", vm.ops.value.projectReviews[backend.pendingProjectId]?.status)
        assertEquals("pending", backend.details[backend.pendingSlug]!!.getString("reviewStatus"))
        val call = backend.calls.last { it.method == "POST" && it.path == "/api/v1/projects/${backend.pendingProjectId}/submit" }
        assertEquals(backend.token, call.token)
        // Hydration read the owner's project list (which included the rejected project).
        assertTrue(backend.calls.any { it.method == "GET" && it.path == "/api/v1/me/projects?page=1&limit=50" })
    }
}
