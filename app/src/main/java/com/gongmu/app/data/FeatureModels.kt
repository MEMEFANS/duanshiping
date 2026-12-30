package com.gongmu.app.data

import java.io.Serializable

data class WatchHistoryEntry(
    val clipId: String,
    val positionMs: Long,
    val updatedAt: Long,
) : Serializable

data class AppNotification(
    val id: String,
    val type: String,
    val title: String,
    val body: String,
    val createdAt: Long,
    val read: Boolean = false,
    val projectSlug: String? = null,
    val clipId: String? = null,
) : Serializable

data class CommentReply(
    val id: String,
    val parentCommentId: String,
    val projectId: String,
    val userId: String,
    val userName: String,
    val avatarColor: String,
    val content: String,
    val createdAt: Long,
) : Serializable

/** Per-account social state, stored separately so old AppData snapshots stay compatible. */
data class AccountExtras(
    val watchHistory: List<WatchHistoryEntry> = emptyList(),
    val followedSlugs: Set<String> = emptySet(),
    val followedCreatorIds: Set<String> = emptySet(),
    val notifications: List<AppNotification> = emptyList(),
    val likedCommentIds: Set<String> = emptySet(),
) : Serializable

data class ReviewRecord(
    val projectId: String,
    val projectTitle: String = "",
    val creatorName: String = "",
    val status: String,
    val submittedAt: Long,
    val reviewedAt: Long? = null,
    val note: String? = null,
) : Serializable

data class ReportRecord(
    val id: String,
    val projectId: String,
    val projectTitle: String,
    val reporterName: String,
    val reason: String,
    val detail: String,
    val createdAt: Long,
    val status: String = REPORT_PENDING,
) : Serializable

data class AuditEntry(
    val id: String,
    val text: String,
    val createdAt: Long,
) : Serializable

/** Globally shared local operations state: reviews, reports, announcement & featured project. */
data class OpsState(
    val projectReviews: Map<String, ReviewRecord> = emptyMap(),
    val reports: List<ReportRecord> = emptyList(),
    val announcement: String = DEFAULT_ANNOUNCEMENT,
    val featuredProjectId: String = "p_fog",
    val commentLikeCounts: Map<String, Int> = emptyMap(),
    val commentReplies: List<CommentReply> = emptyList(),
    val auditLogs: List<AuditEntry> = emptyList(),
) : Serializable

const val DEFAULT_ANNOUNCEMENT = "新星漫剧计划进行中：为好故事点亮第一盏灯。"

const val REVIEW_PENDING = "pending"
const val REVIEW_APPROVED = "approved"
const val REVIEW_REJECTED = "rejected"

const val REPORT_PENDING = "待处理"
const val REPORT_RESOLVED = "已处理"
const val REPORT_DISMISSED = "已忽略"

const val NOTIF_UPDATE = "UPDATE"
const val NOTIF_SUPPORT = "SUPPORT"
const val NOTIF_SHIPPING = "SHIPPING"
const val NOTIF_SYSTEM = "SYSTEM"

fun isProjectPublished(projectId: String, reviews: Map<String, ReviewRecord>): Boolean {
    val status = reviews[projectId]?.status
    return status == null || status == REVIEW_APPROVED
}

fun reviewStatusLabel(status: String?): String? = when (status) {
    REVIEW_PENDING -> "审核中"
    REVIEW_REJECTED -> "未通过"
    else -> null
}

fun notificationTypeLabel(type: String): String = when (type) {
    NOTIF_UPDATE -> "项目更新"
    NOTIF_SUPPORT -> "支持动态"
    NOTIF_SHIPPING -> "发货提醒"
    else -> "系统通知"
}

/** Deterministic baseline likes so comments have believable counts without a server. */
fun seedCommentLikes(commentId: String): Int {
    val hash = commentId.hashCode()
    val positive = if (hash == Int.MIN_VALUE) 0 else kotlin.math.abs(hash)
    return positive % 23 + 4
}

object FeatureData {
    private const val DAY = 86_400_000L

    fun defaultExtras(now: Long = System.currentTimeMillis()): AccountExtras = AccountExtras(
        notifications = listOf(
            AppNotification(
                id = "seed_welcome",
                type = NOTIF_SYSTEM,
                title = "欢迎来到共幕",
                body = "你可以刷 AI 漫剧、支持喜欢的作者，也可以在创作者中心发起自己的众筹。",
                createdAt = now - 5 * DAY,
                read = true,
            ),
            AppNotification(
                id = "seed_update",
                type = NOTIF_UPDATE,
                title = "《雾隐长安》更新了制作进展",
                body = "先导片分镜完成，第一盏灯亮了。去片场看看最新动态。",
                createdAt = now - DAY,
                read = false,
                projectSlug = "wu-yin-chang-an",
                clipId = "watch_fog",
            ),
            AppNotification(
                id = "seed_shipping",
                type = NOTIF_SHIPPING,
                title = "《纸月亮》回报发放进度",
                body = "全季已上线，限定回报正在按档位陆续发放，感谢每一位同行者。",
                createdAt = now - 3 * DAY,
                read = false,
                projectSlug = "zhi-yue-liang",
            ),
        ),
    )

    fun defaultOps(): OpsState = OpsState()
}
