package com.gongmu.app.data.remote

import com.gongmu.app.data.CreateProjectInput
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID

/**
 * Thin typed layer over the server's JSON endpoints. Every path/verb/body
 * here mirrors the route modules in `server/src/routes` (see server/README.md). No state is
 * kept in this class: it only converts envelopes into DTOs.
 */
class RemoteGateway(private val api: GongmuRemoteApi) {

    private inline fun <T> RemoteResult<JSONObject>.parse(transform: (JSONObject) -> T?): RemoteResult<T> =
        when (this) {
            is RemoteResult.Failure -> this
            is RemoteResult.Success -> transform(data)?.let { RemoteResult.Success(it) }
                ?: RemoteResult.Failure(INCOMPLETE, code = "BAD_RESPONSE")
        }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    // ------------------------------------------------------------------
    // Auth / profile
    // ------------------------------------------------------------------

    suspend fun updateProfile(
        token: String,
        nickname: String,
        handle: String?,
        bio: String?,
        avatarColor: String?,
    ): RemoteResult<RemoteUser> {
        val body = JSONObject().put("nickname", nickname)
        if (handle != null) body.put("handle", handle)
        if (bio != null) body.put("bio", bio)
        if (avatarColor != null) body.put("avatarColor", avatarColor)
        return api.sendJson(token, "POST", "/api/v1/me", body).parse { it.optJSONObject("user")?.let(::parseRemoteUser) }
    }

    // ------------------------------------------------------------------
    // Public data
    // ------------------------------------------------------------------

    suspend fun publicOps(): RemoteResult<RemoteOps> =
        api.getJson(null, "/api/v1/ops/public").parse(::parseRemoteOps)

    suspend fun publicProjects(page: Int, limit: Int = 50): RemoteResult<RemoteProjectPage> =
        api.getJson(null, "/api/v1/projects?page=$page&limit=$limit").parse(::parseRemoteProjectPage)

    suspend fun myProjects(token: String, page: Int, limit: Int = 50): RemoteResult<RemoteProjectPage> =
        api.getJson(token, "/api/v1/me/projects?page=$page&limit=$limit").parse(::parseRemoteProjectPage)

    suspend fun project(token: String?, slug: String): RemoteResult<RemoteProject> =
        api.getJson(token, "/api/v1/projects/${encode(slug)}").parse { it.optJSONObject("project")?.let(::parseRemoteProject) }

    suspend fun comments(token: String?, slug: String): RemoteResult<List<RemoteComment>> =
        api.getJson(token, "/api/v1/projects/${encode(slug)}/comments").parse { root ->
            root.objects("items").mapNotNull(::parseRemoteComment)
        }

    suspend fun creator(token: String?, creatorId: String): RemoteResult<RemoteCreatorPage> =
        api.getJson(token, "/api/v1/creators/${encode(creatorId)}").parse(::parseRemoteCreatorPage)

    suspend fun analytics(token: String, projectId: String): RemoteResult<RemoteAnalytics> =
        api.getJson(token, "/api/v1/projects/${encode(projectId)}/analytics").parse(::parseRemoteAnalytics)

    // ------------------------------------------------------------------
    // My data
    // ------------------------------------------------------------------

    suspend fun myOrders(token: String, page: Int, limit: Int = 50): RemoteResult<RemoteOrderPage> =
        api.getJson(token, "/api/v1/me/orders?page=$page&limit=$limit").parse { root ->
            RemoteOrderPage(
                items = root.objects("items").mapNotNull(::parseRemoteOrder),
                total = root.optJSONObject("pagination")?.intValue("total", root.intValue("total")) ?: root.intValue("total"),
            )
        }

    suspend fun favorites(token: String): RemoteResult<List<RemoteProject>> =
        api.getJson(token, "/api/v1/me/favorites").parse { root -> root.objects("items").mapNotNull(::parseRemoteProject) }

    suspend fun followingCreators(token: String): RemoteResult<List<RemoteCreatorBrief>> =
        api.getJson(token, "/api/v1/me/following/creators").parse { root ->
            root.objects("items").map(::parseRemoteCreatorBrief)
        }

