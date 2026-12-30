package com.gongmu.app.data.remote

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.OffsetDateTime

/**
 * Data transfer objects that mirror the server's camelCase JSON exactly.
 * They are intentionally separate from the app's serializable UI models: the
 * mapping in RemoteMappers.kt is the single place where API fields become
 * [com.gongmu.app.data.Project], [com.gongmu.app.data.SupportOrder], etc.
 */

fun parseRemoteTime(raw: String?): Long {
    if (raw.isNullOrBlank()) return 0L
    return runCatching { Instant.parse(raw).toEpochMilli() }.getOrElse {
        runCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }.getOrElse {
            raw.toLongOrNull() ?: 0L
        }
    }
}

data class RemoteOps(
    val announcement: String,
    val featuredProjectId: String?,
    val featuredProject: RemoteProject?,
)

data class RemoteProjectPage(
    val items: List<RemoteProject>,
    val total: Int,
    val page: Int,
    val limit: Int,
)

data class RemoteProject(
    val id: String,
    val slug: String,
    val creatorId: String,
    val title: String,
    val tagline: String,
    val genre: String,
    val genres: List<String>,
    val cover: String,
    val goal: Int,
    val raised: Int,
    val supporters: Int,
    val endAt: Long,
    val status: String,
    val reviewStatus: String,
    val reviewNote: String?,
    val episodeCount: Int,
    val duration: String,
    val createdAt: Long,
    val updatedAt: Long,
    val publishedAt: Long?,
    val creator: RemoteCreatorBrief?,
    val synopsis: String,
    val tools: List<String>,
    val creatorNote: String,
    val highlights: List<RemoteHighlight>,
    val milestones: List<RemoteMilestone>,
    val updates: List<RemoteUpdate>,
    val tiers: List<RemoteTier>,
)

data class RemoteHighlight(val label: String, val text: String)

data class RemoteMilestone(
    val id: String,
    val title: String,
    val description: String,
    val targetDate: Long,
    val done: Boolean,
)

data class RemoteUpdate(
    val id: String,
    val title: String,
    val content: String,
    val createdAt: Long,
    val likes: Int,
    val pinned: Boolean,
)

data class RemoteTier(
    val id: String,
    val title: String,
    val description: String,
    val price: Int,
    val limit: Int?,
    val claimed: Int,
    val estimatedDelivery: String,
    val perks: List<String>,
    val popular: Boolean,
)

data class RemoteCreatorBrief(
    val id: String,
    val nickname: String,
    val handle: String?,
    val avatarColor: String?,
    val bio: String?,
    val studio: String,
    val specialty: String,
    val verified: Boolean,
    val followersCount: Int,
    val followedAt: Long? = null,
)

data class RemoteCreatorPage(
    val id: String,
    val nickname: String,
    val handle: String?,
    val avatarColor: String?,
    val bio: String?,
    val studio: String,
    val specialty: String,
    val verified: Boolean,
    val followersCount: Int,
    val completedCount: Int,
    val isFollowing: Boolean,
    val projects: List<RemoteProject>,
)

data class RemoteReply(
    val id: String,
    val parentCommentId: String,
    val projectId: String,
    val content: String,
    val createdAt: Long,
    val authorId: String,
    val authorName: String,
    val authorAvatar: String,
)

data class RemoteComment(
    val id: String,
    val projectId: String,
    val content: String,
    val createdAt: Long,
    val authorId: String,
    val authorName: String,
    val authorAvatar: String,
    val likeCount: Int,
    val likedByMe: Boolean,
    val isSupporter: Boolean,
    val replies: List<RemoteReply>,
)

data class RemoteOrder(
    val id: String,
    val orderNo: String,
    val userId: String,
    val projectId: String,
    val projectTitle: String,
    val projectCover: String,
    val projectSlug: String?,
    val tierId: String?,
    val tierTitle: String,
    val amount: Int,
    val message: String?,
    val anonymous: Boolean,
    val status: String,
    val estimatedDelivery: String?,
    val perks: List<String>,
    val createdAt: Long,
)

