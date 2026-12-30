package com.gongmu.app.data.remote

import com.gongmu.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URISyntaxException
import java.net.URL
import java.net.UnknownHostException

sealed interface RemoteResult<out T> {
    data class Success<T>(val data: T) : RemoteResult<T>
    data class Failure(
        val message: String,
        val code: String? = null,
        val httpStatus: Int? = null,
    ) : RemoteResult<Nothing>
}

data class RemoteOtpRequest(
    val devCode: String?,
    val resendAfterSeconds: Int,
    val expiresInSeconds: Int,
)

data class RemoteUser(
    val id: String,
    val phone: String?,
    val nickname: String,
    val handle: String?,
    val avatarColor: String?,
    val bio: String?,
    val role: String,
    val profileCompleted: Boolean,
    val createdAt: Long? = null,
)

data class RemoteSession(
    val token: String,
    val user: RemoteUser,
    val needsProfile: Boolean,
)

/**
 * Minimal contract for the account endpoints of `server/`.
 * Implementations return user-facing Chinese error messages in RemoteResult.Failure.
 */
interface GongmuRemoteApi {
    suspend fun requestOtp(phone: String): RemoteResult<RemoteOtpRequest>
    suspend fun verifyOtp(phone: String, code: String): RemoteResult<RemoteSession>
    suspend fun updateProfile(token: String, nickname: String, avatarColor: String): RemoteResult<RemoteUser>
    suspend fun me(token: String): RemoteResult<RemoteUser>
    suspend fun logout(token: String): RemoteResult<Unit>

    /**
     * Raw JSON transport used by [RemoteGateway] for every non-auth endpoint.
     * Keeping a single GET/POST primitive means new server routes only need a
     * gateway method; existing fakes of the original five auth methods keep
     * compiling because these have inert defaults.
     */
    suspend fun getJson(token: String?, path: String): RemoteResult<JSONObject> =
        RemoteResult.Failure("当前服务实现不支持该接口", code = "NOT_SUPPORTED")

    suspend fun sendJson(
        token: String?,
        method: String,
        path: String,
        body: JSONObject? = null,
    ): RemoteResult<JSONObject> = RemoteResult.Failure("当前服务实现不支持该接口", code = "NOT_SUPPORTED")
}

/** Result of validating the user/build supplied API origin. */
internal sealed interface ApiBaseUrlCheck {
    data class Valid(val normalized: String) : ApiBaseUrlCheck
    data object Invalid : ApiBaseUrlCheck
    data object Insecure : ApiBaseUrlCheck
}

/**
 * Validates the service origin before any request is attempted.
 *
 * Release builds (and therefore production tokens) may only talk to `https://`.
 * Plain `http://` is kept for debug builds and local tests so developers can
 * point at a loopback/LAN mock server. Credentials, queries and fragments are
 * rejected outright: `baseUrl + path` must always stay on the configured host
 * and the path part alone must decide what is requested.
 */
internal fun checkApiBaseUrl(raw: String, allowCleartext: Boolean): ApiBaseUrlCheck {
    val candidate = raw.trim().trimEnd('/')
    if (candidate.isEmpty()) return ApiBaseUrlCheck.Invalid
    val uri = try {
        URI(candidate)
    } catch (_: URISyntaxException) {
        return ApiBaseUrlCheck.Invalid
    }
    val scheme = uri.scheme?.lowercase() ?: return ApiBaseUrlCheck.Invalid
    val isHttps = scheme == "https"
    if (!isHttps && scheme != "http") return ApiBaseUrlCheck.Invalid
    if (!isHttps && !allowCleartext) return ApiBaseUrlCheck.Insecure
    if (uri.host.isNullOrBlank() || uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) {
        return ApiBaseUrlCheck.Invalid
    }
    return ApiBaseUrlCheck.Valid(candidate)
}

/**
 * Cheap linear guard against deeply nested JSON documents which could otherwise
 * drive the recursive org.json parser into a StackOverflowError. Braces inside
 * strings are ignored. Real Gongmu envelopes stay far below [maxDepth].
 */
internal fun exceedsJsonNesting(text: String, maxDepth: Int): Boolean {
    var depth = 0
    var inString = false
    var escaped = false
    for (char in text) {
        if (inString) {
            when {
                escaped -> escaped = false
                char == '\\' -> escaped = true
                char == '"' -> inString = false
            }
            continue
        }
        when (char) {
            '"' -> inString = true
            '{', '[' -> {
                depth += 1
                if (depth > maxDepth) return true
            }
            '}', ']' -> if (depth > 0) depth -= 1
        }
    }
    return false
}

