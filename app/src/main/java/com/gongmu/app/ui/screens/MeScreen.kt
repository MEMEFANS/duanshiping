package com.gongmu.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gongmu.app.data.AppData
import com.gongmu.app.data.AVATAR_COLORS
import com.gongmu.app.data.AccountExtras
import com.gongmu.app.data.OpsState
import com.gongmu.app.data.REPORT_PENDING
import com.gongmu.app.data.REVIEW_PENDING
import com.gongmu.app.data.ReviewRecord
import com.gongmu.app.data.WatchCatalog
import com.gongmu.app.data.reviewStatusLabel
import com.gongmu.app.BuildConfig
import com.gongmu.app.data.OperationResult
import com.gongmu.app.data.Project
import com.gongmu.app.data.ProjectStatus
import com.gongmu.app.data.SupportOrder
import com.gongmu.app.data.UserProfile
import com.gongmu.app.data.remote.RemoteDeletionRequest
import com.gongmu.app.data.remote.RemoteSessionInfo
import com.gongmu.app.ui.components.AppBottomBar
import com.gongmu.app.ui.components.AppTextField
import com.gongmu.app.ui.components.AppTopBar
import com.gongmu.app.ui.components.Avatar
import com.gongmu.app.ui.components.ChipButton
import com.gongmu.app.ui.components.EmptyState
import com.gongmu.app.ui.components.InlineNotice
import com.gongmu.app.ui.components.LinearProgress
import com.gongmu.app.ui.components.OutlineButton
import com.gongmu.app.ui.components.PillTag
import com.gongmu.app.ui.components.PosterImage
import com.gongmu.app.ui.components.PrimaryButton
import com.gongmu.app.ui.components.ProjectCard
import com.gongmu.app.ui.components.StatusBadge
import com.gongmu.app.ui.components.toast
import com.gongmu.app.ui.theme.DisplayFont
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.ui.theme.NumericFont
import com.gongmu.app.ui.theme.parseHexColor
import com.gongmu.app.util.formatCompactMoney
import com.gongmu.app.util.formatCount
import com.gongmu.app.util.formatDateCn
import com.gongmu.app.util.formatDateTime
import com.gongmu.app.util.formatMoney
import com.gongmu.app.util.percentLabel
import com.gongmu.app.util.percentValue
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun MeScreen(
    data: AppData,
    initialTab: String,
    onSelectTab: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenProject: (String) -> Unit,
    onOpenManage: (String) -> Unit,
    onOpenCreate: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onUpdateProfile: suspend (String, String, String) -> OperationResult<Unit>,
    onResetData: () -> Unit,
    onLogout: () -> Unit = {},
    extras: AccountExtras = AccountExtras(),
    ops: OpsState = OpsState(),
    reviewStates: Map<String, ReviewRecord> = emptyMap(),
    onOpenWatch: (String, Long) -> Unit = { _, _ -> },
    onOpenAdmin: () -> Unit = {},
    unreadNotifications: Int = 0,
    onOpenNotifications: () -> Unit = {},
    isDemoAccount: Boolean = true,
    onUpdateProfileWithAvatar: (suspend (String, String, String, String) -> OperationResult<Unit>)? = null,
    onExportAccountData: (suspend () -> OperationResult<String>)? = null,
    onLoadSessions: (suspend () -> OperationResult<List<RemoteSessionInfo>>)? = null,
    onRevokeSession: (suspend (String) -> OperationResult<Unit>)? = null,
    onRequestDeletion: (suspend () -> OperationResult<RemoteDeletionRequest>)? = null,
    onConfirmDeletion: (suspend (String) -> OperationResult<Unit>)? = null,
    onRefreshRemote: (suspend () -> OperationResult<Unit>)? = null,
) {
    val context = LocalContext.current
    val startTab = when (initialTab) {
        "favorites" -> 1
        "history" -> 2
        "creations" -> 3
        else -> 0
    }
    var selectedTab by rememberSaveable(initialTab) { mutableIntStateOf(startTab) }
    var showEdit by rememberSaveable { mutableStateOf(false) }
    var showReset by rememberSaveable { mutableStateOf(false) }
    var showLogout by rememberSaveable { mutableStateOf(false) }
    var showAccountSettings by rememberSaveable { mutableStateOf(false) }
    val creatorById = remember(data.creators) { data.creators.associateBy { it.id } }
    val favorites = remember(data.projects, data.favorites) {
        data.projects.filter { it.id in data.favorites }
    }
    val ownProjects = remember(data.projects, data.user.id) {
        data.projects.filter { it.creatorId == data.user.id }
    }
    val totalSupported = data.orders.sumOf { it.amount }
    val pendingReviewCount = ops.projectReviews.values.count { it.status == REVIEW_PENDING }
    val openReportCount = ops.reports.count { it.status == REPORT_PENDING }

    Scaffold(
        containerColor = GM.Paper,
        topBar = {
            AppTopBar(
                user = data.user,
                onSearch = onSearch,
                onProfile = { selectedTab = 0 },
                unreadNotifications = unreadNotifications,
                onOpenNotifications = onOpenNotifications,
            )
        },
        bottomBar = {
            AppBottomBar(
                selectedRoute = "me",
                onSelect = onSelectTab,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 34.dp),
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(top = 18.dp),
                ) {
                    ProfileHeader(
                        user = data.user,
                        onEdit = { showEdit = true },
                        isDemoAccount = isDemoAccount,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        ProfileStatCard(
                            value = "${data.orders.size}",
                            label = "已支持项目",
                            modifier = Modifier.weight(1f),
                        )
                        ProfileStatCard(
                            value = formatCompactMoney(totalSupported),
                            label = "累计支持",
                            modifier = Modifier.weight(1f),
                        )
                        ProfileStatCard(
                            value = "${data.favorites.size}",
                            label = "我的收藏",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("我的支持", "我的收藏", "观看记录", "我的创作").forEachIndexed { index, label ->
                            ChipButton(
                                text = label,
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                modifier = Modifier.weight(1f).testTag(
                                    when (index) {
                                        0 -> "me_tab_orders"
                                        1 -> "me_tab_favorites"
                                        2 -> "me_tab_history"
                                        else -> "me_tab_creations"
                                    },
                                ),
                                fillWidth = true,
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
            when (selectedTab) {
                0 -> {
                    if (data.orders.isEmpty()) {
                        item {
                            EmptyState(
                                icon = Icons.Rounded.FavoriteBorder,
                                title = "还没有支持过项目",
                                text = "去发现一个让你心动的故事，成为它的第一批同行者。\n支持记录、留言和预计交付时间都会出现在这里。",
                                actionLabel = "去发现好故事",
                                onAction = { onSelectTab("discover") },
                            )
                        }
                    } else {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "支持记录",
                                        color = GM.Ink,
                                        fontFamily = DisplayFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 22.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "共 ${data.orders.size} 笔 · ${formatMoney(totalSupported)}",
                                        color = GM.Muted,
                                        fontSize = 11.sp,
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                data.orders.forEachIndexed { index, order ->
                                    val project = data.projects.firstOrNull { it.id == order.projectId }
                                    OrderCard(
                                        order = order,
                                        onClick = {
                                            project?.let { onOpenProject(it.slug) }
                                        },
                                    )
                                    if (index != data.orders.lastIndex) Spacer(Modifier.height(12.dp))
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (favorites.isEmpty()) {
                        item {
                            EmptyState(
                                icon = Icons.Rounded.FavoriteBorder,
                                title = "还没有收藏",
                                text = "看到喜欢的项目，点一下右上角的心，它会出现在这里。",
                                actionLabel = "去发现好故事",
                                onAction = { onSelectTab("discover") },
                            )
                        }
                    } else {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "我的心愿单",
                                        color = GM.Ink,
                                        fontFamily = DisplayFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 22.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "${favorites.size} 个故事",
                                        color = GM.Muted,
                                        fontSize = 11.sp,
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                favorites.chunked(2).forEachIndexed { index, rowProjects ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        rowProjects.forEach { project ->
                                            ProjectCard(
                                                project = project,
                                                creatorName = creatorById[project.creatorId]?.name ?: "共幕作者",
                                                isFavorite = true,
                                                onFavorite = { onToggleFavorite(project.id) },
                                                onOpen = { onOpenProject(project.slug) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (rowProjects.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                    if (index != favorites.chunked(2).lastIndex) Spacer(Modifier.height(14.dp))
                                }
                            }
                        }
                    }
                }
                2 -> {
                    item {
                        WatchHistorySection(
                            data = data,
                            extras = extras,
                            onOpenWatch = onOpenWatch,
                            onOpenProject = onOpenProject,
                            onSelectTab = onSelectTab,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                        )
                    }
                }
                else -> {
                    if (ownProjects.isEmpty()) {
                        item {
                            EmptyState(
                                icon = Icons.Rounded.AutoStories,
                                title = "你还没有发起项目",
                                text = "把那个还没被拍出来的故事，交给共幕。\n从故事设定到众筹发布，我们陪你走完每一步。",
                                actionLabel = "发起新众筹",
                                onAction = onOpenCreate,
                            )
                        }
                    } else {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "我的创作",
                                        color = GM.Ink,
                                        fontFamily = DisplayFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 22.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Surface(
                                        onClick = onOpenCreate,
                                        shape = RoundedCornerShape(100),
                                        color = GM.Ink,
                                        contentColor = GM.Paper,
                                    ) {
                                        Text(
                                            text = "+ 发起新众筹",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                ownProjects.forEachIndexed { index, project ->
                                    MyCreationCard(
                                        project = project,
                                        reviewStatus = reviewStates[project.id]?.status,
                                        onOpenManage = { onOpenManage(project.slug) },
                                    )
                                    if (index != ownProjects.lastIndex) Spacer(Modifier.height(11.dp))
                                }
                            }
                        }
                    }
                }
            }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(top = 28.dp),
                ) {
                    HorizontalDivider(color = GM.Line.copy(alpha = 0.8f))
                    Spacer(Modifier.height(16.dp))
                    if (isDemoAccount) {
                        Surface(
                            onClick = { showReset = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = GM.Card,
                            contentColor = GM.Ink,
                            border = BorderStroke(1.dp, GM.Line),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(GM.PaperDeep),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        tint = GM.Muted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "重置演示数据",
                                        color = GM.Ink,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "清除本机记录，恢复到初始示例项目与资料",
                                        color = GM.Muted,
                                        fontSize = 11.sp,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = GM.Muted,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    if (!isDemoAccount && onExportAccountData != null && onLoadSessions != null) {
                        Surface(
                            onClick = { showAccountSettings = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("me_account_settings_button"),
                            shape = RoundedCornerShape(18.dp),
                            color = GM.Card,
                            contentColor = GM.Ink,
                            border = BorderStroke(1.dp, GM.Line),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(GM.LimeSoft),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = GM.Ink,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "账号与数据",
                                        color = GM.Ink,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "导出数据 · 登录设备 · 注销账号",
                                        color = GM.Muted,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = GM.Muted,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    Surface(
                        onClick = onOpenAdmin,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("me_admin_button"),
                        shape = RoundedCornerShape(18.dp),
                        color = GM.Card,
                        contentColor = GM.Ink,
                        border = BorderStroke(1.dp, GM.Line),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(GM.LimeSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = GM.Ink,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (isDemoAccount) "本地管理后台" else "共幕管理后台",
                                        color = GM.Ink,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    if (pendingReviewCount + openReportCount > 0) {
                                        Spacer(Modifier.width(6.dp))
                                        PillTag(
                                            text = "${pendingReviewCount + openReportCount} 项待办",
                                            background = GM.CoralSoft,
                                            contentColor = GM.CoralDark,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (isDemoAccount) {
                                        "项目审核 · 举报处理 · 运营配置（仅本机演示）"
                                    } else {
                                        "项目审核 · 举报处理 · 内容审核 · 用户管理"
                                    },
                                    color = GM.Muted,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = GM.Muted,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        onClick = { showLogout = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("me_logout_button"),
                        shape = RoundedCornerShape(18.dp),
                        color = GM.Card,
                        contentColor = GM.Ink,
                        border = BorderStroke(1.dp, GM.Line),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(GM.CoralSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Logout,
                                    contentDescription = null,
                                    tint = GM.CoralDark,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "退出当前账号",
                                    color = GM.Ink,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (isDemoAccount) {
                                        "本机账号数据会保留，下次可用手机号验证码重新登录"
                                    } else {
                                        "退出后会清除本机缓存的账号数据与导出文件，再次登录将从云端恢复"
                                    },
                                    color = GM.Muted,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = GM.Muted,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "共幕",
                            color = GM.Ink,
                            fontFamily = DisplayFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = if (isDemoAccount) {
                                "GONG MU · 本地原生演示版 ${BuildConfig.VERSION_NAME}"
                            } else {
                                "GONG MU · 云端同步版 ${BuildConfig.VERSION_NAME}"
                            },
                            color = GM.Muted,
                            fontFamily = NumericFont,
                            fontSize = 12.sp,
                            letterSpacing = 1.sp,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (isDemoAccount) {
                            "所有内容、金额与支持均为演示数据，保存在这台设备上，不会上传到任何服务器，也不涉及真实支付。"
                        } else {
                            "账号、项目与互动数据来自共幕云端服务；网络不可用时显示上次同步的缓存。"
                        },
                        color = GM.Muted,
                        fontSize = 10.5.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
        }
    }

    if (showEdit) {
        EditProfileDialog(
            user = data.user,
            onDismiss = { showEdit = false },
            onSave = { name, handle, bio ->
                val result = onUpdateProfile(name, handle, bio)
                if (result is OperationResult.Success) {
                    showEdit = false
                    context.toast("个人资料已更新")
                }
                result
            },
            onSaveWithAvatar = if (isDemoAccount) {
                null
            } else {
                onUpdateProfileWithAvatar?.let { saveWithAvatar ->
                    { name, handle, bio, color ->
                        val result = saveWithAvatar(name, handle, bio, color)
                        if (result is OperationResult.Success) {
                            showEdit = false
                            context.toast("个人资料已更新")
                        }
                        result
                    }
                }
            },
        )
    }

    if (showReset) {
        AlertDialog(
            onDismissRequest = { showReset = false },
            containerColor = GM.Card,
            titleContentColor = GM.Ink,
            textContentColor = GM.Muted,
            title = { Text(text = "重置演示数据？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "这会清除你在本机创建的项目、支持记录、留言、收藏与个人资料修改，并恢复到初始示例。该操作不可撤销。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReset = false
                        selectedTab = 0
                        onResetData()
                        context.toast("已恢复初始演示数据")
                    },
                ) {
                    Text(text = "确认重置", color = GM.Danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReset = false }) {
                    Text(text = "取消", color = GM.Ink)
                }
            },
        )
    }

    if (showLogout) {
        AlertDialog(
            onDismissRequest = { showLogout = false },
            containerColor = GM.Card,
            titleContentColor = GM.Ink,
            textContentColor = GM.Muted,
            title = { Text(text = "退出登录？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = if (isDemoAccount) {
                        "退出后，你的账号数据、订单、收藏与作品仍会保存在本机，下次可以用手机号验证码重新登录。"
                    } else {
                        "退出后将撤销当前登录会话；再次登录会从云端恢复你的账号数据。"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogout = false
                        onLogout()
                        context.toast("已退出登录")
                    },
                    modifier = Modifier.testTag("confirm_logout_button"),
                ) {
                    Text(text = "退出登录", color = GM.Danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogout = false }) {
                    Text(text = "取消", color = GM.Ink)
                }
            },
        )
    }

    val exportAccount = onExportAccountData
    val loadSessions = onLoadSessions
    val revokeSession = onRevokeSession
    val requestDeletion = onRequestDeletion
    val confirmDeletion = onConfirmDeletion
    if (showAccountSettings && exportAccount != null && loadSessions != null &&
        revokeSession != null && requestDeletion != null && confirmDeletion != null
    ) {
        AccountSettingsDialog(
            onDismiss = { showAccountSettings = false },
            onExportData = exportAccount,
            onLoadSessions = loadSessions,
            onRevokeSession = revokeSession,
            onRequestDeletion = requestDeletion,
            onConfirmDeletion = confirmDeletion,
            onRefresh = onRefreshRemote,
        )
    }
}

@Composable
private fun ProfileHeader(
    user: UserProfile,
    onEdit: () -> Unit,
    isDemoAccount: Boolean = true,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = GM.Ink,
        contentColor = GM.Paper,
    ) {
        Box {
            Canvas(Modifier.matchParentSize()) {
                drawCircle(
                    color = GM.Coral.copy(alpha = 0.2f),
                    radius = 150.dp.toPx(),
                    center = Offset(size.width * 0.96f, 8.dp.toPx()),
                )
                drawCircle(
                    color = GM.Lime.copy(alpha = 0.1f),
                    radius = 95.dp.toPx(),
                    center = Offset(size.width * 0.05f, size.height * 1.05f),
                )
            }
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(
                        name = user.name,
                        colorHex = user.avatarColor,
                        size = 68.dp,
                        ring = true,
                    )
                    Spacer(Modifier.width(13.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user.name,
                            color = GM.Paper,
                            fontFamily = DisplayFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 29.sp,
                            lineHeight = 34.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = user.handle,
                                color = GM.MutedOnDark,
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                            Spacer(Modifier.width(7.dp))
                            PillTag(
                                text = if (isDemoAccount) "演示账号" else "云端账号",
                                background = Color.White.copy(alpha = 0.1f),
                                contentColor = GM.MutedOnDark,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        onClick = onEdit,
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.12f),
                        contentColor = GM.Paper,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "编辑个人资料",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = user.bio.ifBlank { "这个人还没有写下简介，但应该有一个不错的故事。" },
                    color = GM.Paper.copy(alpha = 0.8f),
                    fontSize = 13.sp,
                    lineHeight = 22.sp,
                )
                Spacer(Modifier.height(11.dp))
                Text(
                    text = "于 ${formatDateCn(user.joinedAt)} 加入共幕 · 相信故事会找到同类",
                    color = GM.MutedOnDark,
                    fontSize = 10.5.sp,
                )
            }
        }
    }
}

@Composable
private fun ProfileStatCard(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = GM.Card,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = value,
                color = GM.Ink,
                fontFamily = NumericFont,
                fontSize = 25.sp,
                lineHeight = 27.sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                color = GM.Muted,
                fontSize = 10.5.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun OrderCard(
    order: SupportOrder,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                PosterImage(
                    cover = order.projectCover,
                    modifier = Modifier
                        .width(64.dp)
                        .height(84.dp),
                    cornerRadius = 12.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "《${order.projectTitle}》",
                            color = GM.Ink,
                            fontFamily = DisplayFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            lineHeight = 25.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = formatMoney(order.amount),
                            color = GM.CoralDark,
                            fontFamily = NumericFont,
                            fontSize = 25.sp,
                            lineHeight = 27.sp,
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = order.tierTitle,
                            color = GM.CoralDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        PillTag(
                            text = order.status,
                            background = GM.SuccessSoft,
                            contentColor = GM.Success,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${formatDateTime(order.createdAt)} · ${order.orderNo}",
                        color = GM.Muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!order.message.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(13.dp),
                    color = GM.PaperDeep,
                ) {
                    Text(
                        text = "“${order.message}”",
                        color = GM.Ink.copy(alpha = 0.8f),
                        fontSize = 12.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (order.estimatedDelivery != null) {
                        "预计交付：${order.estimatedDelivery}"
                    } else {
                        "随心支持 · 无需回报"
                    },
                    color = GM.Muted,
                    fontSize = 10.5.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "查看项目",
                    color = GM.Ink,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(3.dp))
                Icon(
                    imageVector = Icons.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = GM.Ink,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun MyCreationCard(
    project: Project,
    reviewStatus: String?,
    onOpenManage: () -> Unit,
) {
    Surface(
        onClick = onOpenManage,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(21.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Row(
            modifier = Modifier.padding(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PosterImage(
                cover = project.cover,
                modifier = Modifier
                    .width(60.dp)
                    .height(80.dp),
                cornerRadius = 13.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(project.status)
                    val reviewLabel = reviewStatusLabel(reviewStatus)
                    if (reviewLabel != null) {
                        Spacer(Modifier.width(5.dp))
                        PillTag(
                            text = reviewLabel,
                            background = if (reviewStatus == "rejected") GM.CoralSoft else GM.LimeSoft,
                            contentColor = if (reviewStatus == "rejected") GM.Danger else GM.Ink,
                        )
                    }
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = "${formatCount(project.supporters)} 人支持",
                        color = GM.Muted,
                        fontSize = 10.5.sp,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = project.title,
                    color = GM.Ink,
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    lineHeight = 26.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                LinearProgress(
                    progress = percentValue(project.raised, project.goal),
                    modifier = Modifier.fillMaxWidth(),
                    height = 5.dp,
                    barColor = if (project.status == ProjectStatus.CROWDFUNDING) GM.Coral else GM.Ink,
                )
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "已筹 ${formatCompactMoney(project.raised)}",
                        color = GM.Muted,
                        fontSize = 10.5.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = percentLabel(project.raised, project.goal),
                        color = GM.CoralDark,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Rounded.ArrowForward,
                    contentDescription = "进入项目工作台",
                    tint = GM.Ink,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "工作台",
                    color = GM.Muted,
                    fontSize = 9.5.sp,
                )
            }
        }
    }
}

@Composable
private fun EditProfileDialog(
    user: UserProfile,
    onDismiss: () -> Unit,
    onSave: suspend (String, String, String) -> OperationResult<Unit>,
    onSaveWithAvatar: (suspend (String, String, String, String) -> OperationResult<Unit>)? = null,
) {
    var name by rememberSaveable { mutableStateOf(user.name) }
    var handle by rememberSaveable { mutableStateOf(user.handle) }
    var bio by rememberSaveable { mutableStateOf(user.bio) }
    var avatarColor by rememberSaveable { mutableStateOf(user.avatarColor.uppercase()) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = GM.Paper,
                contentColor = GM.Ink,
                shadowElevation = 16.dp,
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "编辑个人资料",
                                color = GM.Ink,
                                fontFamily = DisplayFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 25.sp,
                                lineHeight = 31.sp,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "让支持者认识项目背后的你。",
                                color = GM.Muted,
                                fontSize = 12.sp,
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "关闭编辑资料",
                                tint = GM.Ink,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    AppTextField(
                        value = name,
                        onValueChange = {
                            name = it.take(16)
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = "昵称",
                        singleLine = true,
                        supportingText = "2–16 个字符 · ${name.length}/16",
                    )
                    Spacer(Modifier.height(10.dp))
                    AppTextField(
                        value = handle,
                        onValueChange = {
                            handle = it.take(20)
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = "共幕号",
                        placeholder = "@你的名字",
                        singleLine = true,
                        supportingText = "以 @ 开头，2–20 个字符",
                    )
                    Spacer(Modifier.height(10.dp))
                    AppTextField(
                        value = bio,
                        onValueChange = {
                            bio = it.take(120)
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = "个人简介",
                        placeholder = "写一句关于你，或关于你想做的故事。",
                        singleLine = false,
                        minLines = 3,
                        maxLines = 5,
                        supportingText = "${bio.length}/120",
                    )
                    if (onSaveWithAvatar != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "头像颜色",
                            color = GM.Ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AVATAR_COLORS.forEach { color ->
                                val selected = avatarColor.equals(color, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(color))
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) GM.Ink else GM.Line,
                                            shape = CircleShape,
                                        )
                                        .clickable {
                                            avatarColor = color
                                            error = null
                                        }
                                        .testTag("avatar_color_$color"),
                                )
                            }
                        }
                    }
                    if (error != null) {
                        Spacer(Modifier.height(8.dp))
                        InlineNotice(
                            text = error ?: "",
                            background = GM.CoralSoft,
                            contentColor = GM.Danger,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlineButton(
                            text = "取消",
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                        )
                        PrimaryButton(
                            text = "保存资料",
                            onClick = {
                                scope.launch {
                                    val result = if (onSaveWithAvatar != null) {
                                        onSaveWithAvatar(name, handle, bio, avatarColor)
                                    } else {
                                        onSave(name, handle, bio)
                                    }
                                    when (result) {
                                        is OperationResult.Success -> Unit
                                        is OperationResult.Failure -> error = result.message
                                    }
                                }
                            },
                            modifier = Modifier.weight(1.5f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchHistorySection(
    data: AppData,
    extras: AccountExtras,
    onOpenWatch: (String, Long) -> Unit,
    onOpenProject: (String) -> Unit,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val projectBySlug = remember(data.projects) { data.projects.associateBy { it.slug } }
    val history = remember(extras.watchHistory, data.projects) {
        extras.watchHistory.mapNotNull { entry ->
            val clip = WatchCatalog.clipById(entry.clipId) ?: return@mapNotNull null
            val project = projectBySlug[clip.projectSlug] ?: return@mapNotNull null
            Triple(entry, clip, project)
        }
    }
    val followed = remember(extras.followedSlugs, data.projects) {
        WatchCatalog.clips
            .filter { it.id == WatchCatalog.clipForSlug(it.projectSlug)?.id && it.projectSlug in extras.followedSlugs }
            .mapNotNull { clip -> projectBySlug[clip.projectSlug]?.let { clip to it } }
    }

    if (history.isEmpty() && followed.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.PlayCircle,
            title = "还没有观看记录",
            text = "去「看剧」刷几支 AI 漫剧，喜欢的还可以追剧。\n下次从这里，就能接着上次的进度继续看。",
            actionLabel = "去看剧",
            onAction = { onSelectTab("watch") },
            modifier = modifier,
        )
        return
    }

    Column(modifier = modifier) {
        if (history.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "继续观看",
                    color = GM.Ink,
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 23.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${history.size} 条观看记录",
                    color = GM.Muted,
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(12.dp))
            history.forEachIndexed { index, (entry, clip, project) ->
                Surface(
                    onClick = { onOpenWatch(clip.id, entry.positionMs) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_${clip.id}"),
                    shape = RoundedCornerShape(20.dp),
                    color = GM.Card,
                    contentColor = GM.Ink,
                    border = BorderStroke(1.dp, GM.Line),
                ) {
                    Row(
                        modifier = Modifier.padding(11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PosterImage(
                            cover = project.cover,
                            modifier = Modifier
                                .width(62.dp)
                                .height(82.dp),
                            cornerRadius = 13.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "《${project.title}》",
                                color = GM.Ink,
                                fontFamily = DisplayFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 19.sp,
                                lineHeight = 24.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "${clip.episodeLabel} · ${clip.headline}",
                                color = GM.Muted,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(8.dp))
                            LinearProgress(
                                progress = (entry.positionMs.toFloat() / WatchCatalog.DURATION_MS).coerceIn(0f, 1f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("history_progress_${clip.id}"),
                                height = 5.dp,
                                barColor = GM.Coral,
                            )
                            Spacer(Modifier.height(5.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "已看 ${watchDuration(entry.positionMs)} / 00:12",
                                    color = GM.Muted,
                                    fontSize = 10.5.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "继续观看 →",
                                    color = GM.CoralDark,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
                if (index != history.lastIndex) Spacer(Modifier.height(10.dp))
            }
        }
        if (followed.isNotEmpty()) {
            if (history.isNotEmpty()) Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "我追的剧",
                    color = GM.Ink,
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 23.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "已追 ${followed.size} 部",
                    color = GM.Muted,
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(12.dp))
            followed.forEachIndexed { index, (clip, project) ->
                val episodes = WatchCatalog.clipsForSlug(project.slug)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = GM.Card,
                    border = BorderStroke(1.dp, GM.Line),
                ) {
                    Row(
                        modifier = Modifier.padding(11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PosterImage(
                            cover = project.cover,
                            modifier = Modifier
                                .width(56.dp)
                                .height(74.dp),
                            cornerRadius = 12.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "《${project.title}》",
                                color = GM.Ink,
                                fontFamily = DisplayFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 19.sp,
                                lineHeight = 24.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "${project.genre} · 已更新 ${episodes.size} 集",
                                color = GM.Muted,
                                fontSize = 11.sp,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    onClick = { onOpenWatch(clip.id, 0L) },
                                    shape = RoundedCornerShape(100),
                                    color = GM.Ink,
                                    contentColor = GM.Paper,
                                    modifier = Modifier.testTag("followed_watch_${project.slug}"),
                                ) {
                                    Text(
                                        text = "观看",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                                    )
                                }
                                Surface(
                                    onClick = { onOpenProject(project.slug) },
                                    shape = RoundedCornerShape(100),
                                    color = GM.PaperDeep,
                                    contentColor = GM.Ink,
                                ) {
                                    Text(
                                        text = "项目页",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (index != followed.lastIndex) Spacer(Modifier.height(10.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun watchDuration(positionMs: Long): String {
    val seconds = (positionMs.coerceAtLeast(0L) / 1000L).coerceAtMost(WatchCatalog.DURATION_MS / 1000L)
    return String.format(Locale.CHINA, "%02d:%02d", seconds / 60, seconds % 60)
}