data class RemoteNotification(
    val id: String,
    val type: String,
    val title: String,
    val body: String,
    val createdAt: Long,
    val read: Boolean,
    val projectId: String?,
)

data class RemoteNotificationList(
    val items: List<RemoteNotification>,
    val unreadCount: Int,
)

data class RemoteWatchEntry(
    val clipKey: String,
    val positionMs: Long,
    val updatedAt: Long,
)

data class RemoteReport(
    val id: String,
    val projectId: String,
    val projectTitle: String,
    val reporterName: String,
    val reason: String,
    val detail: String,
    val createdAt: Long,
    val status: String,
)

data class RemoteFollowResult(
    val following: Boolean,
    val creatorId: String,
    val followersCount: Int,
)

data class RemoteToggleResult(
    val active: Boolean,
    val projectId: String,
)

data class RemoteSupportResult(
    val order: RemoteOrder,
    val reachedGoal: Boolean,
    val duplicate: Boolean,
)

data class RemoteUpdateResult(
    val update: RemoteUpdate,
    val notified: Int,
)

data class RemoteMilestoneResult(
    val milestone: RemoteMilestone,
    val milestones: List<RemoteMilestone>,
)

data class RemoteLikeResult(
    val commentId: String,
    val liked: Boolean,
    val likeCount: Int,
)

data class RemoteAnalytics(
    val projectId: String,
    val supporters: List<RemoteSupporter>,
)

data class RemoteSupporter(
    val userId: String?,
    val displayName: String,
    val avatarColor: String,
    val anonymous: Boolean,
    val tierTitle: String,
    val amount: Int,
    val createdAt: Long,
)

data class RemoteAuditEntry(
    val id: String,
    val actorName: String?,
    val action: String,
    val entityType: String?,
    val entityId: String?,
    val createdAt: Long,
)

data class RemoteModerationItem(
    val id: String,
    val projectId: String?,
    val contentType: String,
    val content: String,
    val status: String,
    val matchedTerm: String?,
    val createdAt: Long,
)

data class RemoteSessionInfo(
    val id: String,
    val device: String,
    val createdAt: Long,
    val lastSeenAt: Long,
    val expiresAt: Long,
    val current: Boolean,
)

data class RemoteDeletionRequest(
    val requested: Boolean,
    val purpose: String,
    val provider: String,
    val expiresInSeconds: Int,
    val resendAfterSeconds: Int,
    val devCode: String?,
)

data class RemoteDeletionResult(
    val deleted: Boolean,
    val deletedAt: Long,
)

data class RemoteAdminUser(
    val id: String,
    val phone: String?,
    val nickname: String,
    val handle: String?,
    val avatarColor: String?,
    val bio: String?,
    val role: String,
    val status: String,
    val profileCompleted: Boolean,
    val createdAt: Long,
    val deletedAt: Long?,
    val activeSessionCount: Int,
)

data class RemoteAdminUserPage(
    val items: List<RemoteAdminUser>,
    val total: Int,
)

// ---------------------------------------------------------------------------
// JSON -> DTO parsing
// ---------------------------------------------------------------------------

internal fun JSONObject.text(name: String): String =
    if (!has(name) || isNull(name)) "" else optString(name, "")

internal fun JSONObject.textOrNull(name: String): String? =
    if (!has(name) || isNull(name)) null else optString(name, "").takeIf { it.isNotBlank() }

internal fun JSONObject.intValue(name: String, default: Int = 0): Int =
    if (!has(name) || isNull(name)) default else optInt(name, default)

internal fun JSONObject.longValue(name: String, default: Long = 0L): Long =
    if (!has(name) || isNull(name)) default else optLong(name, default)

internal fun JSONObject.boolValue(name: String, default: Boolean = false): Boolean =
    if (!has(name) || isNull(name)) default else optBoolean(name, default)

