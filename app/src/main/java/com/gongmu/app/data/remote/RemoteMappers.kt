package com.gongmu.app.data.remote

import com.gongmu.app.data.AppNotification
import com.gongmu.app.data.AuditEntry
import com.gongmu.app.data.Catalog
import com.gongmu.app.data.CommentReply
import com.gongmu.app.data.Creator
import com.gongmu.app.data.Milestone
import com.gongmu.app.data.Project
import com.gongmu.app.data.ProjectComment
import com.gongmu.app.data.ProjectHighlight
import com.gongmu.app.data.ProjectStatus
import com.gongmu.app.data.ProjectUpdate
import com.gongmu.app.data.PublicBacker
import com.gongmu.app.data.REPORT_DISMISSED
import com.gongmu.app.data.REPORT_PENDING
import com.gongmu.app.data.REPORT_RESOLVED
import com.gongmu.app.data.RewardTier
import com.gongmu.app.data.SupportOrder
import com.gongmu.app.data.UserProfile
import com.gongmu.app.data.WatchHistoryEntry
import com.gongmu.app.data.WatchCatalog
import com.gongmu.app.data.ReportRecord
import com.gongmu.app.data.ReviewRecord

/**
 * Explicit DTO -> app model mapping. Nothing here touches Android APIs, so it
 * is covered by plain JVM tests through the remote gateway and ViewModel.
 */

private const val DEFAULT_AVATAR = "#746F64"
private const val ANONYMOUS_AVATAR = "#857C70"

fun RemoteProject.toAppProject(
    comments: List<ProjectComment> = emptyList(),
    backers: List<PublicBacker> = emptyList(),
): Project {
    val coverSpec = Catalog.cover(cover)
    return Project(
        id = id,
        slug = slug,
        title = title,
        tagline = tagline,
        genre = genre,
        genres = genres.ifEmpty { listOf(genre).filter { it.isNotBlank() } },
        synopsis = synopsis,
        cover = cover,
        accent = coverSpec.accentHex,
        status = when (status) {
            "production" -> ProjectStatus.PRODUCTION
            "released" -> ProjectStatus.RELEASED
            else -> ProjectStatus.CROWDFUNDING
        },
        goal = goal,
        raised = raised,
        supporters = supporters,
        startAt = publishedAt ?: createdAt,
        endAt = endAt,
        createdAt = createdAt,
        episodeCount = episodeCount,
        deliveredEpisodes = if (status == "released") episodeCount else 0,
        duration = duration,
        rating = null,
        tools = tools,
        creatorId = creatorId,
        creatorNote = creatorNote,
        highlights = highlights.map { ProjectHighlight(it.label, it.text) },
        reelLines = listOfNotNull(
            tagline.takeIf { it.isNotBlank() },
            creatorNote.takeIf { it.isNotBlank() },
        ).ifEmpty { listOf("一个正在被共同写下的故事。") },
        tiers = tiers.map { it.toRewardTier() },
        milestones = milestones.map { it.toMilestone() },
        updates = updates.map { it.toProjectUpdate() },
        comments = comments,
        backers = backers,
    )
}

fun RemoteTier.toRewardTier(): RewardTier = RewardTier(
    id = id,
    title = title,
    description = description,
    price = price,
    limit = limit,
    claimed = claimed,
    estimatedDelivery = estimatedDelivery,
    perks = perks,
    popular = popular,
)

fun RemoteMilestone.toMilestone(): Milestone = Milestone(
    id = id,
    title = title,
    description = description,
    targetDate = targetDate,
    done = done,
)

fun RemoteUpdate.toProjectUpdate(): ProjectUpdate = ProjectUpdate(
    id = id,
    title = title,
    content = content,
    createdAt = createdAt,
    likes = likes,
    pinned = pinned,
)

fun RemoteCreatorBrief.toCreator(completedCount: Int = 0): Creator = Creator(
    id = id,
    name = nickname.ifBlank { "共幕作者" },
    handle = handle.orEmpty(),
    studio = studio,
    bio = bio.orEmpty(),
    avatarColor = avatarColor?.takeIf { it.isNotBlank() } ?: DEFAULT_AVATAR,
    verified = verified,
    followers = followersCount,
    completedCount = completedCount,
    specialty = specialty,
)

fun RemoteCreatorPage.toCreator(): Creator = Creator(
    id = id,
    name = nickname.ifBlank { "共幕作者" },
    handle = handle.orEmpty(),
    studio = studio,
    bio = bio.orEmpty(),
    avatarColor = avatarColor?.takeIf { it.isNotBlank() } ?: DEFAULT_AVATAR,
    verified = verified,
    followers = followersCount,
    completedCount = completedCount,
    specialty = specialty,
)

fun RemoteUser.toUserProfile(now: Long = System.currentTimeMillis()): UserProfile = UserProfile(
    id = id,
    name = nickname.ifBlank { "共幕用户" },
    handle = handle.orEmpty(),
    bio = bio.orEmpty(),
    avatarColor = avatarColor?.uppercase()?.takeIf { it.isNotBlank() } ?: "#F25A36",
    joinedAt = createdAt ?: now,
)

