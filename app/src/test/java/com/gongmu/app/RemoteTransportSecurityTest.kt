package com.gongmu.app

import com.gongmu.app.data.remote.ApiBaseUrlCheck
import com.gongmu.app.data.remote.RemoteApiClient
import com.gongmu.app.data.remote.RemoteResult
import com.gongmu.app.data.remote.checkApiBaseUrl
import com.gongmu.app.data.remote.exceedsJsonNesting
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * Adversarial transport tests: cleartext release protection, redirect/token
 * leakage, response-size and JSON-nesting DoS limits and request path checks.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class RemoteTransportSecurityTest {

    private data class RecordedRequest(val method: String, val path: String, val headers: Map<String, String>)

    private data class TestResponse(
        val status: Int,
        val body: String,
        val headers: Map<String, String> = emptyMap(),
        val contentLength: Boolean = true,
    )

    private class TestHttpServer(
        private val handler: (RecordedRequest) -> TestResponse,
    ) {
        private val socket = ServerSocket(0, 20, InetAddress.getByName("127.0.0.1"))
        val baseUrl: String = "http://127.0.0.1:${socket.localPort}"
        val requests = CopyOnWriteArrayList<RecordedRequest>()
        private val worker = thread(isDaemon = true, name = "gongmu-sec-http") {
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
                        val request = RecordedRequest(method, path, headers.toMap())
                        requests.add(request)
                        val response = handler(request)
                        val responseBytes = response.body.toByteArray(Charsets.UTF_8)
                        val out = StringBuilder()
                        out.append("HTTP/1.1 ${response.status} X\r\n")
                        out.append("Content-Type: application/json\r\n")
                        if (response.contentLength) out.append("Content-Length: ${responseBytes.size}\r\n")
                        response.headers.forEach { (name, value) -> out.append("$name: $value\r\n") }
                        out.append("Connection: close\r\n\r\n")
                        connection.getOutputStream().let { stream ->
                            stream.write(out.toString().toByteArray(Charsets.US_ASCII))
                            stream.write(responseBytes)
                            stream.flush()
                        }
                    }
                } catch (_: Exception) {
                    // A broken test connection must not kill the accept loop.
                }
            }
        }

        fun close() {
            runCatching { socket.close() }
            worker.join(1000)
        }
    }

    @Test
    fun cleartextBaseUrlIsRejectedUnlessExplicitlyAllowed() = runBlocking {
        // Default for release builds is allowCleartextBaseUrl = BuildConfig.DEBUG.
        // Unit tests compile the debug variant, so pass false explicitly to model release.
        val client = RemoteApiClient(
            "http://127.0.0.1:1",
            connectTimeoutMs = 50,
            readTimeoutMs = 50,
            allowCleartextBaseUrl = false,
        )
        val result = client.getJson(null, "/api/v1/ops/public")
        assertTrue(result is RemoteResult.Failure)
        assertEquals("INSECURE_TRANSPORT", (result as RemoteResult.Failure).code)
        assertEquals(null, result.httpStatus)

        assertTrue(checkApiBaseUrl("http://api.example.com", allowCleartext = false) is ApiBaseUrlCheck.Insecure)
        val https = checkApiBaseUrl("https://api.example.com/base/", allowCleartext = false)
        assertTrue(https is ApiBaseUrlCheck.Valid)
        assertEquals("https://api.example.com/base", (https as ApiBaseUrlCheck.Valid).normalized)
        val debugHttp = checkApiBaseUrl("http://10.0.2.2:8080", allowCleartext = true)
        assertTrue(debugHttp is ApiBaseUrlCheck.Valid)

        listOf(
            "https://user:pass@api.example.com",
            "https://api.example.com/?x=1",
            "https://api.example.com/#fragment",
            "https://",
            "ftp://api.example.com",
            "api.example.com",
            "",
            "https://api.example.com:notaport",
        ).forEach { raw ->
            assertTrue("expected Invalid for '$raw'", checkApiBaseUrl(raw, allowCleartext = false) is ApiBaseUrlCheck.Invalid)
        }
    }

    @Test
    fun redirectIsNeverFollowedAndBearerTokenIsNotSentToAnotherOrigin() {
        val token = "s".repeat(48)
        val destination = TestHttpServer { TestResponse(200, """{"ok":true,"data":{"user":{"id":"u_1","nickname":"x"}}}""") }
        val origin = TestHttpServer {
            TestResponse(
                status = 302,
                body = """{"ok":false,"error":{"code":"MOVED","message":"moved"}}""",
                headers = mapOf("Location" to "${destination.baseUrl}/api/v1/me"),
            )
        }
        try {
            runBlocking {
                val result = RemoteApiClient(origin.baseUrl).me(token)
                assertTrue(result is RemoteResult.Failure)
                assertEquals("REDIRECT_BLOCKED", (result as RemoteResult.Failure).code)
                assertEquals(302, result.httpStatus)
            }
            assertEquals(1, origin.requests.size)
            assertEquals("Bearer $token", origin.requests.first().headers["authorization"])
            assertTrue(
                "redirect target must never be contacted (Authorization would leak): ${destination.requests}",
                destination.requests.isEmpty(),
            )
        } finally {
            origin.close()
            destination.close()
        }
    }

    @Test
    fun oversizedResponseIsRejected() {
        // contentLength = false -> no Content-Length header, so the streaming byte
        // counter (not just the declared length fast-path) must reject the body.
        val server = TestHttpServer {
            TestResponse(200, """{"ok":true,"data":{"pad":"${"a".repeat(4096)}"}}""", contentLength = false)
        }
        try {
            runBlocking {
                val client = RemoteApiClient(server.baseUrl, maxResponseBytes = 256)
                val result = client.getJson(null, "/api/v1/ops/public")
                assertTrue(result is RemoteResult.Failure)
                assertEquals("RESPONSE_TOO_LARGE", (result as RemoteResult.Failure).code)
                assertEquals(200, result.httpStatus)
            }
            // The complete oversized body must not have been consumed into a parsed result.
            assertEquals(1, server.requests.size)
        } finally {
            server.close()
        }
    }

    @Test
    fun oversizedErrorBodyIsRejectedToo() {
        val server = TestHttpServer {
            TestResponse(500, """{"ok":false,"error":{"code":"E","message":"${"x".repeat(4096)}"}}""")
        }
        try {
            runBlocking {
                val client = RemoteApiClient(server.baseUrl, maxResponseBytes = 256)
                val result = client.getJson(null, "/api/v1/ops/public")
                assertTrue(result is RemoteResult.Failure)
                assertEquals("RESPONSE_TOO_LARGE", (result as RemoteResult.Failure).code)
            }
        } finally {
            server.close()
        }
    }

    @Test
    fun deeplyNestedJsonIsRejectedBeforeParsing() {
        val nested = "{\"ok\":true,\"data\":" + "[".repeat(400) + "]".repeat(400) + "}"
        val server = TestHttpServer { TestResponse(200, nested) }
        try {
            runBlocking {
                val client = RemoteApiClient(server.baseUrl)
                val result = client.getJson(null, "/api/v1/ops/public")
                assertTrue(result is RemoteResult.Failure)
                assertEquals("BAD_RESPONSE", (result as RemoteResult.Failure).code)
            }
            assertTrue(exceedsJsonNesting(nested, RemoteApiClient.MAX_JSON_NESTING_DEPTH))
            assertFalse(exceedsJsonNesting("""{"a":"[[[[{{{{ not real nesting }}}}]]]]"}""", 2))
            assertFalse(exceedsJsonNesting("""{"ok":true,"data":{"items":[{"id":"p_1"}]}}""", 8))
        } finally {
            server.close()
        }
    }

    @Test
    fun unsafeRequestPathsAreRejectedWithoutSendingTheToken() {
        val server = TestHttpServer { TestResponse(200, """{"ok":true,"data":{}}""") }
        try {
            runBlocking {
                val client = RemoteApiClient(server.baseUrl)
                val token = "t".repeat(48)
                listOf(
                    "//evil.example/api/v1/me",
                    "relative/path",
                    "/api/v1/me\r\nX-Injected: 1",
                    "/api/v1/me with space",
                    "/api/v1/me\\evil",
                ).forEach { path ->
                    val result = client.getJson(token, path)
                    assertTrue("expected Failure for '$path'", result is RemoteResult.Failure)
                    assertEquals("BAD_REQUEST", (result as RemoteResult.Failure).code)
                }
            }
            assertTrue("no unsafe path may reach the network: ${server.requests}", server.requests.isEmpty())
        } finally {
            server.close()
        }
    }
}