internal fun JSONObject.objects(name: String): List<JSONObject> {
    val array = optJSONArray(name) ?: return emptyList()
    val result = ArrayList<JSONObject>(array.length())
    for (index in 0 until array.length()) {
        array.optJSONObject(index)?.let { result.add(it) }
    }
    return result
}

internal fun JSONObject.strings(name: String): List<String> {
    val array: JSONArray = optJSONArray(name) ?: return emptyList()
    val result = ArrayList<String>(array.length())
    for (index in 0 until array.length()) {
        if (!array.isNull(index)) {
            val value = array.optString(index, "")
            if (value.isNotEmpty()) result.add(value)
        }
    }
    return result
}

fun parseRemoteUser(json: JSONObject?): RemoteUser? {
    if (json == null) return null
    val id = json.text("id")
    val nickname = json.text("nickname")
    if (id.isBlank() || nickname.isBlank()) return null
    return RemoteUser(
        id = id,
        phone = json.textOrNull("phone"),
        nickname = nickname,
        handle = json.textOrNull("handle"),
        avatarColor = json.textOrNull("avatarColor"),
        bio = json.textOrNull("bio"),
        role = json.text("role").ifBlank { "user" },
        profileCompleted = json.boolValue("profileCompleted", true),
        createdAt = parseRemoteTime(json.textOrNull("createdAt")).takeIf { it > 0L },
    )
}

fun parseRemoteCreatorBrief(json: JSONObject): RemoteCreatorBrief = RemoteCreatorBrief(
    id = json.text("id"),
    nickname = json.text("nickname"),
    handle = json.textOrNull("handle"),
    avatarColor = json.textOrNull("avatarColor"),
    bio = json.textOrNull("bio"),
    studio = json.text("studio"),
    specialty = json.text("specialty"),
    verified = json.boolValue("verified"),
    followersCount = json.intValue("followersCount"),
    followedAt = parseRemoteTime(json.textOrNull("followedAt")).takeIf { it > 0L },
)

fun parseRemoteTier(json: JSONObject): RemoteTier? {
    val id = json.text("id")
    if (id.isBlank()) return null
    val limit = when {
        !json.has("limitCount") && !json.has("limit") -> null
        json.has("limitCount") && json.isNull("limitCount") -> null
        json.has("limitCount") -> json.intValue("limitCount")
        json.isNull("limit") -> null
        else -> json.intValue("limit")
    }
    return RemoteTier(
        id = id,
        title = json.text("title"),
        description = json.text("description"),
        price = json.intValue("price"),
        limit = limit,
        claimed = json.intValue("claimed"),
        estimatedDelivery = json.text("estimatedDelivery"),
        perks = json.strings("perks"),
        popular = json.boolValue("popular"),
    )
}

fun parseRemoteMilestone(json: JSONObject): RemoteMilestone? {
    val id = json.text("id")
    if (id.isBlank()) return null
    return RemoteMilestone(
        id = id,
        title = json.text("title"),
        description = json.text("description"),
        targetDate = parseRemoteTime(json.textOrNull("targetDate") ?: json.opt("targetDate")?.toString()),
        done = json.boolValue("done"),
    )
}

fun parseRemoteUpdate(json: JSONObject): RemoteUpdate? {
    val id = json.text("id")
    if (id.isBlank()) return null
    return RemoteUpdate(
        id = id,
        title = json.text("title"),
        content = json.text("content"),
        createdAt = parseRemoteTime(json.textOrNull("createdAt") ?: json.opt("createdAt")?.toString()),
        likes = json.intValue("likes"),
        pinned = json.boolValue("pinned"),
    )
}

