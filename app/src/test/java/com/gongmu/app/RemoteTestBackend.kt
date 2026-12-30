package com.gongmu.app

import com.gongmu.app.data.AVATAR_COLORS
import com.gongmu.app.data.remote.GongmuRemoteApi
import com.gongmu.app.data.remote.RemoteOtpRequest
import com.gongmu.app.data.remote.RemoteResult
import com.gongmu.app.data.remote.RemoteSession
import com.gongmu.app.data.remote.RemoteUser
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * In-memory stand-in for the Gongmu REST backend. It implements the same
 * JSON envelopes as server/src/routes and records every (method, path, body,
 * token) so tests can assert the Android layer calls the real endpoints.
 */
class RemoteTestBackend : GongmuRemoteApi {
    data class RecordedCall(val method: String, val path: String, val token: String?, val body: JSONObject?)

    val calls = mutableListOf<RecordedCall>()
    val failRules = mutableMapOf<String, RemoteResult.Failure>()

    var meFailure: RemoteResult.Failure? = null
    var verifyFailure: RemoteResult.Failure? = null
    var logoutFailure: RemoteResult.Failure? = null
    var logoutToken: String? = null
    var accountDeleted: Boolean = false
    var deletionCode: String? = null
    var deletionRequests: Int = 0

    val primary = testUser(
        id = "usr_cloud_1",
        phone = "13911112222",
        nickname = "云端用户",
        handle = "@cloud_user",
        bio = "云端简介",
        role = "user",
    )
    val secondary = testUser(
        id = "usr_cloud_2",
        phone = "13911113333",
        nickname = "另一账号",
        handle = "@other_cloud",
        bio = "另一个简介",
        role = "user",
    )
    var meUser: RemoteUser = primary

    val summaries = linkedMapOf<String, JSONObject>()
    val details = linkedMapOf<String, JSONObject>()
    val comments = mutableMapOf<String, JSONArray>()
    val analytics = mutableMapOf<String, JSONObject>()
    val creatorPages = mutableMapOf<String, JSONObject>()
    val orders = mutableListOf<JSONObject>()
    val favorites = mutableListOf<String>()
    val followingCreators = mutableListOf<String>()
    val followingSeries = mutableListOf<String>()
    val watch = mutableListOf<JSONObject>()
    val notifications = mutableListOf<JSONObject>()
    val reports = mutableListOf<JSONObject>()
    val audits = mutableListOf<JSONObject>()
    val moderation = mutableListOf<JSONObject>()
    val sessions = mutableListOf<JSONObject>()
    val adminUsers = mutableListOf<JSONObject>()
    val moderationId = "mod_remote_1"

    lateinit var ops: JSONObject
        private set

    val favoriteProjectId = "prj_remote_alpha"
    val favoriteSlug = "wu-yin-chang-an"
    val mineProjectId = "prj_remote_mine"
    val mineSlug = "my-cloud-story"
    val pendingProjectId = "prj_remote_pending"
    val pendingSlug = "my-pending-story"
    val creatorId = "usr_creator_a"
    val remoteOrderId = "ord_remote_1"
    val remoteNotificationId = "ntf_remote_1"
    val remoteReportId = "rep_remote_1"
    val tierAlphaId = "tier_alpha_1"
    val tierMineId = "tier_mine_1"

    val token: String = "r".repeat(48)
    val otherToken: String = "s".repeat(48)

    init {
        seed()
    }

    private fun nowIso(offsetDays: Long = 0, offsetSeconds: Long = 0): String =
        Instant.now().plus(offsetDays, ChronoUnit.DAYS).plus(offsetSeconds, ChronoUnit.SECONDS).truncatedTo(ChronoUnit.MILLIS).toString()

    private fun testUser(
        id: String,
        phone: String,
        nickname: String,
        handle: String,
        bio: String,
        role: String,
    ) = RemoteUser(
        id = id,
        phone = phone,
        nickname = nickname,
        handle = handle,
        avatarColor = AVATAR_COLORS[3],
        bio = bio,
        role = role,
        profileCompleted = true,
        createdAt = 1_767_000_000_000L,
    )

    private fun creatorJson(
        id: String,
        nickname: String,
        handle: String?,
        studio: String,
        specialty: String,
        verified: Boolean,
        followers: Int,
        completed: Int,
        isFollowing: Boolean,
        projects: List<JSONObject>,
    ): JSONObject = JSONObject()
        .put("id", id)
        .put("nickname", nickname)
        .put("handle", handle)
        .put("avatarColor", "#2E9B8F")
        .put("bio", "创作者简介")
        .put("studio", studio)
        .put("specialty", specialty)
        .put("verified", verified)
        .put("createdAt", nowIso(-100))
        .put("followersCount", followers)
        .put("followingCount", 1)
        .put("completedCount", completed)
        .put("projectCount", projects.size)
        .put("isFollowing", isFollowing)
        .put("projects", JSONArray(projects))

    private fun briefJson(id: String, nickname: String, handle: String?, studio: String, specialty: String, verified: Boolean, followers: Int): JSONObject =
        JSONObject()
            .put("id", id)
            .put("nickname", nickname)
            .put("handle", handle)
            .put("avatarColor", "#2E9B8F")
            .put("bio", "创作者简介")
            .put("studio", studio)
            .put("specialty", specialty)
            .put("verified", verified)
            .put("followersCount", followers)

    private fun summaryJson(
        id: String,
        slug: String,
        creatorId: String,
        title: String,
        tagline: String,
        genre: String,
        cover: String,
        goal: Int,
        raised: Int,
        supporters: Int,
        status: String,
        reviewStatus: String,
        creator: JSONObject,
    ): JSONObject {
        val detail = JSONObject()
            .put("id", id)
            .put("slug", slug)
            .put("creatorId", creatorId)
            .put("title", title)
            .put("tagline", tagline)
            .put("genre", genre)
            .put("genres", JSONArray(listOf(genre, "悬疑")))
            .put("cover", cover)
            .put("goal", goal)
            .put("raised", raised)
            .put("supporters", supporters)
            .put("endAt", nowIso(20))
            .put("status", status)
            .put("reviewStatus", reviewStatus)
            .put("reviewNote", JSONObject.NULL)
            .put("episodeCount", 8)
            .put("duration", "8–10 分钟 / 集")
            .put("createdAt", nowIso(-5))
            .put("updatedAt", nowIso(-1))
            .put("publishedAt", if (reviewStatus == "approved") nowIso(-4) else JSONObject.NULL)
            .put("creator", creator)
        val summary = JSONObject(detail.toString())
        detail.put("synopsis", "这是只在服务器数据源里存在的长篇故事梗概，用于验证 Android 端远程数据迁移是否有效。")
        detail.put("tools", JSONArray(listOf("Midjourney", "可灵 AI")))
        detail.put("creatorNote", "来自云端创作者的心里话：我们会认真完成每一集。")
        detail.put("highlights", JSONArray().put(JSONObject().put("label", "世界观").put("text", "完整世界观设定")))
        details[slug] = detail
        summaries[slug] = summary
        return summary
    }