    suspend fun followingSeries(token: String): RemoteResult<List<RemoteProject>> =
        api.getJson(token, "/api/v1/me/following/series").parse { root -> root.objects("items").mapNotNull(::parseRemoteProject) }

    suspend fun watchHistory(token: String): RemoteResult<List<RemoteWatchEntry>> =
        api.getJson(token, "/api/v1/me/watch-history").parse { root ->
            root.objects("items").map { item ->
                RemoteWatchEntry(
                    clipKey = item.text("clipKey"),
                    positionMs = item.longValue("positionMs"),
                    updatedAt = parseRemoteTime(item.textOrNull("updatedAt") ?: item.opt("updatedAt")?.toString()),
                )
            }
        }

    suspend fun notifications(token: String): RemoteResult<RemoteNotificationList> =
        api.getJson(token, "/api/v1/me/notifications").parse { root ->
            RemoteNotificationList(
                items = root.objects("items").mapNotNull(::parseRemoteNotification),
                unreadCount = root.intValue("unreadCount"),
            )
        }

    // ------------------------------------------------------------------
    // Mutations
    // ------------------------------------------------------------------

    suspend fun setFavorite(token: String, projectId: String, active: Boolean): RemoteResult<Boolean> {
        val path = "/api/v1/projects/${encode(projectId)}/favorite"
        val result = if (active) {
            api.sendJson(token, "PUT", path, JSONObject())
        } else {
            api.sendJson(token, "DELETE", path, null)
        }
        return result.parse { it.boolValue("favorited", active) }
    }

    suspend fun support(
        token: String,
        projectId: String,
        tierId: String?,
        amount: Int?,
        message: String?,
        anonymous: Boolean,
        idempotencyKey: String?,
    ): RemoteResult<RemoteSupportResult> {
        val body = JSONObject()
        if (tierId != null) body.put("tierId", tierId)
        if (amount != null) body.put("amount", amount)
        if (message != null) body.put("message", message)
        body.put("anonymous", anonymous)
        if (idempotencyKey != null) body.put("idempotencyKey", idempotencyKey)
        return api.sendJson(token, "POST", "/api/v1/projects/${encode(projectId)}/support", body).parse { root ->
            val order = parseRemoteOrder(root.optJSONObject("order")) ?: return@parse null
            RemoteSupportResult(
                order = order,
                reachedGoal = root.boolValue("reachedGoal"),
                duplicate = root.boolValue("duplicate"),
            )
        }
    }

    suspend fun addComment(token: String, projectId: String, content: String): RemoteResult<RemoteComment> =
        api.sendJson(
            token,
            "POST",
            "/api/v1/projects/${encode(projectId)}/comments",
            JSONObject().put("content", content),
        ).parse { it.optJSONObject("comment")?.let(::parseRemoteComment) }

    suspend fun toggleCommentLike(token: String, commentId: String): RemoteResult<RemoteLikeResult> =
        api.sendJson(token, "POST", "/api/v1/comments/${encode(commentId)}/like", JSONObject()).parse { root ->
            RemoteLikeResult(
                commentId = root.text("commentId"),
                liked = root.boolValue("liked"),
                likeCount = root.intValue("likeCount"),
            )
        }

    suspend fun addReply(token: String, commentId: String, content: String): RemoteResult<RemoteReply> =
        api.sendJson(
            token,
            "POST",
            "/api/v1/comments/${encode(commentId)}/replies",
            JSONObject().put("content", content),
        ).parse { it.optJSONObject("reply")?.let(::parseRemoteReply) }

    suspend fun setSeriesFollow(token: String, projectId: String, active: Boolean): RemoteResult<Boolean> {
        val path = "/api/v1/projects/${encode(projectId)}/follow-series"
        val result = if (active) api.sendJson(token, "PUT", path, JSONObject()) else api.sendJson(token, "DELETE", path, null)
        return result.parse { it.boolValue("following", active) }
    }

    suspend fun setCreatorFollow(token: String, creatorId: String, active: Boolean): RemoteResult<RemoteFollowResult> {
        val path = "/api/v1/creators/${encode(creatorId)}/follow"
        val result = if (active) api.sendJson(token, "PUT", path, JSONObject()) else api.sendJson(token, "DELETE", path, null)
        return result.parse { root ->
            RemoteFollowResult(
                following = root.boolValue("following", active),
                creatorId = root.text("creatorId").ifBlank { creatorId },
                followersCount = root.intValue("followersCount"),
            )
        }
    }

