package com.gongmu.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gongmu.app.data.AppData
import com.gongmu.app.data.OpsState
import com.gongmu.app.data.OperationResult
import com.gongmu.app.data.Project
import com.gongmu.app.data.ProjectStatus
import com.gongmu.app.data.REPORT_DISMISSED
import com.gongmu.app.data.REPORT_PENDING
import com.gongmu.app.data.REPORT_RESOLVED
import com.gongmu.app.data.REVIEW_PENDING
import com.gongmu.app.data.ReportRecord
import com.gongmu.app.data.ReviewRecord
import com.gongmu.app.data.isProjectPublished
import com.gongmu.app.data.remote.RemoteAdminUser
import com.gongmu.app.data.remote.RemoteAdminUserPage
import com.gongmu.app.data.remote.RemoteModerationItem
import com.gongmu.app.ui.components.AppTextField
import com.gongmu.app.ui.components.BackTopBar
import com.gongmu.app.ui.components.ChipButton
import com.gongmu.app.ui.components.EmptyState
import com.gongmu.app.ui.components.InlineNotice
import com.gongmu.app.ui.components.OutlineButton
import com.gongmu.app.ui.components.PillTag
import com.gongmu.app.ui.components.PosterImage
import com.gongmu.app.ui.components.PrimaryButton
import com.gongmu.app.ui.components.SectionTitle
import com.gongmu.app.ui.components.toast
import com.gongmu.app.ui.theme.DisplayFont
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.ui.theme.NumericFont
import com.gongmu.app.util.formatDateTime
import com.gongmu.app.util.formatMoney
import kotlinx.coroutines.launch