fun parseRemoteProject(json: JSONObject?): RemoteProject? {
    if (json == null) return null
    val id = json.text("id")
    val slug = json.text("slug")
    if (id.isBlank() || slug.isBlank()) return null
    return RemoteProject(
        id = id,
        slug = slug,
        creatorId = json.text("creatorId"),
        title = json.text("title"),
        tagline = json.text("tagline"),
        genre = json.text("genre"),
        genres = json.strings("genres"),
        cover = json.text("cover").ifBlank { "midnight-letter" },
        goal = json.intValue("goal"),
        raised = json.intValue("raised"),
        supporters = json.intValue("supporters"),
        endAt = parseRemoteTime(json.textOrNull("endAt") ?: json.opt("endAt")?.toString()),
        status = json.text("status").ifBlank { "crowdfunding" },
        reviewStatus = json.text("reviewStatus").ifBlank { "approved" },
        reviewNote = json.textOrNull("reviewNote"),
        episodeCount = json.intValue("episodeCount", 6),
        duration = json.text("duration"),
        createdAt = parseRemoteTime(json.textOrNull("createdAt") ?: json.opt("createdAt")?.toString()),
        updatedAt = parseRemoteTime(json.textOrNull("updatedAt") ?: json.opt("updatedAt")?.toString()),
        publishedAt = (json.textOrNull("publishedAt") ?: json.opt("publishedAt")?.toString())
            ?.let(::parseRemoteTime)?.takeIf { it > 0L },
        creator = json.optJSONObject("creator")?.let(::parseRemoteCreatorBrief),
        synopsis = json.text("synopsis"),
        tools = json.strings("tools"),
        creatorNote = json.text("creatorNote"),
        highlights = json.objects("highlights").map { RemoteHighlight(it.text("label"), it.text("text")) },
        milestones = json.objects("milestones").mapNotNull(::parseRemoteMilestone),
        updates = json.objects("updates").mapNotNull(::parseRemoteUpdate),
        tiers = json.objects("tiers").mapNotNull(::parseRemoteTier),
    )
}

fun parseRemoteProjectPage(json: JSONObject): RemoteProjectPage = RemoteProjectPage(
    items = json.objects("items").mapNotNull(::parseRemoteProject),
    total = json.optJSONObject("pagination")?.intValue("total", -1)
        ?: json.intValue("total", -1),
    page = json.optJSONObject("pagination")?.intValue("page", 1) ?: json.intValue("page", 1),
    limit = json.optJSONObject("pagination")?.intValue("limit", 20) ?: json.intValue("limit", 20),
)

fun parseRemoteOps(json: JSONObject): RemoteOps = RemoteOps(
    announcement = json.text("announcement"),
    featuredProjectId = json.textOrNull("featuredProjectId"),
    featuredProject = parseRemoteProject(json.optJSONObject("featuredProject")),
)

private fun parseRemoteAuthor(json: JSONObject?): Triple<String, String, String> {
    if (json == null) return Triple("", "幕友", "#6F9B6A")
    return Triple(
        json.text("id"),
        json.text("nickname").ifBlank { "幕友" },
        json.text("avatarColor").ifBlank { "#6F9B6A" },
    )
}

fun parseRemoteReply(json: JSONObject): RemoteReply? {
    val id = json.text("id")
    if (id.isBlank()) return null
    val (authorId, name, avatar) = parseRemoteAuthor(json.optJSONObject("author"))
    return RemoteReply(
        id = id,
        parentCommentId = json.text("parentCommentId"),
        projectId = json.text("projectId"),
        content = json.text("content"),
        createdAt = parseRemoteTime(json.textOrNull("createdAt") ?: json.opt("createdAt")?.toString()),
        authorId = authorId,
        authorName = name,
        authorAvatar = avatar,
    )
}