    suspend fun recordWatch(token: String, projectId: String, clipKey: String, positionMs: Long): RemoteResult<RemoteWatchEntry> =
        api.sendJson(
            token,
            "PUT",
            "/api/v1/projects/${encode(projectId)}/watch-history",
            JSONObject().put("clipKey", clipKey).put("positionMs", positionMs),
        ).parse { root ->
            val entry = root.optJSONObject("entry") ?: return@parse null
            RemoteWatchEntry(
                clipKey = entry.text("clipKey").ifBlank { clipKey },
                positionMs = entry.longValue("positionMs", positionMs),
                updatedAt = parseRemoteTime(entry.textOrNull("updatedAt") ?: entry.opt("updatedAt")?.toString()),
            )
        }

    suspend fun markNotificationRead(token: String, notificationId: String): RemoteResult<RemoteNotification> =
        api.sendJson(token, "POST", "/api/v1/me/notifications/${encode(notificationId)}/read", JSONObject())
            .parse { it.optJSONObject("notification")?.let(::parseRemoteNotification) }

    suspend fun markAllNotificationsRead(token: String): RemoteResult<Int> =
        api.sendJson(token, "POST", "/api/v1/me/notifications/read-all", JSONObject())
            .parse { it.intValue("updated") }

    // ------------------------------------------------------------------
    // Creator operations
    // ------------------------------------------------------------------

    suspend fun createProject(token: String, input: CreateProjectInput): RemoteResult<RemoteProject> {
        val body = JSONObject()
        body.put("title", input.title.trim())
        body.put("tagline", input.tagline.trim())
        body.put("synopsis", input.synopsis.trim())
        body.put("genre", input.genre)
        body.put("genres", JSONArray((listOf(input.genre) + input.genres).map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(4)))
        body.put("cover", input.cover)
        body.put("goal", input.goal)
        body.put("endAt", input.endAt)
        body.put("episodeCount", input.episodeCount)
        body.put("duration", input.duration)
        body.put("tools", JSONArray(input.tools.take(12)))
        body.put("creatorNote", input.creatorNote.trim())
        body.put("highlights", JSONArray())
        body.put("milestones", JSONArray().apply {
            val base = input.endAt
            val milestoneSpecs = listOf(
                Triple("剧本与分镜完成", "把故事拆成镜头，确认每一集的节奏。", 20L),
                Triple("角色与场景设定", "完成主要角色、关键场景与整体视觉风格。", 40L),
                Triple("全季正片制作", "逐集完成画面生成、配音、剪辑与原创配乐。", 66L),
                Triple("全季交付与回报发放", "成片上线，并按各档位约定发放回报。", 112L),
            )
            val serial = UUID.randomUUID().toString().replace("-", "").take(8)
            milestoneSpecs.forEachIndexed { index, (title, description, offsetDays) ->
                put(
                    JSONObject()
                        .put("id", "ms_${serial}_${index + 1}")
                        .put("title", title)
                        .put("description", description)
                        .put("targetDate", base + offsetDays * 86_400_000L)
                        .put("done", false),
                )
            }
        })
        body.put("tiers", JSONArray().apply {
            input.tiers.forEachIndexed { index, tier ->
                put(
                    JSONObject()
                        .put("title", tier.title.trim())
                        .put("description", tier.description.trim())
                        .put("price", tier.price)
                        .put("limitCount", tier.limit ?: JSONObject.NULL)
                        .put("estimatedDelivery", tier.estimatedDelivery.trim())
                        .put("perks", JSONArray(tier.perks.map { it.trim() }.filter { it.isNotEmpty() }.take(8)))
                        .put("popular", index == 1),
                )
            }
        })
        return api.sendJson(token, "POST", "/api/v1/projects", body)
            .parse { it.optJSONObject("project")?.let(::parseRemoteProject) }
    }

    suspend fun submitProject(token: String, projectId: String): RemoteResult<RemoteProject> =
        api.sendJson(token, "POST", "/api/v1/projects/${encode(projectId)}/submit", JSONObject())
            .parse { it.optJSONObject("project")?.let(::parseRemoteProject) }

