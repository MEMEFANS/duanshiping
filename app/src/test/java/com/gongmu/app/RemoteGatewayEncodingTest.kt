package com.gongmu.app

import com.gongmu.app.data.remote.GongmuRemoteApi
import com.gongmu.app.data.remote.RemoteGateway
import com.gongmu.app.data.remote.RemoteOtpRequest
import com.gongmu.app.data.remote.RemoteResult
import com.gongmu.app.data.remote.RemoteSession
import com.gongmu.app.data.remote.RemoteUser
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Server-supplied identifiers (slugs, project ids, report ids, moderation ids,
 * search text) must stay inside a single encoded path segment / query value.
 * They must never be able to add a path segment, a query parameter or a
 * fragment to the request the authenticated client sends.
 */
class RemoteGatewayEncodingTest {

    private class RecordingApi : GongmuRemoteApi {
        val calls = mutableListOf<String>()

        override suspend fun requestOtp(phone: String): RemoteResult<RemoteOtpRequest> = unused()
        override suspend fun verifyOtp(phone: String, code: String): RemoteResult<RemoteSession> = unused()
        override suspend fun updateProfile(token: String, nickname: String, avatarColor: String): RemoteResult<RemoteUser> = unused()
        override suspend fun me(token: String): RemoteResult<RemoteUser> = unused()
        override suspend fun logout(token: String): RemoteResult<Unit> = unused()

        override suspend fun getJson(token: String?, path: String): RemoteResult<JSONObject> {
            calls += "GET $path"
            return RemoteResult.Success(JSONObject())
        }

        override suspend fun sendJson(
            token: String?,
            method: String,
            path: String,
            body: JSONObject?,
        ): RemoteResult<JSONObject> {
            calls += "$method $path"
            return RemoteResult.Success(JSONObject())
        }

        private fun <T> unused(): RemoteResult<T> = RemoteResult.Failure("unused")
    }

    @Test
    fun serverSuppliedIdsCannotInjectPathSegmentsQueriesOrFragments() = runBlocking {
        val api = RecordingApi()
        val gateway = RemoteGateway(api)

        gateway.project("tok", "../../admin/users?role=admin#x")
        gateway.comments("tok", "a b&c=d")
        gateway.analytics("tok", "p_1/../p_2")
        gateway.adminResolveModeration("tok", "../../x/y?z=1", approve = true)
        gateway.adminAuditLogs("tok", limit = 8)
        gateway.adminUsers("tok", query = "x&limit=999 #y", page = 2, limit = 30)
        gateway.adminReports("tok", status = "open&limit=9999")

        assertEquals(
            listOf(
                "GET /api/v1/projects/..%2F..%2Fadmin%2Fusers%3Frole%3Dadmin%23x",
                "GET /api/v1/projects/a%20b%26c%3Dd/comments",
                "GET /api/v1/projects/p_1%2F..%2Fp_2/analytics",
                "POST /api/v1/admin/moderation/..%2F..%2Fx%2Fy%3Fz%3D1/resolve",
                "GET /api/v1/admin/audit-logs?limit=8",
                "GET /api/v1/admin/users?page=2&limit=30&q=x%26limit%3D999%20%23y",
                "GET /api/v1/admin/reports?status=open%26limit%3D9999&limit=100",
            ),
            api.calls,
        )

        api.calls.forEach { call ->
            val path = call.substringAfter(' ')
            assertFalse("raw CR/LF in '$path'", path.any { it == '\r' || it == '\n' })
            assertFalse("raw space in '$path'", ' ' in path)
            assertFalse("raw fragment in '$path'", '#' in path)
            // Only the gateway's own query strings (audit-logs/users/reports)
            // may contain a literal '?'.
            if (path.contains("/projects/") || path.contains("/moderation/")) {
                assertFalse("injected query in '$path'", '?' in path)
            }
        }
    }
}