    private fun seed() {
        val creatorBrief = briefJson(creatorId, "远端作者", "@remote_a", "远山工作室", "古风悬疑", true, 7)
        val meBrief = briefJson(primary.id, primary.nickname, primary.handle, "我的云端工作室", "科幻治愈", false, 2)

        val alpha = summaryJson(
            id = favoriteProjectId,
            slug = favoriteSlug,
            creatorId = creatorId,
            title = "云端长夜",
            tagline = "一个只在服务器存在的故事",
            genre = "古风悬疑",
            cover = "fog-changan",
            goal = 50_000,
            raised = 12_000,
            supporters = 3,
            status = "crowdfunding",
            reviewStatus = "approved",
            creator = creatorBrief,
        )
        val mine = summaryJson(
            id = mineProjectId,
            slug = mineSlug,
            creatorId = primary.id,
            title = "我的云端作品",
            tagline = "创作者自己服务器上的项目",
            genre = "科幻治愈",
            cover = "sunset-space",
            goal = 20_000,
            raised = 39,
            supporters = 1,
            status = "crowdfunding",
            reviewStatus = "approved",
            creator = meBrief,
        )
        val pending = summaryJson(
            id = pendingProjectId,
            slug = pendingSlug,
            creatorId = primary.id,
            title = "待审核的云端项目",
            tagline = "尚在等待服务端管理员审核",
            genre = "都市轻喜",
            cover = "cat-room",
            goal = 8_000,
            raised = 0,
            supporters = 0,
            status = "crowdfunding",
            reviewStatus = "pending",
            creator = meBrief,
        )

        details[alpha.getString("slug")]!!.apply {
            put(
                "tiers",
                JSONArray().put(
                    JSONObject()
                        .put("id", tierAlphaId)
                        .put("projectId", favoriteProjectId)
                        .put("title", "提灯人")
                        .put("description", "限定回报档位，来自服务器")
                        .put("price", 69)
                        .put("limitCount", 10)
                        .put("limit", 10)
                        .put("claimed", 2)
                        .put("estimatedDelivery", "2026-12-01")
                        .put("perks", JSONArray(listOf("全集观看", "数字设定集")))
                        .put("popular", true)
                        .put("sortOrder", 0),
                ),
            )
            put(
                "milestones",
                JSONArray().put(
                    JSONObject()
                        .put("id", "ms_alpha_1")
                        .put("title", "剧本完成")
                        .put("description", "来自服务器的里程碑")
                        .put("targetDate", nowIso(30))
                        .put("done", false),
                ),
            )
            put(
                "updates",
                JSONArray().put(
                    JSONObject()
                        .put("id", "upd_alpha_1")
                        .put("title", "先导片来了")
                        .put("content", "来自服务器的项目动态内容，告诉大家进展。")
                        .put("createdAt", nowIso(-2))
                        .put("likes", 2)
                        .put("pinned", true),
                ),
            )
        }
        details[mine.getString("slug")]!!.apply {
            put(
                "tiers",
                JSONArray().put(
                    JSONObject()
                        .put("id", tierMineId)
                        .put("projectId", mineProjectId)
                        .put("title", "云端档位")
                        .put("description", "我自己的服务器档位")
                        .put("price", 39)
                        .put("limitCount", JSONObject.NULL)
                        .put("limit", JSONObject.NULL)
                        .put("claimed", 1)
                        .put("estimatedDelivery", "2026-11-01")
                        .put("perks", JSONArray(listOf("全集")))
                        .put("popular", false)
                        .put("sortOrder", 0),
                ),
            )
            put(
                "milestones",
                JSONArray().put(
                    JSONObject()
                        .put("id", "ms_mine_1")
                        .put("title", "云端里程碑")
                        .put("description", "尚待完成")
                        .put("targetDate", nowIso(25))
                        .put("done", false),
                ),
            )
            put("updates", JSONArray())
        }
        details[pending.getString("slug")]!!.apply {
            put(
                "tiers",
                JSONArray().put(
                    JSONObject()
                        .put("id", "tier_pending_1")
                        .put("projectId", pendingProjectId)
                        .put("title", "待审核档位")
                        .put("description", "等待审核通过的档位")
                        .put("price", 19)
                        .put("limitCount", JSONObject.NULL)
                        .put("limit", JSONObject.NULL)
                        .put("claimed", 0)
                        .put("estimatedDelivery", "2026-10-01")
                        .put("perks", JSONArray(listOf("感谢")))
                        .put("popular", false)
                        .put("sortOrder", 0),
                ),
            )
            put("milestones", JSONArray())
            put("updates", JSONArray())
            put("reviewNote", JSONObject.NULL)
        }

        comments[favoriteProjectId] = JSONArray().put(
            JSONObject()
                .put("id", "cmt_alpha_1")
                .put("projectId", favoriteProjectId)
                .put("content", "服务器上的留言")
                .put("createdAt", nowIso(-1))
                .put("author", JSONObject().put("id", "usr_other_fan").put("nickname", "追更人").put("handle", "@fan").put("avatarColor", "#4A78C2"))
                .put("likeCount", 2)
                .put("likedByMe", false)
                .put("isSupporter", false)
                .put(
                    "replies",
                    JSONArray().put(
                        JSONObject()
                            .put("id", "rpl_alpha_1")
                            .put("parentCommentId", "cmt_alpha_1")
                            .put("projectId", favoriteProjectId)
                            .put("content", "作者回复")
                            .put("createdAt", nowIso(-1))
                            .put("author", JSONObject().put("id", creatorId).put("nickname", "远端作者").put("handle", "@remote_a").put("avatarColor", "#2E9B8F")),
                    ),
                ),
        )
        comments[mineProjectId] = JSONArray()
        comments[pendingProjectId] = JSONArray()

        analytics[mineProjectId] = JSONObject()
            .put("projectId", mineProjectId)
            .put(
                "sampleSupporters",
                JSONArray().put(
                    JSONObject()
                        .put("userId", "usr_backer_1")
                        .put("displayName", "支持者甲")
                        .put("avatarColor", "#4A78C2")
                        .put("anonymous", false)
                        .put("tierTitle", "云端档位")
                        .put("amount", 39)
                        .put("createdAt", nowIso(-3)),
                ),
            )
        analytics[pendingProjectId] = JSONObject()
            .put("projectId", pendingProjectId)
            .put("sampleSupporters", JSONArray())

        orders.add(
            JSONObject()
                .put("id", remoteOrderId)
                .put("orderNo", "GMREMOTE0001")
                .put("userId", primary.id)
                .put("projectId", favoriteProjectId)
                .put(
                    "project",
                    JSONObject()
                        .put("id", favoriteProjectId)
                        .put("slug", favoriteSlug)
                        .put("title", "云端长夜")
                        .put("cover", "fog-changan"),
                )
                .put("tierId", tierAlphaId)
                .put("tierTitle", "提灯人")
                .put("amount", 69)
                .put("message", "来自云端的支持")
                .put("anonymous", false)
                .put("status", "paid")
                .put("estimatedDelivery", "2026-12-01")
                .put("perks", JSONArray(listOf("全集观看")))
                .put("createdAt", nowIso(-2)),
        )

        favorites.add(favoriteProjectId)
        followingCreators.add(creatorId)
        followingSeries.add(favoriteProjectId)
        watch.add(
            JSONObject()
                .put("clipKey", "watch_fog")
                .put("positionMs", 4200)
                .put("updatedAt", nowIso(-1))
                .put("project", JSONObject(summaries[favoriteSlug].toString())),
        )
        notifications.add(
            JSONObject()
                .put("id", remoteNotificationId)
                .put("type", "UPDATE")
                .put("title", "《云端长夜》有新动态")
                .put("body", "先导片来了")
                .put("createdAt", nowIso(-1))
                .put("readAt", JSONObject.NULL)
                .put("read", false)
                .put("projectId", favoriteProjectId),
        )

        creatorPages[creatorId] = creatorJson(
            creatorId,
            "远端作者",
            "@remote_a",
            "远山工作室",
            "古风悬疑",
            verified = true,
            followers = 7,
            completed = 2,
            isFollowing = true,
            projects = listOf(summaries[favoriteSlug]!!),
        )
        creatorPages[primary.id] = creatorJson(
            primary.id,
            primary.nickname,
            primary.handle,
            "我的云端工作室",
            "科幻治愈",
            verified = false,
            followers = 2,
            completed = 0,
            isFollowing = false,
            projects = listOf(summaries[mineSlug]!!),
        )
        creatorPages[secondary.id] = creatorJson(
            secondary.id,
            secondary.nickname,
            secondary.handle,
            "另一间工作室",
            "都市奇谈",
            verified = false,
            followers = 1,
            completed = 0,
            isFollowing = false,
            projects = emptyList(),
        )

        reports.add(
            JSONObject()
                .put("id", remoteReportId)
                .put("projectId", favoriteProjectId)
                .put(
                    "project",
                    JSONObject().put("id", favoriteProjectId).put("slug", favoriteSlug).put("title", "云端长夜"),
                )
                .put("reporterId", "usr_reporter")
                .put("reporter", JSONObject().put("id", "usr_reporter").put("nickname", "举报人"))
                .put("reason", "侵权 / 抄袭")
                .put("detail", "来自服务器的举报")
                .put("status", "pending")
                .put("createdAt", nowIso(-1))
                .put("handledBy", JSONObject.NULL)
                .put("handler", JSONObject.NULL)
                .put("handledAt", JSONObject.NULL),
        )
        audits.add(
            JSONObject()
                .put("id", "aud_cloud_1")
                .put("actorId", "usr_admin")
                .put("actorName", "云端管理员")
                .put("action", "project.review")
                .put("entityType", "project")
                .put("entityId", favoriteProjectId)
                .put("detail", JSONObject())
                .put("createdAt", nowIso(-1)),
        )

        sessions.add(
            JSONObject()
                .put("id", "ses_current_1")
                .put("device", "Android 云测试设备")
                .put("createdAt", nowIso(-1))
                .put("lastSeenAt", nowIso())
                .put("expiresAt", nowIso(29))
                .put("current", true),
        )
        sessions.add(
            JSONObject()
                .put("id", "ses_other_2")
                .put("device", "另一台平板")
                .put("createdAt", nowIso(-10))
                .put("lastSeenAt", nowIso(-2))
                .put("expiresAt", nowIso(20))
                .put("current", false),
        )
        adminUsers.add(adminUserJson(primary.id, primary.nickname, primary.handle, primary.phone, "user", "active", 1))
        adminUsers.add(adminUserJson(secondary.id, secondary.nickname, secondary.handle, secondary.phone, "user", "disabled", 0))
        adminUsers.add(adminUserJson("usr_admin_remote", "云端管理员", "@cloud_admin", "13911119999", "admin", "active", 1))
        moderation.add(
            JSONObject()
                .put("id", moderationId)
                .put("userId", "usr_fan_mod")
                .put("projectId", favoriteProjectId)
                .put("contentType", "comment")
                .put("content", "包含禁用词的云端评论")
                .put("matchedTerm", "禁用词")
                .put("status", "pending")
                .put("createdAt", nowIso(-1)),
        )

        refreshOps()
    }