    suspend fun updateProject(token: String, projectId: String, body: JSONObject): RemoteResult<RemoteProject> =
        api.sendJson(token, "PATCH", "/api/v1/projects/${encode(projectId)}", body)
            .parse { it.optJSONObject("project")?.let(::parseRemoteProject) }

    suspend fun addUpdate(token: String, projectId: String, title: String, content: String): RemoteResult<RemoteUpdateResult> =
        api.sendJson(
            token,
            "POST",
            "/api/v1/projects/${encode(projectId)}/updates",
            JSONObject().put("title", title).put("content", content),
        ).parse { root ->
            val update = root.optJSONObject("update")?.let(::parseRemoteUpdate) ?: return@parse null
            RemoteUpdateResult(update = update, notified = root.intValue("notified"))
        }

    suspend fun toggleMilestone(
        token: String,
        projectId: String,
        milestoneId: String,
        done: Boolean,
    ): RemoteResult<RemoteMilestoneResult> =
        api.sendJson(
            token,
            "POST",
            "/api/v1/projects/${encode(projectId)}/milestones/${encode(milestoneId)}/toggle",
            JSONObject().put("done", done),
        ).parse { root ->
            val milestone = root.optJSONObject("milestone")?.let(::parseRemoteMilestone) ?: return@parse null
            RemoteMilestoneResult(
                milestone = milestone,
                milestones = root.objects("milestones").mapNotNull(::parseRemoteMilestone),
            )
        }

    suspend fun sendShippingNotice(token: String, projectId: String, message: String? = null): RemoteResult<Int> {
        val body = JSONObject()
        if (!message.isNullOrBlank()) body.put("message", message)
        return api.sendJson(token, "POST", "/api/v1/projects/${encode(projectId)}/shipping-notices", body)
            .parse { it.intValue("notified") }
    }

    suspend fun createReport(token: String, projectId: String, reason: String, detail: String): RemoteResult<RemoteReport> =
        api.sendJson(
            token,
            "POST",
            "/api/v1/projects/${encode(projectId)}/reports",
            JSONObject().put("reason", reason).put("detail", detail),
        ).parse { it.optJSONObject("report")?.let(::parseRemoteReport) }

    // ------------------------------------------------------------------
    // Admin
    // ------------------------------------------------------------------

    suspend fun adminProjects(token: String, page: Int, limit: Int = 50): RemoteResult<RemoteProjectPage> =
        api.getJson(token, "/api/v1/admin/projects?page=$page&limit=$limit").parse(::parseRemoteProjectPage)

    suspend fun adminReview(token: String, projectId: String, approve: Boolean, note: String? = null): RemoteResult<RemoteProject> {
        val body = JSONObject().put("approve", approve)
        if (!note.isNullOrBlank()) body.put("note", note)
        return api.sendJson(token, "POST", "/api/v1/admin/projects/${encode(projectId)}/review", body)
            .parse { it.optJSONObject("project")?.let(::parseRemoteProject) }
    }

    suspend fun adminUnpublish(token: String, projectId: String, note: String? = null): RemoteResult<RemoteProject> {
        val body = JSONObject()
        if (note != null) body.put("note", note)
        return api.sendJson(token, "POST", "/api/v1/admin/projects/${encode(projectId)}/unpublish", body)
            .parse { it.optJSONObject("project")?.let(::parseRemoteProject) }
    }

    suspend fun adminRestore(token: String, projectId: String): RemoteResult<RemoteProject> =
        api.sendJson(token, "POST", "/api/v1/admin/projects/${encode(projectId)}/restore", JSONObject())
            .parse { it.optJSONObject("project")?.let(::parseRemoteProject) }

    suspend fun adminReports(token: String, status: String? = null): RemoteResult<List<RemoteReport>> {
        val suffix = if (status.isNullOrBlank()) "?limit=100" else "?status=${encode(status)}&limit=100"
        return api.getJson(token, "/api/v1/admin/reports$suffix").parse { root ->
            root.objects("items").mapNotNull(::parseRemoteReport)
        }
    }

