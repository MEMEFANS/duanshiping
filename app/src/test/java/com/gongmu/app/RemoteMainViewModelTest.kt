package com.gongmu.app

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.gongmu.app.data.AppRepository
import com.gongmu.app.data.AVATAR_COLORS
import com.gongmu.app.data.DEMO_PHONE
import com.gongmu.app.data.MainViewModel
import com.gongmu.app.data.OperationResult
import com.gongmu.app.data.PhoneAuthResult
import com.gongmu.app.data.remote.GongmuRemoteApi
import com.gongmu.app.data.remote.RemoteOtpRequest
import com.gongmu.app.data.remote.RemoteResult
import com.gongmu.app.data.remote.RemoteSession
import com.gongmu.app.data.remote.RemoteSessionStore
import com.gongmu.app.data.remote.RemoteUser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
class RemoteMainViewModelTest {
    private lateinit var app: Application
    private val token = "b".repeat(48)

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("gongmu_demo_store", 0).edit().clear().commit()
        app.getSharedPreferences("gongmu_remote_session_v1", 0).edit().clear().commit()
    }

    private class FakeRemoteApi(
        var requestResult: RemoteResult<RemoteOtpRequest> = RemoteResult.Success(
            RemoteOtpRequest(devCode = "123456", resendAfterSeconds = 60, expiresInSeconds = 300),
        ),
        var verifyResult: RemoteResult<RemoteSession>,
        var updateResult: RemoteResult<RemoteUser>,
        var meResult: RemoteResult<RemoteUser>,
    ) : GongmuRemoteApi {
        var requestCalls = 0
        var verifyCalls = 0
        var logoutCalls = 0
        var lastPhone: String? = null
        var lastNickname: String? = null
        var lastAvatar: String? = null

        override suspend fun requestOtp(phone: String): RemoteResult<RemoteOtpRequest> {
            requestCalls++
            lastPhone = phone
            return requestResult
        }

        override suspend fun verifyOtp(phone: String, code: String): RemoteResult<RemoteSession> {
            verifyCalls++
            lastPhone = phone
            return verifyResult
        }

        override suspend fun updateProfile(
            token: String,
            nickname: String,
            avatarColor: String,
        ): RemoteResult<RemoteUser> {
            lastNickname = nickname
            lastAvatar = avatarColor
            return updateResult
        }

        override suspend fun me(token: String): RemoteResult<RemoteUser> = meResult

        override suspend fun logout(token: String): RemoteResult<Unit> {
            logoutCalls++
            return RemoteResult.Success(Unit)
        }
    }

    private fun user(
        nickname: String,
        completed: Boolean,
        handle: String? = "@远程作者",
        avatarColor: String? = AVATAR_COLORS[2],
    ) = RemoteUser(
        id = "u_remote_1",
        phone = "13900002222",
        nickname = nickname,
        handle = handle,
        avatarColor = avatarColor,
        bio = "远程简介",
        role = "user",
        profileCompleted = completed,
    )

    private fun pendingApi(
        verify: RemoteSession = RemoteSession(token, user("待完善", completed = false, handle = null, avatarColor = null), true),
    ) = FakeRemoteApi(
        verifyResult = RemoteResult.Success(verify),
        updateResult = RemoteResult.Success(user("远程新作者", completed = true)),
        meResult = RemoteResult.Success(user("远程新作者", completed = true)),
    )

    @Test
    fun remoteRegistrationCompletesProfileStoresSessionAndLogoutClearsIt() = runBlocking {
        val api = pendingApi()
        val store = RemoteSessionStore(app)
        val vm = MainViewModel(app, api, store)
        assertTrue(vm.isRemoteMode)
        assertNull(vm.activePhone.value)

        val requested = vm.requestRemoteVerificationCode("13900002222")
        assertTrue(requested is OperationResult.Success)
        assertEquals("123456", (requested as OperationResult.Success).value)
        assertEquals("13900002222", api.lastPhone)

        val verified = vm.verifyRemotePhoneCode("13900002222", "123456")
        assertTrue(verified is OperationResult.Success)
        assertTrue((verified as OperationResult.Success).value is PhoneAuthResult.NeedsProfile)
        assertNull("NeedsProfile must not enter the authenticated app", vm.activePhone.value)
        assertTrue(vm.completeRemoteRegistration("13900002222", "短", AVATAR_COLORS[0]) is OperationResult.Failure)
        assertNull(vm.activePhone.value)

        val completed = vm.completeRemoteRegistration("13900002222", "远程新作者", AVATAR_COLORS[2])
        assertTrue(completed is OperationResult.Success)
        assertEquals("13900002222", vm.activePhone.value)
        assertEquals("远程新作者", vm.data.value.user.name)
        assertEquals(AVATAR_COLORS[2], vm.data.value.user.avatarColor)
        assertEquals("@远程作者", vm.data.value.user.handle)
        assertEquals("远程新作者", api.lastNickname)
        assertEquals(AVATAR_COLORS[2], api.lastAvatar)
        assertTrue(vm.data.value.creators.any { it.id == vm.data.value.user.id && it.name == "远程新作者" })
        assertTrue(vm.data.value.projects.none { it.creatorId == vm.data.value.user.id })
        assertEquals(token, store.load()?.token)
        assertEquals("13900002222", store.load()?.phone)

        vm.logout()
        assertNull(vm.activePhone.value)
        assertNull(store.load())
    }

    @Test
    fun remoteExistingUserLogsInDirectlyAndSessionRestoresOnNextLaunch() {
        val existing = RemoteSession(
            token,
            user("远程老作者", completed = true),
            needsProfile = false,
        )
        val api = FakeRemoteApi(
            verifyResult = RemoteResult.Success(existing),
            updateResult = RemoteResult.Success(user("远程老作者", completed = true)),
            meResult = RemoteResult.Success(user("远程老作者", completed = true, handle = "@同步作者")),
        )
        val store = RemoteSessionStore(app)
        val first = MainViewModel(app, api, store)
        val login = runBlocking { first.verifyRemotePhoneCode("13900002222", "123456") }
        assertTrue(login is OperationResult.Success)
        assertTrue((login as OperationResult.Success).value is PhoneAuthResult.LoggedIn)
        assertEquals("远程老作者", first.data.value.user.name)
        assertEquals(token, store.load()?.token)

        val restored = MainViewModel(app, api, store)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("13900002222", restored.activePhone.value)
        assertEquals("@同步作者", restored.data.value.user.handle)
        assertTrue(api.meResult is RemoteResult.Success)
    }

    @Test
    fun reusedPhoneAccountRemainsLocalButRemoteSessionIsRequired() {
        val repo = AppRepository(app)
        repo.ensureDemoAccount()
        repo.setActivePhone(DEMO_PHONE) // local demo session must NOT bypass remote auth
        val api = pendingApi()
        val store = RemoteSessionStore(app)
        val untouched = MainViewModel(app, api, store)
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(untouched.activePhone.value)

        store.save("c".repeat(48), DEMO_PHONE)
        api.meResult = RemoteResult.Failure("登录状态无效或已过期", code = "UNAUTHENTICATED", httpStatus = 401)
        val expired = MainViewModel(app, api, store)
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(expired.activePhone.value)
        assertNull(store.load())
    }

    @Test
    fun remoteValidationAndServerFailuresDoNotLogUserIn() = runBlocking {
        val api = FakeRemoteApi(
            verifyResult = RemoteResult.Failure("验证码不正确或已过期", code = "OTP_INVALID", httpStatus = 400),
            updateResult = RemoteResult.Failure("未登录", code = "UNAUTHENTICATED", httpStatus = 401),
            meResult = RemoteResult.Failure("未登录", code = "UNAUTHENTICATED", httpStatus = 401),
        )
        val vm = MainViewModel(app, api, RemoteSessionStore(app))
        assertTrue(vm.requestRemoteVerificationCode("12345") is OperationResult.Failure)
        assertTrue(vm.verifyRemotePhoneCode("13900002222", "12") is OperationResult.Failure)
        assertEquals(0, api.verifyCalls)
        assertTrue(vm.completeRemoteRegistration("13900002222", "无验证", AVATAR_COLORS[0]) is OperationResult.Failure)

        val failed = vm.verifyRemotePhoneCode("13900002222", "000000")
        assertTrue(failed is OperationResult.Failure)
        assertEquals("验证码不正确或已过期", (failed as OperationResult.Failure).message)
        assertNull(vm.activePhone.value)
    }
}