    private fun adminUserJson(
        id: String,
        nickname: String,
        handle: String?,
        phone: String?,
        role: String,
        status: String,
        activeSessionCount: Int,
    ): JSONObject = JSONObject()
        .put("id", id)
        .put("phone", phone ?: JSONObject.NULL)
        .put("nickname", nickname)
        .put("handle", handle ?: JSONObject.NULL)
        .put("avatarColor", "#4A78C2")
        .put("bio", "测试用户")
        .put("role", role)
        .put("status", status)
        .put("profileCompleted", true)
        .put("createdAt", nowIso(-30))
        .put("updatedAt", nowIso(-1))
        .put("deletedAt", JSONObject.NULL)
        .put("activeSessionCount", activeSessionCount)

    private fun refreshOps() {
        ops = JSONObject()
            .put("announcement", "云端公告：仅来自服务端")
            .put("featuredProjectId", favoriteProjectId)
            .put("featuredProject", JSONObject(summaries[favoriteSlug].toString()))
            .put("updatedAt", nowIso(-1))
    }

    fun makePrimaryAdmin() {
        meUser = primary.copy(role = "admin")
    }

    fun setOpsAnnouncement(text: String) {
        ops.put("announcement", text)
    }

    // ------------------------------------------------------------------
    // GongmuRemoteApi
    // ------------------------------------------------------------------

