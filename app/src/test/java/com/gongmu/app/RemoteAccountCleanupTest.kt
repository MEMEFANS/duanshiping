package com.gongmu.app

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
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
import java.io.File

/**
 * Privacy boundary tests: logging out, a definitively rejected session and
 * account deletion must all remove the cached personal snapshot, the stored
 * session token and any exported account JSON left in the app cache.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class RemoteAccountCleanupTest {
    private lateinit var app: Application
    private lateinit var backend: RemoteTestBackend
    private lateinit var sessionStore: RemoteSessionStore

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        listOf("gongmu_demo_store", "gongmu_remote_session_v1", "gongmu_remote_cache_v1").forEach {
            app.getSharedPreferences(it, 0).edit().clear().commit()
        }
        File(app.cacheDir, "exports").deleteRecursively()
        backend = RemoteTestBackend()
        sessionStore = RemoteSessionStore(app)
    }

    private fun newVm(): MainViewModel = MainViewModel(app, backend, sessionStore)

    private fun idleMain() {
        shadowOf(Looper.getMainLooper()).idle()
    }

    private suspend fun login(vm: MainViewModel) {
        val result = vm.verifyRemotePhoneCode(backend.primary.phone!!, "123456")
        assertTrue("verify should succeed: $result", result is OperationResult.Success)
    }

    private fun plantExport(): File =
        File(app.cacheDir, "exports/gongmu-export-stale.json").apply {
            parentFile?.mkdirs()
            writeText("""{"formatVersion":1,"phone":"${backend.primary.phone}"}""")
        }

    @Test
    fun logoutClearsSessionSnapshotAndExportedPersonalData() = runBlocking {
        val vm = newVm()
        login(vm)
        assertNotNull(RemoteCacheStore(app).load(backend.primary.phone!!))
        val export = plantExport()
        assertTrue(export.exists())

        vm.logout()
        idleMain()

        assertNull(sessionStore.load())
        assertNull("offline snapshot must not outlive the logout", RemoteCacheStore(app).load(backend.primary.phone!!))
        assertFalse("exported account JSON must be removed on logout", export.exists())
        assertTrue(export.parentFile?.listFiles().orEmpty().isEmpty())
        assertNull(vm.activePhone.value)
        assertTrue(vm.data.value.projects.isEmpty())
        assertTrue(vm.data.value.orders.isEmpty())
        assertEquals("", vm.data.value.user.id)
    }

    @Test
    fun definitivelyRejectedSessionClearsSnapshotAndExportedPersonalData() {
        runBlocking {
            val first = newVm()
            login(first)
        }
        idleMain()
        assertNotNull(RemoteCacheStore(app).load(backend.primary.phone!!))
        val export = plantExport()

        backend.meFailure = RemoteResult.Failure("登录状态无效或已过期", code = "UNAUTHENTICATED", httpStatus = 401)
        val expired = newVm()
        idleMain()

        assertNull(expired.activePhone.value)
        assertNull(sessionStore.load())
        assertNull("401 must drop the cached snapshot", RemoteCacheStore(app).load(backend.primary.phone!!))
        assertFalse("401 must drop exported personal data", export.exists())
        assertTrue(expired.data.value.projects.isEmpty())
        assertTrue(expired.data.value.orders.isEmpty())
    }

    @Test
    fun accountDeletionAlsoClearsExportedPersonalData() = runBlocking {
        val vm = newVm()
        login(vm)
        assertNotNull(RemoteCacheStore(app).load(backend.primary.phone!!))
        val export = plantExport()

        assertTrue(vm.requestAccountDeletionRemote() is OperationResult.Success)
        val confirmed = vm.confirmAccountDeletionRemote("123456")
        assertTrue("deletion should succeed: $confirmed", confirmed is OperationResult.Success)
        assertTrue(backend.accountDeleted)
        assertNull(sessionStore.load())
        assertNull(RemoteCacheStore(app).load(backend.primary.phone!!))
        assertFalse("exported account JSON must be removed on deletion", export.exists())
        assertTrue(export.parentFile?.listFiles().orEmpty().isEmpty())
    }
}
