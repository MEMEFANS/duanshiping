package com.gongmu.app.data.remote

import com.gongmu.app.data.AccountExtras
import com.gongmu.app.data.AppData
import com.gongmu.app.data.AppNotification
import com.gongmu.app.data.AuditEntry
import com.gongmu.app.data.CommentReply
import com.gongmu.app.data.Creator
import com.gongmu.app.data.OpsState
import com.gongmu.app.data.Project
import com.gongmu.app.data.ProjectComment
import com.gongmu.app.data.PublicBacker
import com.gongmu.app.data.ReportRecord
import com.gongmu.app.data.ReviewRecord
import com.gongmu.app.data.SupportOrder
import com.gongmu.app.data.WatchHistoryEntry

/**
 * Pulls a complete, authenticated snapshot from the REST API. The hydrator is
 * stateless and has no Android dependencies; [MainViewModel] decides when to
 * swap the snapshot into its StateFlows (and when a cached snapshot survives a
 * failed refresh).
 */
class RemoteHydrator(private val gateway: RemoteGateway) {

    data class Hydration(
        val data: AppData,
        val extras: AccountExtras,
        val ops: OpsState,
        val warning: String?,
    )

    private class Warnings {
        val messages = mutableListOf<String>()
        fun add(message: String) {
            if (message.isNotBlank() && message !in messages) messages.add(message)
        }
        fun firstOrNull(): String? = messages.firstOrNull()
    }