    override suspend fun requestOtp(phone: String): RemoteResult<RemoteOtpRequest> {
        calls += RecordedCall("POST", "/api/v1/auth/otp/request", null, JSONObject().put("phone", phone))
        return RemoteResult.Success(RemoteOtpRequest("123456", 60, 300))
    }

    override suspend fun verifyOtp(phone: String, code: String): RemoteResult<RemoteSession> {
        calls += RecordedCall("POST", "/api/v1/auth/otp/verify", null, JSONObject().put("phone", phone).put("code", code))
        verifyFailure?.let { return it }
        val user = when (phone) {
            primary.phone -> primary
            secondary.phone -> secondary
            else -> return RemoteResult.Failure("验证码不正确或已过期", code = "OTP_INVALID", httpStatus = 400)
        }
        meUser = user
        return RemoteResult.Success(RemoteSession(token = if (user.id == primary.id) token else otherToken, user = user, needsProfile = false))
    }

    override suspend fun updateProfile(token: String, nickname: String, avatarColor: String): RemoteResult<RemoteUser> {
        calls += RecordedCall("POST", "/api/v1/me", token, JSONObject().put("nickname", nickname).put("avatarColor", avatarColor))
        meUser = meUser.copy(nickname = nickname, avatarColor = avatarColor, profileCompleted = true)
        return RemoteResult.Success(meUser)
    }

    override suspend fun me(token: String): RemoteResult<RemoteUser> {
        calls += RecordedCall("GET", "/api/v1/me", token, null)
        meFailure?.let { return it }
        if (accountDeleted) {
            return RemoteResult.Failure("登录状态无效或已过期", code = "UNAUTHENTICATED", httpStatus = 401)
        }
        return RemoteResult.Success(meUser)
    }

    override suspend fun logout(token: String): RemoteResult<Unit> {
        calls += RecordedCall("POST", "/api/v1/auth/logout", token, null)
        logoutToken = token
        logoutFailure?.let { return it }
        return RemoteResult.Success(Unit)
    }

    override suspend fun getJson(token: String?, path: String): RemoteResult<JSONObject> {
        calls += RecordedCall("GET", path, token, null)
        val pathname = path.substringBefore('?')
        failRules["GET $pathname"]?.let { return it }
        return try {
            RemoteResult.Success(routeGet(token, pathname, path))
        } catch (error: Exception) {
            RemoteResult.Failure("fake-get-error ${error.message}", code = "BAD_RESPONSE")
        }
    }

    override suspend fun sendJson(
        token: String?,
        method: String,
        path: String,
        body: JSONObject?,
    ): RemoteResult<JSONObject> {
        val copy = body?.let { JSONObject(it.toString()) }
        calls += RecordedCall(method, path, token, copy)
        val pathname = path.substringBefore('?')
        failRules["$method $pathname"]?.let { return it }
        return try {
            RemoteResult.Success(routeSend(token, method, pathname, copy ?: JSONObject()))
        } catch (error: Exception) {
            RemoteResult.Failure("fake-send-error ${error.message}", code = "BAD_RESPONSE")
        }
    }

    // ------------------------------------------------------------------
    // GET routing
    // ------------------------------------------------------------------

    private fun pageOf(items: List<JSONObject>): JSONObject = JSONObject()
        .put("items", JSONArray(items.map { JSONObject(it.toString()) }))
        .put("pagination", JSONObject().put("page", 1).put("limit", 50).put("total", items.size).put("totalPages", 1))

    private fun slugOfProjectId(id: String): String? =
        summaries.values.firstOrNull { it.getString("id") == id }?.getString("slug")

    private fun creatorBriefFromPage(id: String): JSONObject? = creatorPages[id]?.let { page ->
        JSONObject()
            .put("id", page.getString("id"))
            .put("nickname", page.getString("nickname"))
            .put("handle", page.opt("handle"))
            .put("avatarColor", page.optString("avatarColor"))
            .put("bio", page.optString("bio"))
            .put("studio", page.optString("studio"))
            .put("specialty", page.optString("specialty"))
            .put("verified", page.optBoolean("verified"))
            .put("followersCount", page.optInt("followersCount"))
    }

