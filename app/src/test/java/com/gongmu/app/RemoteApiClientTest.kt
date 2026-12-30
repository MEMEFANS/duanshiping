package com.gongmu.app

import com.gongmu.app.data.remote.RemoteApiClient
import com.gongmu.app.data.remote.RemoteResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class RemoteApiClientTest {
    private var server: TinyHttpServer? = null

    @After
    fun tearDown() {
        server?.close()
    }

    private fun start(handler: (path: String, method: String, body: String, auth: String?) -> Triple<Int, String, String>): String {
        val created = TinyHttpServer(handler)
        server = created
        return created.baseUrl
    }

    /** Small real HTTP/1.1 server using only java.net.ServerSocket (Android unit-test friendly). */
    private class TinyHttpServer(
        private val handler: (String, String, String, String?) -> Triple<Int, String, String>,
    ) {
        private val socket = ServerSocket(0, 20, InetAddress.getByName("127.0.0.1"))
        val baseUrl: String = "http://127.0.0.1:${socket.localPort}"
        private val worker = thread(isDaemon = true, name = "gongmu-test-http") {
            while (!socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (_: SocketException) {
                    break
                }
                try {
                    client.use { connection ->
                        val input = connection.getInputStream().buffered()
                        fun readLine(): String? {
                            val buffer = ByteArrayOutputStream()
                            while (true) {
                                val b = input.read()
                                if (b < 0) return if (buffer.size() == 0) null else buffer.toString("UTF-8")
                                if (b == '\n'.code) {
                                    val bytes = buffer.toByteArray()
                                    val length = if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) bytes.size - 1 else bytes.size
                                    return String(bytes, 0, length, Charsets.UTF_8)
                                }
                                buffer.write(b)
                            }
                        }
                        val requestLine = readLine() ?: return@use
                        val parts = requestLine.split(" ")
                        val method = parts.getOrElse(0) { "" }
                        val path = parts.getOrElse(1) { "" }
                        val headers = mutableMapOf<String, String>()
                        while (true) {
                            val line = readLine() ?: break
                            if (line.isEmpty()) break
                            val index = line.indexOf(':')
                            if (index > 0) headers[line.substring(0, index).trim().lowercase()] = line.substring(index + 1).trim()
                        }
                        val length = headers["content-length"]?.toIntOrNull() ?: 0
                        val bodyBytes = ByteArray(length)
                        var offset = 0
                        while (offset < length) {
                            val read = input.read(bodyBytes, offset, length - offset)
                            if (read < 0) break
                            offset += read
                        }
                        val body = String(bodyBytes, 0, offset, Charsets.UTF_8)
                        val (status, contentType, response) = handler(path, method, body, headers["authorization"])
                        val responseBytes = response.toByteArray(Charsets.UTF_8)
                        val reason = if (status in 200..299) "OK" else "ERROR"
                        val head = "HTTP/1.1 $status $reason\r\nContent-Type: $contentType\r\nContent-Length: ${responseBytes.size}\r\nConnection: close\r\n\r\n"
                        connection.getOutputStream().let { out ->
                            out.write(head.toByteArray(Charsets.US_ASCII))
                            out.write(responseBytes)
                            out.flush()
                        }
                    }
                } catch (_: Exception) {
                    // Test server: a broken client connection must not stop accepting later requests.
                }
            }
        }

        fun close() {
            try {
                socket.close()
            } catch (_: Exception) {
                // ignore
            }
            worker.join(1000)
        }
    }

    @Test
    fun otpVerifyProfileAndMeUseDocumentedEnvelope() = runBlocking {
        val seen = mutableListOf<String>()
        val base = start { path, method, body, auth ->
            seen += "$method $path auth=${auth.orEmpty()} body=$body"
            when (path) {
                "/api/v1/auth/otp/request" -> Triple(
                    200,
                    "application/json",
                    """{"ok":true,"data":{"provider":"mock","expiresInSeconds":300,"resendAfterSeconds":60,"devCode":"123456"}}""",
                )
                "/api/v1/auth/otp/verify" -> Triple(
                    200,
                    "application/json",
                    """{"ok":true,"data":{"token":"${"a".repeat(48)}","user":{"id":"u_1","phone":"13900009999","nickname":"待完善","handle":null,"avatarColor":null,"bio":null,"role":"user","profileCompleted":false},"needsProfile":true}}""",
                )
                "/api/v1/me" -> Triple(
                    200,
                    "application/json",
                    """{"ok":true,"data":{"user":{"id":"u_1","phone":"13900009999","nickname":"远程新作者","handle":"@远程作者","avatarColor":"#2E9B8F","bio":"你好","role":"user","profileCompleted":true},"needsProfile":false}}""",
                )
                else -> Triple(404, "application/json", """{"ok":false,"error":{"code":"NOT_FOUND","message":"not here"}}""")
            }
        }
        val client = RemoteApiClient("$base/")

        val otp = client.requestOtp("13900009999")
        assertTrue(otp is RemoteResult.Success)
        assertEquals("123456", (otp as RemoteResult.Success).data.devCode)
        assertEquals(60, otp.data.resendAfterSeconds)
        assertTrue(seen.first().contains("\"phone\":\"13900009999\""))

        val verify = client.verifyOtp("13900009999", "123456")
        assertTrue(verify is RemoteResult.Success)
        val session = (verify as RemoteResult.Success).data
        assertEquals("a".repeat(48), session.token)
        assertTrue(session.needsProfile)
        assertEquals("待完善", session.user.nickname)

        val profile = client.updateProfile("a".repeat(48), "远程新作者", "#2E9B8F")
        assertTrue("profile=$profile seen=$seen", profile is RemoteResult.Success)
        assertEquals("远程新作者", (profile as RemoteResult.Success).data.nickname)
        assertTrue(seen.any { it.startsWith("POST /api/v1/me auth=Bearer ${"a".repeat(48)}") })
        assertTrue(seen.any { it.contains("远程新作者") })

        val me = client.me("a".repeat(48))
        assertTrue(me is RemoteResult.Success)
        assertEquals("@远程作者", (me as RemoteResult.Success).data.handle)
        assertEquals(true, me.data.bio?.isNotBlank())
        assertTrue(seen.any { it.startsWith("GET /api/v1/me auth=Bearer ${"a".repeat(48)}") })
        val loggedOut = client.logout("a".repeat(48))
        assertTrue(loggedOut is RemoteResult.Failure)
        assertEquals("NOT_FOUND", (loggedOut as RemoteResult.Failure).code)
    }

    @Test
    fun errorEnvelopeAndBadJsonBecomeUserFacingFailures() = runBlocking {
        var mode = "error"
        val base = start { _, _, _, _ ->
            if (mode == "error") {
                Triple(400, "application/json", """{"ok":false,"error":{"code":"OTP_INVALID","message":"验证码不正确或已过期","requestId":"r_1"}}""")
            } else {
                Triple(502, "text/html", "<html>Bad Gateway</html>")
            }
        }
        val client = RemoteApiClient(base)
        val error = client.verifyOtp("13900009999", "000000")
        assertTrue(error is RemoteResult.Failure)
        assertEquals("验证码不正确或已过期", (error as RemoteResult.Failure).message)
        assertEquals("OTP_INVALID", error.code)
        assertEquals(400, error.httpStatus)

        mode = "html"
        val bad = client.requestOtp("13900009999")
        assertTrue(bad is RemoteResult.Failure)
        assertEquals("BAD_RESPONSE", (bad as RemoteResult.Failure).code)
        assertEquals(502, bad.httpStatus)
    }

    @Test
    fun invalidBaseUrlFailsSafelyWithoutThrowing() = runBlocking {
        val client = RemoteApiClient("not-a-url")
        val result = client.requestOtp("13900009999")
        assertTrue(result is RemoteResult.Failure)
        assertEquals("NETWORK_ERROR", (result as RemoteResult.Failure).code)
    }

    @Test
    fun genericJsonTransportKeepsMethodPathTokenAndBody() = runBlocking {
        val seen = mutableListOf<String>()
        val token = "z".repeat(48)
        val base = start { path, method, body, auth ->
            seen += "$method $path auth=${auth.orEmpty()} body=$body"
            when {
                method == "GET" && path == "/api/v1/me/favorites" -> Triple(
                    200,
                    "application/json",
                    """{"ok":true,"data":{"items":[],"total":0}}""",
                )
                method == "PUT" && path == "/api/v1/projects/p_1/favorite" -> Triple(
                    200,
                    "application/json",
                    """{"ok":true,"data":{"favorited":true,"projectId":"p_1"}}""",
                )
                method == "DELETE" && path == "/api/v1/projects/p_1/favorite" -> Triple(
                    200,
                    "application/json",
                    """{"ok":true,"data":{"favorited":false,"projectId":"p_1"}}""",
                )
                method == "POST" && path == "/api/v1/comments/c_1/like" -> Triple(
                    200,
                    "application/json",
                    """{"ok":true,"data":{"commentId":"c_1","liked":true,"likeCount":3}}""",
                )
                else -> Triple(404, "application/json", """{"ok":false,"error":{"code":"NOT_FOUND","message":"not here"}}""")
            }
        }
        val client = RemoteApiClient(base)

        val favorites = client.getJson(token, "/api/v1/me/favorites")
        assertTrue(favorites is RemoteResult.Success)
        assertEquals(0, (favorites as RemoteResult.Success).data.getInt("total"))

        val put = client.sendJson(token, "PUT", "/api/v1/projects/p_1/favorite", org.json.JSONObject())
        assertTrue(put is RemoteResult.Success)
        assertTrue((put as RemoteResult.Success).data.getBoolean("favorited"))

        val delete = client.sendJson(token, "DELETE", "/api/v1/projects/p_1/favorite", null)
        assertTrue(delete is RemoteResult.Success)
        assertTrue(!(delete as RemoteResult.Success).data.getBoolean("favorited"))

        val like = client.sendJson(token, "POST", "/api/v1/comments/c_1/like", org.json.JSONObject())
        assertTrue(like is RemoteResult.Success)
        assertEquals(3, (like as RemoteResult.Success).data.getInt("likeCount"))

        assertTrue(seen.any { it == "GET /api/v1/me/favorites auth=Bearer $token body=" })
        assertTrue(seen.any { it == "PUT /api/v1/projects/p_1/favorite auth=Bearer $token body={}" })
        assertTrue(seen.any { it == "DELETE /api/v1/projects/p_1/favorite auth=Bearer $token body=" })
        assertTrue(seen.any { it == "POST /api/v1/comments/c_1/like auth=Bearer $token body={}" })
    }
}