fun RemoteComment.toProjectComment(): ProjectComment = ProjectComment(
    id = id,
    userId = authorId,
    userName = authorName,
    avatarColor = authorAvatar,
    content = content,
    createdAt = createdAt,
    isSupporter = isSupporter,
)

fun RemoteReply.toCommentReply(): CommentReply = CommentReply(
    id = id,
    parentCommentId = parentCommentId,
    projectId = projectId,
    userId = authorId,
    userName = authorName,
    avatarColor = authorAvatar,
    content = content,
    createdAt = createdAt,
)

fun RemoteOrder.toSupportOrder(): SupportOrder = SupportOrder(
    id = id,
    orderNo = orderNo,
    projectId = projectId,
    projectTitle = projectTitle.ifBlank { "共幕项目" },
    projectCover = projectCover,
    tierId = tierId,
    tierTitle = tierTitle.ifBlank { "随心支持" },
    amount = amount,
    createdAt = createdAt,
    status = when (status) {
        "paid" -> "已支持"
        "pending" -> "待支付"
        "refunded" -> "已退款"
        else -> status.ifBlank { "已支持" }
    },
    estimatedDelivery = estimatedDelivery,
    perks = perks,
    message = message,
    anonymous = anonymous,
)

fun RemoteNotification.toAppNotification(slugByProjectId: Map<String, String>): AppNotification {
    val slug = projectId?.let { slugByProjectId[it] }
    return AppNotification(
        id = id,
        type = type.ifBlank { "SYSTEM" },
        title = title,
        body = body,
        createdAt = createdAt,
        read = read,
        projectSlug = slug,
        clipId = slug?.let { WatchCatalog.clipForSlug(it)?.id },
    )
}

fun RemoteOps.toAnnouncement(): String = announcement

fun remoteReportStatus(status: String): String = when (status) {
    "pending" -> REPORT_PENDING
    "resolved" -> REPORT_RESOLVED
    "dismissed" -> REPORT_DISMISSED
    else -> status
}

fun RemoteReport.toReportRecord(): ReportRecord = ReportRecord(
    id = id,
    projectId = projectId,
    projectTitle = projectTitle.ifBlank { "共幕项目" },
    reporterName = reporterName.ifBlank { "幕友" },
    reason = reason,
    detail = detail,
    createdAt = createdAt,
    status = remoteReportStatus(status),
)

fun RemoteSupporter.toPublicBacker(index: Int): PublicBacker = PublicBacker(
    id = userId?.takeIf { it.isNotBlank() } ?: "anon_$index",
    userName = displayName.ifBlank { if (anonymous) "匿名支持者" else "幕友" },
    avatarColor = avatarColor.ifBlank { if (anonymous) ANONYMOUS_AVATAR else DEFAULT_AVATAR },
    tierTitle = tierTitle,
    amount = amount,
    createdAt = createdAt,
    anonymous = anonymous,
)

fun RemoteWatchEntry.toWatchHistoryEntry(): WatchHistoryEntry = WatchHistoryEntry(
    clipId = clipKey,
    positionMs = positionMs,
    updatedAt = updatedAt,
)

private val AUDIT_ACTION_LABELS = mapOf(
    "project.review" to "审核了项目",
    "project.unpublish" to "下架了项目",
    "project.restore" to "恢复了项目",
    "project.resubmit" to "重新提交了项目",
    "report.resolve" to "处理了举报",
    "ops.announcement.update" to "更新了首页公告",
    "ops.featured.update" to "更新了首页推荐",
    "moderation.resolve" to "处理了内容审核",
    "user.status.update" to "更新了用户状态",
)

fun RemoteAuditEntry.toAuditEntry(): AuditEntry = AuditEntry(
    id = id,
    text = buildString {
        append(actorName ?: "管理员")
        append(" ")
        append(AUDIT_ACTION_LABELS[action] ?: action)
        val target = entityId
        if (!target.isNullOrBlank()) {
            append("（")
            append(entityType ?: "对象")
            append(" ")
            append(target)
            append("）")
        }
    },
    createdAt = createdAt,
)

fun remoteReviewRecord(project: RemoteProject, submittedAt: Long = project.createdAt): ReviewRecord =
    ReviewRecord(
        projectId = project.id,
        projectTitle = project.title,
        creatorName = project.creator?.nickname ?: project.creatorId,
        status = project.reviewStatus,
        submittedAt = submittedAt,
        reviewedAt = project.updatedAt.takeIf { it > 0L },
        note = project.reviewNote,
    )

/** Simple stand-in used by remote-mode list placeholders; never contains demo ids. */
fun emptyRemoteData(): com.gongmu.app.data.AppData = com.gongmu.app.data.AppData(
    user = UserProfile("", "", "", "", "#F25A36", 0L),
    creators = emptyList(),
    projects = emptyList(),
    orders = emptyList(),
    favorites = emptyList(),
)