    private fun routeGet(token: String?, pathname: String, fullPath: String): JSONObject {
        val isPrimarySession = meUser.id == primary.id
        if (token == null && !pathname.startsWith("/api/v1/ops/") && pathname != "/api/v1/projects") {
            // Public detail/comments/creator endpoints allow optional auth; the
            // fake simply allows them.
        }
        return when {
            pathname == "/api/v1/ops/public" -> JSONObject(ops.toString())
            pathname == "/api/v1/projects" -> pageOf(summaries.values.filter { it.getString("reviewStatus") == "approved" })
            pathname == "/api/v1/me/projects" -> pageOf(summaries.values.filter { it.getString("creatorId") == meUser.id })
            pathname == "/api/v1/admin/projects" -> pageOf(summaries.values.toList())
            pathname == "/api/v1/me/favorites" -> JSONObject()
                .put("items", JSONArray((if (isPrimarySession) favorites else emptyList()).mapNotNull { id -> summaries.values.firstOrNull { it.getString("id") == id }?.let { JSONObject(it.toString()) } }))
                .put("total", if (isPrimarySession) favorites.size else 0)
            pathname == "/api/v1/me/following/creators" -> JSONObject()
                .put("items", JSONArray((if (isPrimarySession) followingCreators else emptyList()).mapNotNull { creatorBriefFromPage(it) }))
                .put("total", if (isPrimarySession) followingCreators.size else 0)
                .put("followingCount", if (isPrimarySession) followingCreators.size else 0)
            pathname == "/api/v1/me/following/series" -> JSONObject()
                .put("items", JSONArray((if (isPrimarySession) followingSeries else emptyList()).mapNotNull { id -> summaries.values.firstOrNull { it.getString("id") == id }?.let { JSONObject(it.toString()) } }))
                .put("total", if (isPrimarySession) followingSeries.size else 0)
            pathname == "/api/v1/me/orders" -> JSONObject()
                .put("items", JSONArray(orders.filter { it.optString("userId") == meUser.id }.map { JSONObject(it.toString()) }))
                .put("pagination", JSONObject().put("page", 1).put("limit", 50).put("total", orders.count { it.optString("userId") == meUser.id }))
            pathname == "/api/v1/me/watch-history" -> JSONObject()
                .put("items", JSONArray((if (isPrimarySession) watch else emptyList()).map { JSONObject(it.toString()) }))
                .put("total", if (isPrimarySession) watch.size else 0)
            pathname == "/api/v1/me/notifications" -> JSONObject()
                .put("items", JSONArray((if (isPrimarySession) notifications else emptyList()).map { JSONObject(it.toString()) }))
                .put("unreadCount", if (isPrimarySession) notifications.count { !it.optBoolean("read") } else 0)
            pathname == "/api/v1/me/sessions" -> JSONObject()
                .put("items", JSONArray(sessions.map { JSONObject(it.toString()) }))
            pathname == "/api/v1/me/export" -> JSONObject()
                .put("formatVersion", 1)
                .put("exportedAt", nowIso())
                .put("profile", userJson(meUser))
                .put("creatorProfile", JSONObject.NULL)
                .put("oauthAccounts", JSONArray())
                .put("orders", JSONArray(orders.filter { it.optString("userId") == meUser.id }.map { JSONObject(it.toString()) }))
                .put("favorites", JSONArray(favorites.map { id -> JSONObject().put("projectId", id).put("project", JSONObject().put("id", id)) }))
                .put("followingCreators", JSONArray(followingCreators.map { JSONObject().put("creatorId", it) }))
                .put("followingSeries", JSONArray(followingSeries.map { JSONObject().put("projectId", it) }))
                .put("watchHistory", JSONArray(watch.map { JSONObject(it.toString()) }))
                .put("notifications", JSONArray((if (isPrimarySession) notifications else emptyList()).map { JSONObject(it.toString()) }))
                .put("comments", JSONArray())
                .put("replies", JSONArray())
                .put("commentLikes", JSONArray())
                .put("reports", JSONArray())
            pathname == "/api/v1/admin/reports" -> JSONObject()
                .put("items", JSONArray(reports.map { JSONObject(it.toString()) }))
                .put("pagination", JSONObject().put("page", 1).put("limit", 100).put("total", reports.size))
            pathname == "/api/v1/admin/audit-logs" -> JSONObject()
                .put("items", JSONArray(audits.map { JSONObject(it.toString()) }))
                .put("pagination", JSONObject().put("page", 1).put("limit", 8).put("total", audits.size))
            pathname == "/api/v1/admin/moderation" -> {
                val status = queryParam(fullPath, "status") ?: "pending"
                val items = moderation.filter { it.optString("status") == status }
                JSONObject()
                    .put("items", JSONArray(items.map { JSONObject(it.toString()) }))
                    .put("pagination", JSONObject().put("page", 1).put("limit", 50).put("total", items.size))
            }
            pathname == "/api/v1/admin/users" -> {
                val q = queryParam(fullPath, "q")?.lowercase().orEmpty()
                val filtered = adminUsers.filter { user ->
                    q.isBlank() ||
                        user.optString("nickname").lowercase().contains(q) ||
                        user.optString("handle").lowercase().contains(q) ||
                        user.optString("phone").contains(q)
                }
                JSONObject()
                    .put("items", JSONArray(filtered.map { JSONObject(it.toString()) }))
                    .put("pagination", JSONObject().put("page", 1).put("limit", 30).put("total", filtered.size))
            }
            Regex("^/api/v1/projects/[^/]+/comments$").matches(pathname) -> {
                val slug = decode(pathname.split("/")[4])
                val project = details[slug] ?: throw IllegalStateException("project-not-found:$slug")
                val items = comments[project.getString("id")] ?: JSONArray()
                JSONObject().put("items", JSONArray(items.toString())).put("total", items.length())
            }
            Regex("^/api/v1/projects/[^/]+/analytics$").matches(pathname) -> {
                val projectId = decode(pathname.split("/")[4])
                analytics[projectId] ?: throw IllegalStateException("analytics-not-found:$projectId")
            }
            Regex("^/api/v1/projects/[^/]+$").matches(pathname) -> {
                val slug = decode(pathname.removePrefix("/api/v1/projects/"))
                val detail = details[slug] ?: throw IllegalStateException("project-not-found:$slug")
                JSONObject().put("project", JSONObject(detail.toString()))
            }
            Regex("^/api/v1/creators/[^/]+$").matches(pathname) -> {
                val id = decode(pathname.removePrefix("/api/v1/creators/"))
                val page = creatorPages[id] ?: throw IllegalStateException("creator-not-found:$id")
                val copy = JSONObject(page.toString())
                // Like the real server, isFollowing is viewer-specific.
                if (id == creatorId) copy.put("isFollowing", isPrimarySession)
                JSONObject(copy.toString())
            }
            else -> throw IllegalStateException("unhandled-get:$fullPath")
        }
    }

    // ------------------------------------------------------------------
    // Mutations
    // ------------------------------------------------------------------