    suspend fun adminResolveReport(token: String, reportId: String, dismissed: Boolean): RemoteResult<RemoteReport> =
        api.sendJson(
            token,
            "POST",
            "/api/v1/admin/reports/${encode(reportId)}/resolve",
            JSONObject().put("dismissed", dismissed),
        ).parse { it.optJSONObject("report")?.let(::parseRemoteReport) }

    suspend fun adminSetAnnouncement(token: String, announcement: String): RemoteResult<RemoteOps> =
        api.sendJson(token, "PUT", "/api/v1/admin/ops/announcement", JSONObject().put("announcement", announcement))
            .parse(::parseRemoteOps)

    suspend fun adminSetFeatured(token: String, projectId: String?): RemoteResult<RemoteOps> =
        api.sendJson(
            token,
            "PUT",
            "/api/v1/admin/ops/featured",
            JSONObject().put("projectId", projectId ?: JSONObject.NULL),
        ).parse(::parseRemoteOps)

    suspend fun adminAuditLogs(token: String, limit: Int = 8): RemoteResult<List<RemoteAuditEntry>> =
        api.getJson(token, "/api/v1/admin/audit-logs?limit=$limit").parse { root ->
            root.objects("items").mapNotNull(::parseRemoteAuditEntry)
        }

    suspend fun adminModeration(token: String, status: String = "pending"): RemoteResult<List<RemoteModerationItem>> =
        api.getJson(token, "/api/v1/admin/moderation?status=${encode(status)}").parse { root ->
            root.objects("items").mapNotNull(::parseRemoteModerationItem)
        }

    suspend fun adminResolveModeration(token: String, id: String, approve: Boolean): RemoteResult<RemoteModerationItem> =
        api.sendJson(
            token,
            "POST",
            "/api/v1/admin/moderation/${encode(id)}/resolve",
            JSONObject().put("approve", approve),
        ).parse { it.optJSONObject("item")?.let(::parseRemoteModerationItem) }

    suspend fun adminUsers(
        token: String,
        query: String = "",
        page: Int = 1,
        limit: Int = 30,
    ): RemoteResult<RemoteAdminUserPage> {
        val search = if (query.isBlank()) "" else "&q=${encode(query)}"
        return api.getJson(token, "/api/v1/admin/users?page=$page&limit=$limit$search")
            .parse(::parseRemoteAdminUserPage)
    }

    suspend fun adminSetUserStatus(token: String, userId: String, status: String): RemoteResult<RemoteAdminUser> =
        api.sendJson(
            token,
            "POST",
            "/api/v1/admin/users/${encode(userId)}/status",
            JSONObject().put("status", status),
        ).parse { it.optJSONObject("user")?.let(::parseRemoteAdminUser) }

    // ------------------------------------------------------------------
    // Account lifecycle: export, sessions, self-service deletion
    // ------------------------------------------------------------------

    /** Returns the raw `data` object of the export envelope (formatVersion 1). */
    suspend fun exportData(token: String): RemoteResult<JSONObject> =
        api.getJson(token, "/api/v1/me/export")

    suspend fun sessions(token: String): RemoteResult<List<RemoteSessionInfo>> =
        api.getJson(token, "/api/v1/me/sessions").parse { root ->
            root.objects("items").mapNotNull(::parseRemoteSession)
        }

    suspend fun revokeSession(token: String, sessionId: String): RemoteResult<Unit> =
        api.sendJson(token, "DELETE", "/api/v1/me/sessions/${encode(sessionId)}", null).parse { root ->
            if (root.boolValue("revoked", true)) Unit else null
        }

    suspend fun requestDeletion(token: String): RemoteResult<RemoteDeletionRequest> =
        api.sendJson(token, "POST", "/api/v1/me/deletion/request", JSONObject())
            .parse(::parseRemoteDeletionRequest)

    suspend fun confirmDeletion(token: String, code: String): RemoteResult<RemoteDeletionResult> =
        api.sendJson(
            token,
            "POST",
            "/api/v1/me/deletion/confirm",
            JSONObject().put("code", code),
        ).parse(::parseRemoteDeletionResult)

    private companion object {
        const val INCOMPLETE = "服务返回的数据不完整，请稍后重试"
    }
}

data class RemoteOrderPage(val items: List<RemoteOrder>, val total: Int)