    suspend fun load(token: String, user: RemoteUser): RemoteResult<Hydration> {
        val warnings = Warnings()

        // --- Public operations + public project catalogue -------------------
        var announcement = ""
        var featuredProjectId: String? = null
        var featuredProject: RemoteProject? = null
        when (val result = gateway.publicOps()) {
            is RemoteResult.Success -> {
                announcement = result.data.announcement
                featuredProjectId = result.data.featuredProjectId
                featuredProject = result.data.featuredProject
            }
            is RemoteResult.Failure -> warnings.add(result.message)
        }

        val summaries = LinkedHashMap<String, RemoteProject>()
        val publicPage = fetchProjectPages { page -> gateway.publicProjects(page, PAGE_SIZE) }
        if (publicPage.failed) {
            // Without the public catalogue there is nothing meaningful to show;
            // keep the last-known snapshot instead of replacing it with a
            // half-empty state.
            return RemoteResult.Failure(publicPage.error ?: "加载项目失败，请稍后重试")
        }
        publicPage.items.forEach { summaries[it.id] = it }

        val minePage = fetchProjectPages { page -> gateway.myProjects(token, page, PAGE_SIZE) }
        minePage.items.forEach { summaries[it.id] = it }
        if (minePage.failed) warnings.add(minePage.error.orEmpty())

        // --- Admin queues (only for role=admin) ----------------------------
        val isAdmin = user.role == "admin"
        var adminReports: List<ReportRecord> = emptyList()
        var auditLogs: List<AuditEntry> = emptyList()
        if (isAdmin) {
            val adminPage = fetchProjectPages { page -> gateway.adminProjects(token, page, PAGE_SIZE) }
            adminPage.items.forEach { summaries[it.id] = it }
            when (val result = gateway.adminReports(token)) {
                is RemoteResult.Success -> adminReports = result.data.map { it.toReportRecord() }
                is RemoteResult.Failure -> warnings.add(result.message)
            }
            when (val result = gateway.adminAuditLogs(token)) {
                is RemoteResult.Success -> auditLogs = result.data.map { it.toAuditEntry() }
                is RemoteResult.Failure -> warnings.add(result.message)
            }
        }

        // A featured project must be present in the catalogue even if it was
        // not returned by the first page (e.g. a very large catalogue).
        featuredProject?.let { featured ->
            if (featured.id !in summaries) summaries[featured.id] = featured
        }

        // --- Details, comments, analytics ---------------------------------
        val projects = ArrayList<Project>()
        val commentLikeCounts = HashMap<String, Int>()
        val likedCommentIds = HashSet<String>()
        val commentReplies = ArrayList<CommentReply>()
        val creators = LinkedHashMap<String, Creator>()

        summaries.values.forEach { summary ->
            val detail = when (val result = gateway.project(token, summary.slug)) {
                is RemoteResult.Success -> result.data
                is RemoteResult.Failure -> {
                    warnings.add(result.message)
                    summary
                }
            }

            val comments: List<RemoteComment> = when (val result = gateway.comments(token, detail.slug)) {
                is RemoteResult.Success -> result.data
                is RemoteResult.Failure -> {
                    warnings.add(result.message)
                    emptyList()
                }
            }
            val appComments: List<ProjectComment> = comments.map { it.toProjectComment() }
            comments.forEach { comment ->
                commentLikeCounts[comment.id] = comment.likeCount
                if (comment.likedByMe) likedCommentIds.add(comment.id)
                comment.replies.forEach { reply ->
                    val mapped = reply.toCommentReply()
                    commentReplies.add(if (mapped.projectId.isBlank()) mapped.copy(projectId = detail.id) else mapped)
                }
            }

            val backers: List<PublicBacker> = if (detail.creatorId == user.id) {
                when (val result = gateway.analytics(token, detail.id)) {
                    is RemoteResult.Success -> result.data.supporters.mapIndexed { index, supporter ->
                        supporter.toPublicBacker(index)
                    }
                    is RemoteResult.Failure -> {
                        warnings.add(result.message)
                        emptyList()
                    }
                }
            } else {
                emptyList()
            }

            projects.add(detail.toAppProject(comments = appComments, backers = backers))
            detail.creator?.let { brief ->
                creators[brief.id] = brief.toCreator(completedCount = creators[brief.id]?.completedCount ?: 0)
            }
        }

        // --- My collections / social state --------------------------------
        val favoriteIds = mutableListOf<String>()
        when (val result = gateway.favorites(token)) {
            is RemoteResult.Success -> favoriteIds.addAll(result.data.map { it.id })
            is RemoteResult.Failure -> warnings.add(result.message)
        }

        val followedCreatorIds = LinkedHashSet<String>()
        when (val result = gateway.followingCreators(token)) {
            is RemoteResult.Success -> result.data.forEach { brief ->
                followedCreatorIds.add(brief.id)
                if (brief.id !in creators) creators[brief.id] = brief.toCreator()
            }
            is RemoteResult.Failure -> warnings.add(result.message)
        }

        val followedSlugs = LinkedHashSet<String>()
        when (val result = gateway.followingSeries(token)) {
            is RemoteResult.Success -> result.data.forEach { followedSlugs.add(it.slug) }
            is RemoteResult.Failure -> warnings.add(result.message)
        }

        val orders = ArrayList<SupportOrder>()
        var orderPage = 1
        while (orderPage <= MAX_PAGES) {
            when (val result = gateway.myOrders(token, orderPage, PAGE_SIZE)) {
                is RemoteResult.Success -> {
                    orders.addAll(result.data.items.map { it.toSupportOrder() })
                    if (result.data.items.size < PAGE_SIZE) break
                    if (result.data.total in 1..(orderPage * PAGE_SIZE)) break
                    orderPage++
                }
                is RemoteResult.Failure -> {
                    warnings.add(result.message)
                    break
                }
            }
        }

        val watchHistory: List<WatchHistoryEntry> = when (val result = gateway.watchHistory(token)) {
            is RemoteResult.Success -> result.data
                .filter { it.clipKey.isNotBlank() }
                .map { it.toWatchHistoryEntry() }
            is RemoteResult.Failure -> {
                warnings.add(result.message)
                emptyList()
            }
        }

        val slugByProjectId = summaries.values.associate { it.id to it.slug }
        val notifications: List<AppNotification> = when (val result = gateway.notifications(token)) {
            is RemoteResult.Success -> result.data.items.map { it.toAppNotification(slugByProjectId) }
            is RemoteResult.Failure -> {
                warnings.add(result.message)
                emptyList()
            }
        }

        // --- Creator profile pages (studio/specialty/followers) -----------
        val ownProfile = user.toUserProfile()
        if (user.id !in creators) {
            creators[user.id] = Creator(
                id = user.id,
                name = ownProfile.name,
                handle = ownProfile.handle,
                studio = "",
                bio = ownProfile.bio,
                avatarColor = ownProfile.avatarColor,
                verified = false,
                followers = 0,
                completedCount = 0,
                specialty = "",
            )
        }
        creators.keys.toList().take(MAX_CREATOR_PAGES).forEach { creatorId ->
            when (val result = gateway.creator(token, creatorId)) {
                is RemoteResult.Success -> {
                    val page = result.data
                    creators[creatorId] = page.toCreator()
                    if (page.isFollowing) followedCreatorIds.add(creatorId)
                }
                is RemoteResult.Failure -> Unit
            }
        }

        // --- Review records (pending / rejected / unpublished visibility) --
        val reviewRecords = LinkedHashMap<String, ReviewRecord>()
        summaries.values.forEach { summary ->
            val status = summary.reviewStatus
            val include = isAdmin || status != "approved"
            if (include) {
                reviewRecords[summary.id] = ReviewRecord(
                    projectId = summary.id,
                    projectTitle = summary.title,
                    creatorName = summary.creator?.nickname ?: summary.creatorId,
                    status = status,
                    submittedAt = summary.createdAt,
                    reviewedAt = summary.updatedAt.takeIf { it > 0L },
                    note = summary.reviewNote,
                )
            }
        }
        if (isAdmin) {
            // Keep previously known titles for reports merged from the server.
            adminReports.forEach { report ->
                if (reviewRecords[report.projectId] == null) {
                    val title = report.projectTitle.ifBlank { "共幕项目" }
                    val existing = summaries[report.projectId]
                    if (existing != null) {
                        reviewRecords[existing.id] = ReviewRecord(
                            projectId = existing.id,
                            projectTitle = existing.title,
                            creatorName = existing.creator?.nickname ?: existing.creatorId,
                            status = existing.reviewStatus,
                            submittedAt = existing.createdAt,
                            reviewedAt = existing.updatedAt.takeIf { it > 0L },
                            note = existing.reviewNote,
                        )
                    } else {
                        reviewRecords[report.projectId] = ReviewRecord(
                            projectId = report.projectId,
                            projectTitle = title,
                            creatorName = "",
                            status = "approved",
                            submittedAt = report.createdAt,
                        )
                    }
                }
            }
        }

        val data = AppData(
            user = ownProfile,
            creators = creators.values.toList(),
            projects = projects,
            orders = orders.distinctBy { it.id },
            favorites = favoriteIds.distinct(),
        )
        val extras = AccountExtras(
            watchHistory = watchHistory.take(24),
            followedSlugs = followedSlugs,
            followedCreatorIds = followedCreatorIds,
            notifications = notifications.take(60),
            likedCommentIds = likedCommentIds,
        )
        val ops = OpsState(
            projectReviews = reviewRecords,
            reports = adminReports,
            announcement = announcement,
            featuredProjectId = featuredProjectId.orEmpty(),
            commentLikeCounts = commentLikeCounts,
            commentReplies = commentReplies.take(200),
            auditLogs = auditLogs,
        )
        return RemoteResult.Success(Hydration(data = data, extras = extras, ops = ops, warning = warnings.firstOrNull()))
    }

    private class PageResult(
        val items: List<RemoteProject>,
        val failed: Boolean = false,
        val error: String? = null,
    )

    private suspend fun fetchProjectPages(
        fetch: suspend (Int) -> RemoteResult<RemoteProjectPage>,
    ): PageResult {
        val collected = ArrayList<RemoteProject>()
        var page = 1
        while (page <= MAX_PAGES) {
            when (val result = fetch(page)) {
                is RemoteResult.Success -> {
                    collected.addAll(result.data.items)
                    if (result.data.items.size < PAGE_SIZE) break
                    if (result.data.total in 1..(page * PAGE_SIZE)) break
                    page++
                }
                is RemoteResult.Failure -> return PageResult(collected, failed = true, error = result.message)
            }
        }
        return PageResult(collected)
    }

    private companion object {
        const val PAGE_SIZE = 50
        const val MAX_PAGES = 20
        const val MAX_CREATOR_PAGES = 40
    }
}