fun parseRemoteComment(json: JSONObject): RemoteComment? {
    val id = json.text("id")
    if (id.isBlank()) return null
    val (authorId, name, avatar) = parseRemoteAuthor(json.optJSONObject("author"))
    return RemoteComment(
        id = id,
        projectId = json.text("projectId"),
        content = json.text("content"),
        createdAt = parseRemoteTime(json.textOrNull("createdAt") ?: json.opt("createdAt")?.toString()),
        authorId = authorId,
        authorName = name,
        authorAvatar = avatar,
        likeCount = json.intValue("likeCount"),
        likedByMe = json.boolValue("likedByMe"),
        isSupporter = json.boolValue("isSupporter"),
        replies = json.objects("replies").mapNotNull(::parseRemoteReply),
    )
}

fun parseRemoteOrder(json: JSONObject?): RemoteOrder? {
    if (json == null) return null
    val id = json.text("id")
    if (id.isBlank()) return null
    val project = json.optJSONObject("project")
    return RemoteOrder(
        id = id,
        orderNo = json.text("orderNo"),
        userId = json.text("userId"),
        projectId = json.text("projectId"),
        projectTitle = project?.text("title").orEmpty(),
        projectCover = project?.text("cover").orEmpty(),
        projectSlug = project?.textOrNull("slug"),
        tierId = json.textOrNull("tierId"),
        tierTitle = json.text("tierTitle"),
        amount = json.intValue("amount"),
        message = json.textOrNull("message"),
        anonymous = json.boolValue("anonymous"),
        status = json.text("status"),
        estimatedDelivery = json.textOrNull("estimatedDelivery"),
        perks = json.strings("perks"),
        createdAt = parseRemoteTime(json.textOrNull("createdAt") ?: json.opt("createdAt")?.toString()),
    )
}

fun parseRemoteNotification(json: JSONObject): RemoteNotification? {
    val id = json.text("id")
    if (id.isBlank()) return null
    return RemoteNotification(
        id = id,
        type = json.text("type"),
        title = json.text("title"),
        body = json.text("body"),
        createdAt = parseRemoteTime(json.textOrNull("createdAt") ?: json.opt("createdAt")?.toString()),
        read = json.boolValue("read"),
        projectId = json.textOrNull("projectId"),
    )
}

fun parseRemoteReport(json: JSONObject?): RemoteReport? {
    if (json == null) return null
    val id = json.text("id")
    if (id.isBlank()) return null
    val project = json.optJSONObject("project")
    val reporter = json.optJSONObject("reporter")
    return RemoteReport(
        id = id,
        projectId = json.text("projectId"),
        projectTitle = project?.text("title").orEmpty(),
        reporterName = reporter?.text("nickname").orEmpty(),
        reason = json.text("reason"),
        detail = json.text("detail"),
        createdAt = parseRemoteTime(json.textOrNull("createdAt") ?: json.opt("createdAt")?.toString()),
        status = json.text("status"),
    )
}

fun parseRemoteCreatorPage(json: JSONObject): RemoteCreatorPage? {
    val id = json.text("id")
    if (id.isBlank()) return null
    return RemoteCreatorPage(
        id = id,
        nickname = json.text("nickname"),
        handle = json.textOrNull("handle"),
        avatarColor = json.textOrNull("avatarColor"),
        bio = json.textOrNull("bio"),
        studio = json.text("studio"),
        specialty = json.text("specialty"),
        verified = json.boolValue("verified"),
        followersCount = json.intValue("followersCount"),
        completedCount = json.intValue("completedCount"),
        isFollowing = json.boolValue("isFollowing"),
        projects = json.objects("projects").mapNotNull(::parseRemoteProject),
    )
}

fun parseRemoteAnalytics(json: JSONObject): RemoteAnalytics = RemoteAnalytics(
    projectId = json.text("projectId"),
    supporters = json.objects("sampleSupporters").map { supporter ->
        RemoteSupporter(
            userId = supporter.textOrNull("userId"),
            displayName = supporter.text("displayName").ifBlank { "幕友" },
            avatarColor = supporter.text("avatarColor").ifBlank { "#6F9B6A" },
            anonymous = supporter.boolValue("anonymous"),
            tierTitle = supporter.text("tierTitle"),
            amount = supporter.intValue("amount"),
            createdAt = parseRemoteTime(supporter.textOrNull("createdAt") ?: supporter.opt("createdAt")?.toString()),
        )
    },
)