@Composable
fun AdminScreen(
    data: AppData,
    ops: OpsState,
    onBack: () -> Unit,
    onReviewProject: suspend (String, Boolean) -> OperationResult<Unit>,
    onHandleReport: suspend (String, Boolean) -> OperationResult<Unit>,
    onUpdateAnnouncement: suspend (String) -> OperationResult<Unit>,
    onSetFeaturedProject: suspend (String) -> OperationResult<Unit>,
    initialTab: Int = 0,
    isRemoteMode: Boolean = false,
    onUnpublishProject: (suspend (String) -> OperationResult<Unit>)? = null,
    onRestoreProject: (suspend (String) -> OperationResult<Unit>)? = null,
    onLoadModeration: (suspend (String) -> OperationResult<List<RemoteModerationItem>>)? = null,
    onResolveModeration: (suspend (String, Boolean) -> OperationResult<RemoteModerationItem>)? = null,
    onLoadUsers: (suspend (String) -> OperationResult<RemoteAdminUserPage>)? = null,
    onSetUserStatus: (suspend (String, String) -> OperationResult<RemoteAdminUser>)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by rememberSaveable(initialTab) {
        mutableStateOf(if (isRemoteMode) initialTab.coerceIn(0, 4) else initialTab.coerceIn(0, 2))
    }
    var announcement by rememberSaveable { mutableStateOf(ops.announcement) }
    val pendingReviews = remember(ops.projectReviews) {
        ops.projectReviews.values
            .filter { it.status == REVIEW_PENDING }
            .sortedByDescending { it.submittedAt }
    }
    val openReports = ops.reports.count { it.status == REPORT_PENDING }
    val eligibleFeatured = remember(data.projects, ops.projectReviews) {
        data.projects.filter {
            it.status == ProjectStatus.CROWDFUNDING && isProjectPublished(it.id, ops.projectReviews)
        }
    }

    val moderationTabs = isRemoteMode && onLoadModeration != null && onResolveModeration != null
    val userTabs = isRemoteMode && onLoadUsers != null && onSetUserStatus != null
    var moderationItems by remember { mutableStateOf<List<RemoteModerationItem>>(emptyList()) }
    var moderationLoaded by remember { mutableStateOf(false) }
    var moderationLoading by remember { mutableStateOf(false) }
    var moderationError by remember { mutableStateOf<String?>(null) }
    var resolvingModerationId by remember { mutableStateOf<String?>(null) }
    var users by remember { mutableStateOf<List<RemoteAdminUser>>(emptyList()) }
    var usersLoaded by remember { mutableStateOf(false) }
    var usersLoading by remember { mutableStateOf(false) }
    var usersError by remember { mutableStateOf<String?>(null) }
    var userQuery by rememberSaveable { mutableStateOf("") }
    var changingUserId by remember { mutableStateOf<String?>(null) }
    var visibilityBusyId by remember { mutableStateOf<String?>(null) }

    fun loadModeration() {
        val loader = onLoadModeration ?: return
        if (moderationLoading) return
        moderationLoading = true
        moderationError = null
        scope.launch {
            when (val result = loader("pending")) {
                is OperationResult.Success -> {
                    moderationItems = result.value
                    moderationLoaded = true
                }
                is OperationResult.Failure -> moderationError = result.message
            }
            moderationLoading = false
        }
    }

    fun loadUsers() {
        val loader = onLoadUsers ?: return
        if (usersLoading) return
        usersLoading = true
        usersError = null
        scope.launch {
            when (val result = loader(userQuery.trim())) {
                is OperationResult.Success -> {
                    users = result.value.items
                    usersLoaded = true
                }
                is OperationResult.Failure -> usersError = result.message
            }
            usersLoading = false
        }
    }

    LaunchedEffect(selectedTab, isRemoteMode) {
        if (selectedTab == 3 && moderationTabs && !moderationLoaded) loadModeration()
        if (selectedTab == 4 && userTabs && !usersLoaded) loadUsers()
    }

    Scaffold(
        containerColor = GM.Paper,
        topBar = {
            BackTopBar(
                title = if (isRemoteMode) "共幕管理后台" else "本地管理后台",
                subtitle = if (isRemoteMode) "运营审核 · 服务端数据" else "运营审核 · 仅本机演示",
                onBack = onBack,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("admin_screen"),
            contentPadding = PaddingValues(bottom = 34.dp),
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(top = 16.dp),
                ) {
                    InlineNotice(
                        text = if (isRemoteMode) {
                            "当前为云端模式：审核、举报与运营配置会直接写入共幕服务端，需要管理员账号权限。"
                        } else {
                            "这是仅在本机运行的原生演示后台，没有服务端鉴权；审核、举报和运营配置只会影响这台设备上的数据。"
                        },
                        background = GM.PaperDeep,
                        contentColor = GM.Muted,
                        icon = Icons.Rounded.Info,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val tabs = buildList {
                            add("项目审核" to pendingReviews.size)
                            add("举报处理" to openReports)
                            add("运营配置" to 0)
                            if (moderationTabs) add("内容审核" to moderationItems.count { it.status == "pending" })
                            if (userTabs) add("用户管理" to 0)
                        }
                        tabs.forEachIndexed { index, (label, count) ->
                            ChipButton(
                                text = if (count > 0) "$label $count" else label,
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                modifier = Modifier.weight(1f),
                                fillWidth = true,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            when (selectedTab) {
                0 -> {
                    if (pendingReviews.isEmpty()) {
                        item {
                            EmptyState(
                                icon = Icons.Rounded.CheckCircle,
                                title = "没有待审核的项目",
                                text = "创作者在「发起新众筹」提交项目后，会先进入这里。审核通过后才会出现在首页和发现页。",
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 24.dp),
                            )
                        }
                    } else {
                        items(pendingReviews, key = { it.projectId }) { record ->
                            AdminReviewCard(
                                record = record,
                                onReview = { approve ->
                                    scope.launch {
                                        when (val result = onReviewProject(record.projectId, approve)) {
                                            is OperationResult.Success -> context.toast(
                                                if (approve) "已通过《${record.projectTitle}》的审核"
                                                else "已驳回《${record.projectTitle}》的审核",
                                            )
                                            is OperationResult.Failure -> context.toast(result.message)
                                        }
                                    }
                                },
                            )
                        }
                    }
                    val managedProjects = ops.projectReviews.values
                        .filter { it.status == "approved" || it.status == "unpublished" }
                        .sortedByDescending { it.reviewedAt ?: it.submittedAt }
                    if (isRemoteMode && managedProjects.isNotEmpty() &&
                        (onUnpublishProject != null || onRestoreProject != null)
                    ) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp)
                                    .padding(top = 24.dp),
                            ) {
                                SectionTitle(
                                    eyebrow = "VISIBILITY",
                                    title = "已上线 / 已下架项目",
                                    subtitle = "下架后项目不再公开展示；恢复只对已下架项目有效。",
                                )
                            }
                        }
                        items(managedProjects, key = { "visibility_${it.projectId}" }) { record ->
                            val busy = visibilityBusyId == record.projectId
                            AdminVisibilityCard(
                                record = record,
                                busy = busy,
                                onUnpublish = {
                                    val action = onUnpublishProject
                                    if (action != null && visibilityBusyId == null) {
                                        visibilityBusyId = record.projectId
                                        scope.launch {
                                            when (val result = action(record.projectId)) {
                                                is OperationResult.Success -> context.toast("已下架《${record.projectTitle}》")
                                                is OperationResult.Failure -> context.toast(result.message)
                                            }
                                            visibilityBusyId = null
                                        }
                                    }
                                },
                                onRestore = {
                                    val action = onRestoreProject
                                    if (action != null && visibilityBusyId == null) {
                                        visibilityBusyId = record.projectId
                                        scope.launch {
                                            when (val result = action(record.projectId)) {
                                                is OperationResult.Success -> context.toast("已恢复展示《${record.projectTitle}》")
                                                is OperationResult.Failure -> context.toast(result.message)
                                            }
                                            visibilityBusyId = null
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
                1 -> {
                    if (ops.reports.isEmpty()) {
                        item {
                            EmptyState(
                                icon = Icons.Rounded.Flag,
                                title = "还没有举报记录",
                                text = "用户在项目详情页点右上角的举报图标提交后，会出现在这里。",
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 24.dp),
                            )
                        }
                    } else {
                        items(ops.reports, key = { it.id }) { report ->
                            AdminReportCard(
                                report = report,
                                onHandle = { dismissed ->
                                    scope.launch {
                                        when (val result = onHandleReport(report.id, dismissed)) {
                                            is OperationResult.Success -> context.toast(
                                                if (dismissed) "已忽略这条举报" else "举报已标记为已处理",
                                            )
                                            is OperationResult.Failure -> context.toast(result.message)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
                2 -> {
                    item {
                        Column(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .padding(top = 12.dp),
                        ) {
                            SectionTitle(
                                eyebrow = "OPERATIONS",
                                title = "运营配置",
                                subtitle = if (isRemoteMode) {
                                    "保存后会立即写入服务端，并同步到所有用户的首页。"
                                } else {
                                    "保存后会立即更新到本机首页并持久化。"
                                },
                            )
                            Spacer(Modifier.height(14.dp))
                            AppTextField(
                                value = announcement,
                                onValueChange = { announcement = it.take(80) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_announcement_input"),
                                placeholder = "首页公告（留空则不显示）",
                                singleLine = false,
                                minLines = 2,
                                maxLines = 3,
                                supportingText = "${announcement.length}/80 · 留空会隐藏首页公告栏",
                            )
                            Spacer(Modifier.height(10.dp))
                            PrimaryButton(
                                text = "保存首页公告",
                                onClick = {
                                    scope.launch {
                                        when (val result = onUpdateAnnouncement(announcement)) {
                                            is OperationResult.Success -> context.toast("公告已保存，首页同步生效")
                                            is OperationResult.Failure -> context.toast(result.message)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_save_announcement"),
                            )
                            Spacer(Modifier.height(26.dp))
                            Text(
                                text = "首页推荐项目",
                                color = GM.Ink,
                                fontFamily = DisplayFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 23.sp,
                                lineHeight = 29.sp,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "选择一个已通过审核的众筹中项目，作为首页头图主推荐。",
                                color = GM.Muted,
                                fontSize = 11.5.sp,
                                lineHeight = 18.sp,
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                        eligibleFeatured.forEach { project ->
                            FeaturedProjectRow(
                                project = project,
                                isFeatured = ops.featuredProjectId == project.id,
                                onSelect = {
                                    scope.launch {
                                        when (val result = onSetFeaturedProject(project.id)) {
                                            is OperationResult.Success -> context.toast("已把《${project.title}》设为首页推荐")
                                            is OperationResult.Failure -> context.toast(result.message)
                                        }
                                    }
                                },
                            )
                        }
                        if (eligibleFeatured.isEmpty()) {
                            EmptyState(
                                icon = Icons.Rounded.Campaign,
                                title = "暂时没有可推荐的项目",
                                text = "只有众筹中且已通过审核的项目才能成为首页推荐。",
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .padding(top = 26.dp),
                        ) {
                            SectionTitle(
                                eyebrow = "AUDIT LOG",
                                title = "最近操作",
                            )
                            Spacer(Modifier.height(8.dp))
                            if (ops.auditLogs.isEmpty()) {
                                Text(
                                    text = "暂无操作记录。审核项目或处理举报后，这里会出现审计记录。",
                                    color = GM.Muted,
                                    fontSize = 12.sp,
                                    lineHeight = 19.sp,
                                )
                            } else {
                                ops.auditLogs.take(8).forEach { entry ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 7.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Text(
                                            text = entry.text,
                                            color = GM.Ink.copy(alpha = 0.82f),
                                            fontSize = 12.sp,
                                            lineHeight = 19.sp,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = formatDateTime(entry.createdAt),
                                            color = GM.Muted,
                                            fontSize = 10.sp,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                            InlineNotice(
                                text = if (isRemoteMode) {
                                    "云端管理后台：所有操作都通过服务端管理员接口完成并记录审计日志。"
                                } else {
                                    "本地演示后台：没有登录鉴权与管理员角色，任何登录本机的用户都可以进入；正式上线前应替换为受保护的服务端运营后台。"
                                },
                                background = GM.CoralSoft,
                                contentColor = GM.Ink,
                                icon = Icons.Rounded.Info,
                            )
                            Spacer(Modifier.height(20.dp))
                        }
                        }
                    }
                }
                3 -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .padding(top = 14.dp),
                        ) {
                            SectionTitle(
                                eyebrow = "MODERATION",
                                title = "内容审核队列",
                                subtitle = "被本地关键词审核拦截的评论/动态会进入这里。通过只记录队列结果，不会自动发布被拦截内容。",
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlineButton(
                                text = if (moderationLoading) "正在加载…" else "刷新审核队列",
                                onClick = { loadModeration() },
                                enabled = !moderationLoading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_moderation_refresh"),
                            )
                        }
                    }
                    moderationError?.let { message ->
                        item {
                            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                                InlineNotice(text = message, background = GM.CoralSoft, contentColor = GM.Ink)
                            }
                        }
                    }
                    if (moderationLoaded && moderationItems.isEmpty() && moderationError == null) {
                        item {
                            EmptyState(
                                icon = Icons.Rounded.CheckCircle,
                                title = "审核队列是空的",
                                text = "目前没有待处理的关键词命中内容。",
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 20.dp),
                            )
                        }
                    }
                    items(moderationItems, key = { "moderation_${it.id}" }) { item ->
                        AdminModerationCard(
                            item = item,
                            busy = resolvingModerationId != null,
                            onResolve = { approve ->
                                val resolver = onResolveModeration
                                if (resolver != null && resolvingModerationId == null) {
                                    resolvingModerationId = item.id
                                    scope.launch {
                                        when (val result = resolver(item.id, approve)) {
                                            is OperationResult.Success -> {
                                                moderationItems = moderationItems.filterNot { it.id == item.id }
                                                context.toast(if (approve) "已记录：通过" else "已记录：拒绝")
                                            }
                                            is OperationResult.Failure -> context.toast(result.message)
                                        }
                                        resolvingModerationId = null
                                    }
                                }
                            },
                        )
                    }
                }
                4 -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .padding(top = 14.dp),
                        ) {
                            SectionTitle(
                                eyebrow = "USERS",
                                title = "用户管理",
                                subtitle = "按昵称 / 共幕号 / 手机号搜索；停用会立即撤销该用户的全部会话，管理员账号受保护。",
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppTextField(
                                    value = userQuery,
                                    onValueChange = { userQuery = it.take(40) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("admin_users_query"),
                                    placeholder = "搜索昵称 / 共幕号 / 手机号",
                                    singleLine = true,
                                )
                                PrimaryButton(
                                    text = if (usersLoading) "查询中…" else "搜索",
                                    onClick = { loadUsers() },
                                    enabled = !usersLoading,
                                    modifier = Modifier.testTag("admin_users_search"),
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlineButton(
                                text = "刷新用户列表",
                                onClick = { loadUsers() },
                                enabled = !usersLoading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_users_refresh"),
                            )
                        }
                    }
                    usersError?.let { message ->
                        item {
                            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                                InlineNotice(text = message, background = GM.CoralSoft, contentColor = GM.Ink)
                            }
                        }
                    }
                    if (usersLoading && users.isEmpty()) {
                        item {
                            Text(
                                text = "正在加载用户…",
                                color = GM.Muted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                            )
                        }
                    }
                    if (usersLoaded && users.isEmpty() && usersError == null) {
                        item {
                            EmptyState(
                                icon = Icons.Rounded.Person,
                                title = "没有匹配的用户",
                                text = "换一个昵称、共幕号或手机号再试试。",
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 20.dp),
                            )
                        }
                    }
                    items(users, key = { "user_${it.id}" }) { user ->
                        AdminUserCard(
                            user = user,
                            busy = changingUserId != null,
                            onToggleStatus = {
                                val setter = onSetUserStatus
                                val next = if (user.status == "disabled") "active" else "disabled"
                                if (setter != null && changingUserId == null) {
                                    changingUserId = user.id
                                    scope.launch {
                                        when (val result = setter(user.id, next)) {
                                            is OperationResult.Success -> {
                                                users = users.map {
                                                    if (it.id == user.id) it.copy(status = result.value.status) else it
                                                }
                                                context.toast(
                                                    if (result.value.status == "disabled") "已停用 ${user.nickname}"
                                                    else "已启用 ${user.nickname}",
                                                )
                                            }
                                            is OperationResult.Failure -> context.toast(result.message)
                                        }
                                        changingUserId = null
                                    }
                                }
                            },
                        )
                    }
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun AdminVisibilityCard(
    record: ReviewRecord,
    busy: Boolean,
    onUnpublish: () -> Unit,
    onRestore: () -> Unit,
) {
    val unpublished = record.status == "unpublished"
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 6.dp)
            .testTag("admin_visibility_${record.projectId}"),
        shape = RoundedCornerShape(22.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = record.projectTitle.ifBlank { "未命名项目" },
                    color = GM.Ink,
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    lineHeight = 27.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                PillTag(
                    text = if (unpublished) "已下架" else "已通过",
                    background = if (unpublished) GM.PaperDeep else GM.LimeSoft,
                    contentColor = if (unpublished) GM.Muted else GM.Ink,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "创作者 ${record.creatorName.ifBlank { "共幕作者" }} · 提交于 ${formatDateTime(record.submittedAt)}",
                color = GM.Muted,
                fontSize = 11.sp,
                lineHeight = 17.sp,
            )
            if (!record.note.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "审核备注：${record.note}",
                    color = GM.Muted,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                )
            }
            Spacer(Modifier.height(10.dp))
            if (unpublished) {
                PrimaryButton(
                    text = if (busy) "正在恢复…" else "恢复展示",
                    onClick = onRestore,
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_restore_${record.projectId}"),
                )
            } else {
                OutlineButton(
                    text = if (busy) "正在下架…" else "下架项目",
                    onClick = onUnpublish,
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_unpublish_${record.projectId}"),
                )
            }
        }
    }
}

@Composable
private fun AdminModerationCard(
    item: RemoteModerationItem,
    busy: Boolean,
    onResolve: (Boolean) -> Unit,
) {
    val typeLabel = when (item.contentType) {
        "comment" -> "评论"
        "reply" -> "回复"
        "project_update" -> "项目动态"
        "shipping_notice" -> "发货提醒"
        else -> item.contentType
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 6.dp)
            .testTag("admin_moderation_${item.id}"),
        shape = RoundedCornerShape(22.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "命中内容 · $typeLabel",
                    color = GM.Ink,
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    modifier = Modifier.weight(1f),
                )
                PillTag(text = "待处理", background = GM.CoralSoft, contentColor = GM.CoralDark)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = item.content,
                color = GM.Ink.copy(alpha = 0.86f),
                fontSize = 12.5.sp,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "命中词：${item.matchedTerm.orEmpty().ifBlank { "—" }} · ${formatDateTime(item.createdAt)}",
                color = GM.Muted,
                fontSize = 10.5.sp,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlineButton(
                    text = "拒绝",
                    onClick = { onResolve(false) },
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_moderation_reject_${item.id}"),
                )
                PrimaryButton(
                    text = "通过并记录",
                    onClick = { onResolve(true) },
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_moderation_approve_${item.id}"),
                )
            }
        }
    }
}

@Composable
private fun AdminUserCard(
    user: RemoteAdminUser,
    busy: Boolean,
    onToggleStatus: () -> Unit,
) {
    val isAdmin = user.role == "admin"
    val deleted = user.status == "deleted"
    val disabled = user.status == "disabled"
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 6.dp)
            .testTag("admin_user_${user.id}"),
        shape = RoundedCornerShape(22.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = user.nickname,
                    color = GM.Ink,
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(6.dp))
                PillTag(
                    text = if (isAdmin) "管理员" else "普通用户",
                    background = if (isAdmin) GM.LimeSoft else GM.PaperDeep,
                    contentColor = GM.Ink,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = listOfNotNull(
                    user.handle?.takeIf { it.isNotBlank() },
                    user.phone?.takeIf { it.isNotBlank() }?.let { "手机 $it" },
                ).joinToString(" · ").ifBlank { "未绑定手机号或共幕号" },
                color = GM.Muted,
                fontSize = 11.sp,
                lineHeight = 17.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "状态 ${when {
                    deleted -> "已注销"
                    disabled -> "已停用"
                    else -> "启用"
                }} · 活跃会话 ${user.activeSessionCount} · 注册于 ${formatDateTime(user.createdAt)}",
                color = GM.Muted,
                fontSize = 11.sp,
                lineHeight = 17.sp,
            )
            if (!isAdmin && !deleted) {
                Spacer(Modifier.height(10.dp))
                if (disabled) {
                    PrimaryButton(
                        text = if (busy) "正在处理…" else "重新启用",
                        onClick = onToggleStatus,
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_user_toggle_${user.id}"),
                    )
                } else {
                    OutlineButton(
                        text = if (busy) "正在处理…" else "停用账号",
                        onClick = onToggleStatus,
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_user_toggle_${user.id}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminReviewCard(
    record: ReviewRecord,
    onReview: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 6.dp)
            .testTag("admin_review_${record.projectId}"),
        shape = RoundedCornerShape(22.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.projectTitle.ifBlank { "未命名项目" },
                        color = GM.Ink,
                        fontFamily = DisplayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "创作者 ${record.creatorName.ifBlank { "共幕作者" }} · 提交于 ${formatDateTime(record.submittedAt)}",
                        color = GM.Muted,
                        fontSize = 11.sp,
                        lineHeight = 17.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                PillTag("审核中", background = GM.CoralSoft, contentColor = GM.CoralDark)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlineButton(
                    text = "驳回",
                    onClick = { onReview(false) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_review_reject_${record.projectId}"),
                )
                PrimaryButton(
                    text = "通过并上线",
                    onClick = { onReview(true) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_review_approve_${record.projectId}"),
                )
            }
        }
    }
}

@Composable
private fun AdminReportCard(
    report: ReportRecord,
    onHandle: (Boolean) -> Unit,
) {
    val pending = report.status == REPORT_PENDING
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 6.dp)
            .testTag("admin_report_${report.id}"),
        shape = RoundedCornerShape(22.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "《${report.projectTitle}》",
                    color = GM.Ink,
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                PillTag(
                    text = report.status,
                    background = when (report.status) {
                        REPORT_PENDING -> GM.CoralSoft
                        REPORT_RESOLVED -> GM.LimeSoft
                        else -> GM.PaperDeep
                    },
                    contentColor = when (report.status) {
                        REPORT_PENDING -> GM.CoralDark
                        REPORT_RESOLVED -> GM.Ink
                        else -> GM.Muted
                    },
                )
            }
            Spacer(Modifier.height(7.dp))
            Text(
                text = "举报原因：${report.reason}",
                color = GM.CoralDark,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
            )
            if (report.detail.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = report.detail,
                    color = GM.Ink.copy(alpha = 0.82f),
                    fontSize = 12.5.sp,
                    lineHeight = 20.sp,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "举报人 ${report.reporterName} · ${formatDateTime(report.createdAt)}",
                color = GM.Muted,
                fontSize = 10.5.sp,
            )
            if (pending) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlineButton(
                        text = "忽略",
                        onClick = { onHandle(true) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_report_dismiss_${report.id}"),
                    )
                    PrimaryButton(
                        text = "标记已处理",
                        onClick = { onHandle(false) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_report_resolve_${report.id}"),
                    )
                }
            } else {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = if (report.status == REPORT_DISMISSED) "已忽略，不采取进一步操作。" else "已处理。",
                    color = GM.Muted,
                    fontSize = 11.sp,
                )
            }
        }
    }
}

@Composable
private fun FeaturedProjectRow(
    project: Project,
    isFeatured: Boolean,
    onSelect: () -> Unit,
) {
    Surface(
        onClick = onSelect,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 5.dp)
            .testTag("admin_feature_${project.id}"),
        shape = RoundedCornerShape(18.dp),
        color = if (isFeatured) GM.Ink else GM.Card,
        contentColor = if (isFeatured) GM.Paper else GM.Ink,
        border = if (isFeatured) null else BorderStroke(1.dp, GM.Line),
    ) {
        Row(
            modifier = Modifier.padding(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PosterImage(
                cover = project.cover,
                modifier = Modifier.width(46.dp).height(58.dp),
                cornerRadius = 11.dp,
            )
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.title,
                    color = if (isFeatured) GM.Paper else GM.Ink,
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    lineHeight = 25.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${project.genre} · 已筹 ${formatMoney(project.raised)}",
                    color = if (isFeatured) GM.MutedOnDark else GM.Muted,
                    fontSize = 10.5.sp,
                )
            }
            if (isFeatured) {
                PillTag("当前推荐", background = GM.Lime, contentColor = GM.Ink)
            } else {
                Text(
                    text = "设为推荐 →",
                    color = GM.CoralDark,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