    private fun routeSend(token: String?, method: String, pathname: String, body: JSONObject): JSONObject {
        fun projectByAnyId(id: String): JSONObject? =
            details.values.firstOrNull { it.getString("id") == id }

        return when {
            method == "POST" && pathname == "/api/v1/me" -> {
                val user = meUser
                val next = user.copy(
                    nickname = body.optString("nickname", user.nickname),
                    handle = if (body.has("handle")) body.optString("handle", user.handle ?: "") else user.handle,
                    bio = if (body.has("bio")) body.optString("bio", user.bio ?: "") else user.bio,
                    avatarColor = if (body.has("avatarColor")) body.getString("avatarColor") else user.avatarColor,
                )
                meUser = next
                JSONObject().put("user", userJson(next)).put("needsProfile", false)
            }
            Regex("^/api/v1/projects/[^/]+/favorite$").matches(pathname) -> {
                val id = pathname.split("/")[4]
                val active = method == "PUT"
                if (active) {
                    if (id !in favorites) favorites.add(id)
                } else {
                    favorites.remove(id)
                }
                JSONObject().put("favorited", active).put("projectId", id)
            }
            Regex("^/api/v1/projects/[^/]+/follow-series$").matches(pathname) -> {
                val id = pathname.split("/")[4]
                val active = method == "PUT"
                if (active) {
                    if (id !in followingSeries) followingSeries.add(id)
                } else {
                    followingSeries.remove(id)
                }
                JSONObject().put("following", active).put("projectId", id)
            }
            Regex("^/api/v1/creators/[^/]+/follow$").matches(pathname) -> {
                val id = pathname.split("/")[4]
                val active = method == "PUT"
                if (active) {
                    if (id !in followingCreators) followingCreators.add(id)
                } else {
                    followingCreators.remove(id)
                }
                val count = (creatorPages[id]?.optInt("followersCount") ?: 0) + if (active) 1 else 0
                JSONObject().put("following", active).put("creatorId", id).put("followersCount", count)
            }
            Regex("^/api/v1/projects/[^/]+/support$").matches(pathname) -> {
                val projectId = pathname.split("/")[4]
                val project = projectByAnyId(projectId) ?: throw IllegalStateException("support-no-project")
                val tierId = if (body.has("tierId") && !body.isNull("tierId")) body.getString("tierId") else null
                val amount = if (body.has("amount")) body.getInt("amount") else 69
                val orderId = "ord_new_${nextCallId()}"
                val order = JSONObject()
                    .put("id", orderId)
                    .put("orderNo", "GMNEW${nextCallId()}")
                    .put("userId", meUser.id)
                    .put("projectId", projectId)
                    .put(
                        "project",
                        JSONObject()
                            .put("id", projectId)
                            .put("slug", project.getString("slug"))
                            .put("title", project.getString("title"))
                            .put("cover", project.getString("cover")),
                    )
                    .put("tierId", tierId ?: JSONObject.NULL)
                    .put("tierTitle", if (tierId != null) "提灯人" else "自定义支持")
                    .put("amount", amount)
                    .put("message", body.opt("message"))
                    .put("anonymous", body.optBoolean("anonymous"))
                    .put("status", "paid")
                    .put("estimatedDelivery", "2026-12-01")
                    .put("perks", JSONArray())
                    .put("createdAt", nowIso())
                orders.add(0, order)
                project.put("raised", project.getInt("raised") + amount)
                project.put("supporters", project.getInt("supporters") + 1)
                notifications.add(
                    0,
                    JSONObject()
                        .put("id", "ntf_support_${orderId}")
                        .put("type", "SUPPORT")
                        .put("title", "感谢支持《${project.getString("title")}》")
                        .put("body", "你已支持 ¥$amount")
                        .put("createdAt", nowIso())
                        .put("readAt", JSONObject.NULL)
                        .put("read", false)
                        .put("projectId", projectId),
                )
                val summary = summaries[project.getString("slug")]!!
                summary.put("raised", project.getInt("raised"))
                summary.put("supporters", project.getInt("supporters"))
                JSONObject().put("order", order).put("duplicate", false).put("reachedGoal", false)
            }
            Regex("^/api/v1/projects/[^/]+/comments$").matches(pathname) -> {
                val projectId = pathname.split("/")[4]
                val comment = JSONObject()
                    .put("id", "cmt_new_${nextCallId()}")
                    .put("projectId", projectId)
                    .put("content", body.getString("content"))
                    .put("createdAt", nowIso())
                    .put("author", JSONObject().put("id", meUser.id).put("nickname", meUser.nickname).put("handle", meUser.handle).put("avatarColor", meUser.avatarColor ?: "#4A78C2"))
                    .put("likeCount", 0)
                    .put("likedByMe", false)
                    .put("isSupporter", false)
                    .put("replies", JSONArray())
                val array = comments.getOrPut(projectId) { JSONArray() }
                array.put(JSONObject(comment.toString()))
                JSONObject().put("comment", comment)
            }
            Regex("^/api/v1/comments/[^/]+/like$").matches(pathname) -> {
                val commentId = pathname.split("/")[4]
                var found: JSONObject? = null
                for (projectId in comments.keys) {
                    val array = comments[projectId] ?: continue
                    for (i in 0 until array.length()) {
                        val item = array.getJSONObject(i)
                        if (item.getString("id") == commentId) {
                            val liked = !item.optBoolean("likedByMe")
                            item.put("likedByMe", liked)
                            val count = item.optInt("likeCount") + if (liked) 1 else -1
                            item.put("likeCount", count)
                            found = JSONObject().put("commentId", commentId).put("liked", liked).put("likeCount", count)
                        }
                    }
                }
                found ?: throw IllegalStateException("comment-not-found:$commentId")
            }
            Regex("^/api/v1/comments/[^/]+/replies$").matches(pathname) -> {
                val commentId = pathname.split("/")[4]
                var parentProjectId = ""
                for (projectId in comments.keys) {
                    val array = comments[projectId] ?: continue
                    for (i in 0 until array.length()) {
                        val item = array.getJSONObject(i)
                        if (item.getString("id") == commentId) {
                            val reply = JSONObject()
                                .put("id", "rpl_new_${nextCallId()}")
                                .put("parentCommentId", commentId)
                                .put("projectId", projectId)
                                .put("content", body.getString("content"))
                                .put("createdAt", nowIso())
                                .put("author", JSONObject().put("id", meUser.id).put("nickname", meUser.nickname).put("handle", meUser.handle).put("avatarColor", meUser.avatarColor ?: "#4A78C2"))
                            item.getJSONArray("replies").put(JSONObject(reply.toString()))
                            parentProjectId = projectId
                            return JSONObject().put("reply", reply)
                        }
                    }
                }
                throw IllegalStateException("reply-parent-not-found:$commentId,$parentProjectId")
            }
            Regex("^/api/v1/projects/[^/]+/watch-history$").matches(pathname) -> {
                val projectId = pathname.split("/")[4]
                val entry = JSONObject()
                    .put("projectId", projectId)
                    .put("clipKey", body.getString("clipKey"))
                    .put("positionMs", body.getLong("positionMs"))
                    .put("updatedAt", nowIso())
                JSONObject().put("entry", entry)
            }
            Regex("^/api/v1/me/notifications/[^/]+/read$").matches(pathname) -> {
                val id = pathname.split("/")[5]
                val item = notifications.firstOrNull { it.getString("id") == id }
                    ?: throw IllegalStateException("notification-not-found:$id")
                item.put("read", true).put("readAt", nowIso())
                JSONObject().put("notification", JSONObject(item.toString()))
            }
            pathname == "/api/v1/me/notifications/read-all" -> {
                var updated = 0
                notifications.forEach {
                    if (!it.optBoolean("read")) {
                        it.put("read", true).put("readAt", nowIso())
                        updated++
                    }
                }
                JSONObject().put("updated", updated)
            }
            pathname == "/api/v1/projects" && method == "POST" -> {
                val slug = "remote-created-${nextCallId()}"
                val id = "prj_remote_created_${nextCallId()}"
                val creatorBrief = creatorBriefFromPage(meUser.id)
                    ?: JSONObject().put("id", meUser.id).put("nickname", meUser.nickname).put("handle", meUser.handle).put("studio", "").put("specialty", "").put("avatarColor", meUser.avatarColor).put("verified", false).put("followersCount", 0)
                val summary = summaryJson(
                    id = id,
                    slug = slug,
                    creatorId = meUser.id,
                    title = body.getString("title"),
                    tagline = body.getString("tagline"),
                    genre = body.getString("genre"),
                    cover = body.optString("cover", "midnight-letter"),
                    goal = body.getInt("goal"),
                    raised = 0,
                    supporters = 0,
                    status = "crowdfunding",
                    reviewStatus = "pending",
                    creator = creatorBrief,
                )
                val detail = details[slug]!!
                detail.put("synopsis", body.optString("synopsis"))
                detail.put("creatorNote", body.optString("creatorNote"))
                detail.put("tools", body.optJSONArray("tools") ?: JSONArray())
                detail.put("highlights", body.optJSONArray("highlights") ?: JSONArray())
                detail.put("milestones", body.optJSONArray("milestones") ?: JSONArray())
                detail.put("updates", JSONArray())
                val tiers = body.optJSONArray("tiers") ?: JSONArray()
                val outTiers = JSONArray()
                for (i in 0 until tiers.length()) {
                    val t = tiers.getJSONObject(i)
                    outTiers.put(
                        JSONObject(t.toString())
                            .put("id", "tier_created_$i")
                            .put("claimed", 0)
                            .put("limitCount", if (t.has("limitCount") && !t.isNull("limitCount")) t.get("limitCount") else JSONObject.NULL)
                            .put("limit", if (t.has("limitCount") && !t.isNull("limitCount")) t.get("limitCount") else JSONObject.NULL),
                    )
                }
                detail.put("tiers", outTiers)
                comments[id] = JSONArray()
                analytics[id] = JSONObject().put("projectId", id).put("sampleSupporters", JSONArray())
                JSONObject().put("project", JSONObject(detail.toString()))
            }
            Regex("^/api/v1/projects/[^/]+/updates$").matches(pathname) -> {
                val projectId = pathname.split("/")[4]
                val project = projectByAnyId(projectId) ?: throw IllegalStateException("update-no-project")
                val update = JSONObject()
                    .put("id", "upd_new_${nextCallId()}")
                    .put("title", body.getString("title"))
                    .put("content", body.getString("content"))
                    .put("createdAt", nowIso())
                    .put("likes", 0)
                    .put("pinned", body.optBoolean("pinned"))
                project.getJSONArray("updates").put(JSONObject(update.toString()))
                JSONObject().put("update", update).put("notified", 2)
            }
            Regex("^/api/v1/projects/[^/]+/milestones/[^/]+/toggle$").matches(pathname) -> {
                val projectId = pathname.split("/")[4]
                val milestoneId = pathname.split("/")[6]
                val project = projectByAnyId(projectId) ?: throw IllegalStateException("milestone-no-project")
                val milestones = project.getJSONArray("milestones")
                var changed: JSONObject? = null
                for (i in 0 until milestones.length()) {
                    val item = milestones.getJSONObject(i)
                    if (item.getString("id") == milestoneId) {
                        item.put("done", if (body.has("done")) body.getBoolean("done") else !item.optBoolean("done"))
                        changed = item
                    }
                }
                val target = changed ?: throw IllegalStateException("milestone-not-found:$milestoneId")
                JSONObject().put("milestone", JSONObject(target.toString())).put("milestones", JSONArray(milestones.toString()))
            }
            Regex("^/api/v1/projects/[^/]+/shipping-notices$").matches(pathname) -> JSONObject().put("notified", 2)
            Regex("^/api/v1/projects/[^/]+/reports$").matches(pathname) -> {
                val projectId = pathname.split("/")[4]
                val project = projectByAnyId(projectId) ?: throw IllegalStateException("report-no-project")
                val report = JSONObject()
                    .put("id", "rep_new_${nextCallId()}")
                    .put("projectId", projectId)
                    .put("project", JSONObject().put("id", projectId).put("slug", project.getString("slug")).put("title", project.getString("title")))
                    .put("reporterId", meUser.id)
                    .put("reporter", JSONObject().put("id", meUser.id).put("nickname", meUser.nickname))
                    .put("reason", body.getString("reason"))
                    .put("detail", body.optString("detail"))
                    .put("status", "pending")
                    .put("createdAt", nowIso())
                reports.add(0, JSONObject(report.toString()))
                JSONObject().put("report", report)
            }
            Regex("^/api/v1/projects/[^/]+/submit$").matches(pathname) -> {
                val projectId = pathname.split("/")[4]
                val project = projectByAnyId(projectId) ?: throw IllegalStateException("submit-no-project")
                project.put("reviewStatus", "pending").put("reviewNote", JSONObject.NULL)
                val summary = summaries[project.getString("slug")]
                summary?.put("reviewStatus", "pending")
                summary?.put("reviewNote", JSONObject.NULL)
                JSONObject().put("project", JSONObject(project.toString()))
            }
            Regex("^/api/v1/admin/projects/[^/]+/review$").matches(pathname) -> {
                val projectId = pathname.split("/")[5]
                val project = projectByAnyId(projectId) ?: throw IllegalStateException("admin-review-no-project")
                val status = if (body.getBoolean("approve")) "approved" else "rejected"
                project.put("reviewStatus", status)
                summaries[project.getString("slug")]?.put("reviewStatus", status)
                JSONObject().put("project", JSONObject(project.toString()))
            }
            Regex("^/api/v1/admin/projects/[^/]+/unpublish$").matches(pathname) -> {
                val projectId = pathname.split("/")[5]
                val project = projectByAnyId(projectId) ?: throw IllegalStateException("admin-unpublish-no-project")
                project.put("reviewStatus", "unpublished")
                summaries[project.getString("slug")]?.put("reviewStatus", "unpublished")
                JSONObject().put("project", JSONObject(project.toString()))
            }
            Regex("^/api/v1/admin/projects/[^/]+/restore$").matches(pathname) -> {
                val projectId = pathname.split("/")[5]
                val project = projectByAnyId(projectId) ?: throw IllegalStateException("admin-restore-no-project")
                project.put("reviewStatus", "approved")
                summaries[project.getString("slug")]?.put("reviewStatus", "approved")
                JSONObject().put("project", JSONObject(project.toString()))
            }
            Regex("^/api/v1/admin/reports/[^/]+/resolve$").matches(pathname) -> {
                val reportId = pathname.split("/")[5]
                val report = reports.firstOrNull { it.getString("id") == reportId }
                    ?: throw IllegalStateException("admin-report-not-found:$reportId")
                report.put("status", if (body.getBoolean("dismissed")) "dismissed" else "resolved")
                report.put("handledAt", nowIso())
                JSONObject().put("report", JSONObject(report.toString()))
            }
            pathname == "/api/v1/admin/ops/announcement" -> {
                ops.put("announcement", body.getString("announcement"))
                JSONObject(ops.toString())
            }
            pathname == "/api/v1/admin/ops/featured" -> {
                val id = if (body.isNull("projectId")) null else body.optString("projectId").takeIf { it.isNotEmpty() }
                ops.put("featuredProjectId", id ?: JSONObject.NULL)
                if (id == null) {
                    ops.put("featuredProject", JSONObject.NULL)
                } else {
                    val summary = summaries.values.firstOrNull { it.getString("id") == id }
                    ops.put("featuredProject", summary?.let { JSONObject(it.toString()) } ?: JSONObject.NULL)
                }
                JSONObject(ops.toString())
            }
            Regex("^/api/v1/admin/moderation/[^/]+/resolve$").matches(pathname) -> {
                val id = pathname.split("/")[5]
                val item = moderation.firstOrNull { it.getString("id") == id }
                    ?: throw IllegalStateException("moderation-not-found:$id")
                item.put("status", if (body.getBoolean("approve")) "approved" else "rejected")
                JSONObject().put("item", JSONObject(item.toString()))
            }
            Regex("^/api/v1/me/sessions/[^/]+$").matches(pathname) && method == "DELETE" -> {
                val id = pathname.split("/")[5]
                val existing = sessions.firstOrNull { it.getString("id") == id }
                    ?: throw IllegalStateException("session-not-found:$id")
                sessions.remove(existing)
                JSONObject().put("revoked", true)
            }
            pathname == "/api/v1/me/deletion/request" && method == "POST" -> {
                deletionRequests += 1
                deletionCode = "123456"
                JSONObject()
                    .put("requested", true)
                    .put("purpose", "account_delete")
                    .put("provider", "mock")
                    .put("expiresInSeconds", 300)
                    .put("resendAfterSeconds", 60)
                    .put("devCode", "123456")
            }
            pathname == "/api/v1/me/deletion/confirm" && method == "POST" -> {
                val code = body.optString("code")
                val ok = deletionCode != null && code == deletionCode && !accountDeleted
                if (ok) accountDeleted = true
                JSONObject()
                    .put("deleted", ok)
                    .put("deletedAt", if (ok) nowIso() else JSONObject.NULL)
            }
            Regex("^/api/v1/admin/users/[^/]+/status$").matches(pathname) -> {
                val id = pathname.split("/")[5]
                val user = adminUsers.firstOrNull { it.getString("id") == id }
                    ?: throw IllegalStateException("admin-user-not-found:$id")
                user.put("status", body.getString("status"))
                JSONObject().put("user", JSONObject(user.toString())).put("changed", true)
            }
            else -> throw IllegalStateException("unhandled-$method:$pathname")
        }
    }

    private var callId = 0
    private fun nextCallId(): Int {
        callId += 1
        return callId
    }

    private fun userJson(user: RemoteUser): JSONObject = JSONObject()
        .put("id", user.id)
        .put("phone", user.phone)
        .put("nickname", user.nickname)
        .put("handle", user.handle ?: JSONObject.NULL)
        .put("avatarColor", user.avatarColor ?: JSONObject.NULL)
        .put("bio", user.bio ?: JSONObject.NULL)
        .put("role", user.role)
        .put("profileCompleted", user.profileCompleted)
        .put("createdAt", Instant.ofEpochMilli(user.createdAt ?: 1_767_000_000_000L).toString())

    private fun decode(value: String): String = java.net.URLDecoder.decode(value, "UTF-8")

    private fun queryParam(fullPath: String, name: String): String? {
        val query = fullPath.substringAfter('?', "")
        if (query.isEmpty()) return null
        return query.split('&').firstOrNull { it.startsWith("$name=") }
            ?.substringAfter('=')?.let(::decode)
    }

    fun callsOf(method: String, pathPrefix: String): List<RecordedCall> =
        calls.filter { it.method == method && it.path.startsWith(pathPrefix) }
}