fun parseRemoteAuditEntry(json: JSONObject): RemoteAuditEntry? {
    val id = json.text("id")
    if (id.isBlank()) return null
    return RemoteAuditEntry(
        id = id,
        actorName = json.textOrNull("actorName"),
        action = json.text("action"),
        entityType = json.textOrNull("entityType"),
        entityId = json.textOrNull("entityId"),
        createdAt = parseRemoteTime(json.textOrNull("createdAt") ?: json.opt("createdAt")?.toString()),
    )
}

fun parseRemoteModerationItem(json: JSONObject): RemoteModerationItem? {
    val id = json.text("id")
    if (id.isBlank()) return null
    return RemoteModerationItem(
        id = id,
        projectId = json.textOrNull("projectId"),
        contentType = json.text("contentType"),
        content = json.text("content"),
        status = json.text("status"),
        matchedTerm = json.textOrNull("matchedTerm"),
        createdAt = parseRemoteTime(json.textOrNull("createdAt") ?: json.opt("createdAt")?.toString()),
    )
}

fun parseRemoteSession(json: JSONObject): RemoteSessionInfo? {
    val id = json.text("id")
    if (id.isBlank()) return null
    return RemoteSessionInfo(
        id = id,
        device = json.text("device"),
        createdAt = parseRemoteTime(json.textOrNull("createdAt") ?: json.opt("createdAt")?.toString()),
        lastSeenAt = parseRemoteTime(json.textOrNull("lastSeenAt") ?: json.opt("lastSeenAt")?.toString()),
        expiresAt = parseRemoteTime(json.textOrNull("expiresAt") ?: json.opt("expiresAt")?.toString()),
        current = json.boolValue("current"),
    )
}

fun parseRemoteDeletionRequest(json: JSONObject): RemoteDeletionRequest = RemoteDeletionRequest(
    requested = json.boolValue("requested", true),
    purpose = json.text("purpose"),
    provider = json.text("provider"),
    expiresInSeconds = json.intValue("expiresInSeconds", 300),
    resendAfterSeconds = json.intValue("resendAfterSeconds", 60),
    devCode = json.textOrNull("devCode"),
)

fun parseRemoteDeletionResult(json: JSONObject): RemoteDeletionResult = RemoteDeletionResult(
    deleted = json.boolValue("deleted"),
    deletedAt = parseRemoteTime(json.textOrNull("deletedAt") ?: json.opt("deletedAt")?.toString()),
)

fun parseRemoteAdminUser(json: JSONObject): RemoteAdminUser? {
    val id = json.text("id")
    if (id.isBlank()) return null
    return RemoteAdminUser(
        id = id,
        phone = json.textOrNull("phone"),
        nickname = json.text("nickname").ifBlank { "未命名用户" },
        handle = json.textOrNull("handle"),
        avatarColor = json.textOrNull("avatarColor"),
        bio = json.textOrNull("bio"),
        role = json.text("role").ifBlank { "user" },
        status = json.text("status").ifBlank { "active" },
        profileCompleted = json.boolValue("profileCompleted"),
        createdAt = parseRemoteTime(json.textOrNull("createdAt") ?: json.opt("createdAt")?.toString()),
        deletedAt = (json.textOrNull("deletedAt") ?: json.opt("deletedAt")?.toString())
            ?.let(::parseRemoteTime)?.takeIf { it > 0L },
        activeSessionCount = json.intValue("activeSessionCount"),
    )
}

fun parseRemoteAdminUserPage(json: JSONObject): RemoteAdminUserPage = RemoteAdminUserPage(
    items = json.objects("items").mapNotNull(::parseRemoteAdminUser),
    total = json.optJSONObject("pagination")?.intValue("total", -1) ?: json.intValue("total", -1),
)