/**
 * Tiny zero-dependency HTTP client for the Gongmu REST envelope:
 * `{ok:true,data:{...}}` or `{ok:false,error:{code,message,details?,requestId}}`.
 * Blocking calls are always wrapped in Dispatchers.IO.
 */
class RemoteApiClient(
    baseUrl: String,
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 12_000,
    private val maxResponseBytes: Int = DEFAULT_MAX_RESPONSE_BYTES,
    allowCleartextBaseUrl: Boolean = BuildConfig.DEBUG,
) : GongmuRemoteApi {
    private val baseUrlCheck: ApiBaseUrlCheck = checkApiBaseUrl(baseUrl, allowCleartextBaseUrl)

    override suspend fun requestOtp(phone: String): RemoteResult<RemoteOtpRequest> = call {
        request(
            method = "POST",
            path = "/api/v1/auth/otp/request",
            body = JSONObject().put("phone", phone),
        ).mapData { data ->
            RemoteOtpRequest(
                devCode = data.textOrNull("devCode"),
                resendAfterSeconds = data.optInt("resendAfterSeconds", 60),
                expiresInSeconds = data.optInt("expiresInSeconds", 300),
            )
        }
    }

    override suspend fun verifyOtp(phone: String, code: String): RemoteResult<RemoteSession> = call {
        val result = request(
            method = "POST",
            path = "/api/v1/auth/otp/verify",
            body = JSONObject().put("phone", phone).put("code", code),
        )
        when (result) {
            is RemoteResult.Failure -> result
            is RemoteResult.Success -> {
                val data = result.data
                val token = data.optString("token")
                val user = data.optJSONObject("user")?.toRemoteUser()
                if (token.isBlank() || user == null) {
                    RemoteResult.Failure("服务返回的数据不完整，请稍后重试", code = "BAD_RESPONSE")
                } else {
                    RemoteResult.Success(
                        RemoteSession(
                            token = token,
                            user = user,
                            needsProfile = data.optBoolean("needsProfile", !user.profileCompleted),
                        ),
                    )
                }
            }
        }
    }

    override suspend fun updateProfile(
        token: String,
        nickname: String,
        avatarColor: String,
    ): RemoteResult<RemoteUser> = call {
        val result = request(
            // Android HttpURLConnection does not allow PATCH on every version;
            // the server exposes POST /api/v1/me as an alias for PATCH.
            method = "POST",
            path = "/api/v1/me",
            body = JSONObject().put("nickname", nickname).put("avatarColor", avatarColor),
            token = token,
        )
        result.mapData { data ->
            data.optJSONObject("user")?.toRemoteUser()
                ?: return@mapData null
        }
    }

    override suspend fun me(token: String): RemoteResult<RemoteUser> = call {
        request(method = "GET", path = "/api/v1/me", token = token).mapData { data ->
            data.optJSONObject("user")?.toRemoteUser()
        }
    }

    override suspend fun logout(token: String): RemoteResult<Unit> = call {
        when (val result = request(method = "POST", path = "/api/v1/auth/logout", token = token)) {
            is RemoteResult.Failure -> result
            is RemoteResult.Success -> RemoteResult.Success(Unit)
        }
    }

    override suspend fun getJson(token: String?, path: String): RemoteResult<JSONObject> = call {
        request(method = "GET", path = path, token = token)
    }

    override suspend fun sendJson(
        token: String?,
        method: String,
        path: String,
        body: JSONObject?,
    ): RemoteResult<JSONObject> = call {
        request(method = method, path = path, body = body, token = token)
    }

    private suspend fun <T> call(block: suspend () -> RemoteResult<T>): RemoteResult<T> =
        withContext(Dispatchers.IO) {
            try {
                block()
            } catch (_: SocketTimeoutException) {
                RemoteResult.Failure("连接共幕服务超时，请稍后重试", code = "TIMEOUT")
            } catch (_: UnknownHostException) {
                RemoteResult.Failure("无法连接共幕服务，请检查网络后重试", code = "NETWORK_ERROR")
            } catch (_: Exception) {
                RemoteResult.Failure("无法连接共幕服务，请检查网络后重试", code = "NETWORK_ERROR")
            }
        }

    private fun <T, R> RemoteResult<T>.mapData(transform: (JSONObject) -> R?): RemoteResult<R> {
        if (this is RemoteResult.Failure) return this
        val success = this as RemoteResult.Success
        val data = success.data as? JSONObject ?: JSONObject()
        val mapped = transform(data)
        return if (mapped == null) {
            RemoteResult.Failure("服务返回的数据不完整，请稍后重试", code = "BAD_RESPONSE")
        } else {
            RemoteResult.Success(mapped)
        }
    }

    private fun request(
        method: String,
        path: String,
        body: JSONObject? = null,
        token: String? = null,
    ): RemoteResult<JSONObject> {
        val baseUrl = when (val check = baseUrlCheck) {
            is ApiBaseUrlCheck.Valid -> check.normalized
            ApiBaseUrlCheck.Insecure -> return RemoteResult.Failure(
                "共幕服务地址未使用 HTTPS，已拒绝连接",
                code = "INSECURE_TRANSPORT",
            )
            ApiBaseUrlCheck.Invalid -> return RemoteResult.Failure(
                "无法连接共幕服务，请检查网络后重试",
                code = "NETWORK_ERROR",
            )
        }
        if (!isSafeRequestPath(path)) {
            return RemoteResult.Failure("请求地址无效", code = "BAD_REQUEST")
        }
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                useCaches = false
                // Never auto-follow redirects. HttpURLConnection keeps the
                // caller's headers (including Authorization) when it follows a
                // Location, so a 30x to another origin would leak the bearer
                // token (and could silently re-target POST/PUT/DELETE).
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                if (token != null) setRequestProperty("Authorization", "Bearer $token")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
            }
            val status = connection.responseCode
            if (status in 300..399) {
                return RemoteResult.Failure(
                    "服务返回了重定向，已拒绝跟随",
                    code = "REDIRECT_BLOCKED",
                    httpStatus = status,
                )
            }
            if (connection.contentLengthLong > maxResponseBytes) {
                return RemoteResult.Failure(
                    "服务响应过大，已拒绝处理",
                    code = "RESPONSE_TOO_LARGE",
                    httpStatus = status,
                )
            }
            val text = readResponseText(connection, status)
                ?: return RemoteResult.Failure(
                    "服务响应过大，已拒绝处理",
                    code = "RESPONSE_TOO_LARGE",
                    httpStatus = status,
                )
            if (exceedsJsonNesting(text, MAX_JSON_NESTING_DEPTH)) {
                return RemoteResult.Failure("服务响应格式异常", code = "BAD_RESPONSE", httpStatus = status)
            }
            val parsed = try {
                JSONObject(text)
            } catch (_: Exception) {
                null
            } catch (_: StackOverflowError) {
                null
            }
            val json = parsed
                ?: return RemoteResult.Failure("服务响应异常（HTTP $status）", code = "BAD_RESPONSE", httpStatus = status)
            if (status in 200..299 && json.optBoolean("ok", false)) {
                return RemoteResult.Success(json.optJSONObject("data") ?: JSONObject())
            }
            val error = json.optJSONObject("error")
            RemoteResult.Failure(
                message = error?.optString("message")?.takeIf { it.isNotBlank() } ?: "请求失败（HTTP $status）",
                code = error?.optString("code")?.takeIf { it.isNotBlank() },
                httpStatus = status,
            )
        } catch (e: SocketTimeoutException) {
            RemoteResult.Failure("连接共幕服务超时，请稍后重试", code = "TIMEOUT")
        } catch (e: Exception) {
            RemoteResult.Failure("无法连接共幕服务，请检查网络后重试", code = "NETWORK_ERROR")
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Reads at most [maxResponseBytes] of the response (success OR error body).
     * Returns null as soon as the limit would be exceeded; the caller turns that
     * into a RESPONSE_TOO_LARGE failure. A declared Content-Length is already
     * checked before this runs, but chunked/compressed responses are covered
     * here by the real byte count.
     */
    private fun readResponseText(connection: HttpURLConnection, status: Int): String? {
        val stream: InputStream = (if (status in 200..299) connection.inputStream else connection.errorStream)
            ?: return ""
        stream.use { input ->
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(8 * 1024)
            while (true) {
                val read = input.read(chunk)
                if (read < 0) break
                if (buffer.size() + read > maxResponseBytes) return null
                buffer.write(chunk, 0, read)
            }
            return String(buffer.toByteArray(), Charsets.UTF_8)
        }
    }

    private fun isSafeRequestPath(path: String): Boolean {
        if (!path.startsWith("/") || path.startsWith("//")) return false
        return path.none { it.isWhitespace() || it.code < 0x20 || it.code == 0x7f || it == '\\' }
    }

    companion object {
        /** Upper bound for every JSON response, including account exports. */
        const val DEFAULT_MAX_RESPONSE_BYTES: Int = 8 * 1024 * 1024
        const val MAX_JSON_NESTING_DEPTH: Int = 64
    }
}

private fun JSONObject.toRemoteUser(): RemoteUser? {
    return parseRemoteUser(this)
}
