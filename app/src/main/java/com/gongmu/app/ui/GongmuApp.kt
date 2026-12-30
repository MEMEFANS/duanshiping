package com.gongmu.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.gongmu.app.data.OperationResult
import com.gongmu.app.data.MainViewModel
import com.gongmu.app.ui.components.toast
import com.gongmu.app.ui.components.BrandLogo
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.ui.screens.AdminScreen
import com.gongmu.app.ui.screens.AuthScreen
import com.gongmu.app.ui.screens.CreateProjectScreen
import com.gongmu.app.ui.screens.CreatorAnalyticsScreen
import com.gongmu.app.ui.screens.CreatorProfileScreen
import com.gongmu.app.ui.screens.DiscoverScreen
import com.gongmu.app.ui.screens.HomeScreen
import com.gongmu.app.ui.screens.ManageProjectScreen
import com.gongmu.app.ui.screens.MeScreen
import com.gongmu.app.ui.screens.NotificationsScreen
import com.gongmu.app.ui.screens.ProjectDetailScreen
import com.gongmu.app.ui.screens.StudioScreen
import com.gongmu.app.ui.screens.WatchScreen
import kotlinx.coroutines.launch

@Composable
fun GongmuRoot(viewModel: MainViewModel = viewModel()) {
    val activePhone by viewModel.activePhone.collectAsState()
    val remoteBootstrapping by viewModel.remoteBootstrapping.collectAsState()
    if (activePhone == null) {
        if (remoteBootstrapping) {
            RemoteBootstrapScreen()
        } else {
            AuthScreen(
                onRequestCode = { phone ->
                    if (viewModel.isRemoteMode) {
                        viewModel.requestRemoteVerificationCode(phone)
                    } else {
                        viewModel.requestVerificationCode(phone)
                    }
                },
                onVerify = { phone, code ->
                    if (viewModel.isRemoteMode) {
                        viewModel.verifyRemotePhoneCode(phone, code)
                    } else {
                        viewModel.verifyPhoneCode(phone, code)
                    }
                },
                onCompleteRegistration = { phone, nickname, color ->
                    if (viewModel.isRemoteMode) {
                        viewModel.completeRemoteRegistration(phone, nickname, color)
                    } else {
                        viewModel.completeRegistration(phone, nickname, color)
                    }
                },
                demoMode = !viewModel.isRemoteMode,
            )
        }
    } else {
        GongmuApp(viewModel = viewModel)
    }
}

@Composable
private fun RemoteBootstrapScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(GM.Ink),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BrandLogo()
            Spacer(Modifier.height(22.dp))
            CircularProgressIndicator(
                color = GM.Lime,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "正在连接共幕服务…",
                color = GM.Paper,
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
fun GongmuApp(viewModel: MainViewModel = viewModel()) {
    val data by viewModel.data.collectAsState()
    val extras by viewModel.extras.collectAsState()
    val ops by viewModel.ops.collectAsState()
    val navController = rememberNavController()
    val context = LocalContext.current
    val unreadNotifications = extras.notifications.count { !it.read }
    val remoteError by viewModel.remoteError.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(remoteError) {
        remoteError?.let {
            context.toast(it)
            viewModel.clearRemoteError()
        }
    }

    suspend fun toggleFavoriteForUi(projectId: String): Boolean =
        if (viewModel.isRemoteMode) {
            when (val result = viewModel.toggleFavoriteRemote(projectId)) {
                is OperationResult.Success -> result.value
                is OperationResult.Failure -> {
                    context.toast(result.message)
                    false
                }
            }
        } else {
            viewModel.toggleFavorite(projectId)
        }

    suspend fun toggleFollowCreatorForUi(creatorId: String): Boolean =
        if (viewModel.isRemoteMode) {
            when (val result = viewModel.toggleFollowCreatorRemote(creatorId)) {
                is OperationResult.Success -> result.value
                is OperationResult.Failure -> {
                    context.toast(result.message)
                    false
                }
            }
        } else {
            viewModel.toggleFollowCreator(creatorId)
        }

    suspend fun toggleFollowSeriesForUi(slug: String): Boolean =
        if (viewModel.isRemoteMode) {
            when (val result = viewModel.toggleFollowSeriesRemote(slug)) {
                is OperationResult.Success -> result.value
                is OperationResult.Failure -> {
                    context.toast(result.message)
                    false
                }
            }
        } else {
            viewModel.toggleFollowSeries(slug)
        }

    fun selectTab(route: String) {
        navController.navigateTopLevel(if (route == "watch") "watch?clip=&t=0" else route)
    }

    fun openProject(slug: String) {
        navController.navigate("project/$slug")
    }

    fun openDiscover() {
        navController.navigate("discover")
    }

    fun openCreate() {
        navController.navigate("studio/new")
    }

    fun openNotifications() {
        navController.navigate("notifications")
    }

    fun openCreator(creatorId: String) {
        navController.navigate("creator/$creatorId")
    }

    fun toggleFavoriteWithToast(projectId: String) {
        scope.launch {
            val added = toggleFavoriteForUi(projectId)
            context.toast(if (added) "已加入收藏" else "已取消收藏")
        }
    }

    NavHost(
        navController = navController,
        startDestination = "home",
    ) {
        composable("home") {
            HomeScreen(
                data = data,
                onSelectTab = { selectTab(it) },
                onSearch = { openDiscover() },
                onOpenProject = { openProject(it) },
                onOpenDiscover = { openDiscover() },
                onOpenCreate = { openCreate() },
                onToggleFavorite = { toggleFavoriteWithToast(it) },
                reviewStates = ops.projectReviews,
                announcement = ops.announcement,
                featuredProjectId = ops.featuredProjectId,
                unreadNotifications = unreadNotifications,
                onOpenNotifications = { openNotifications() },
                onRefresh = {
                    if (viewModel.isRemoteMode) scope.launch { viewModel.refreshRemote() }
                },
            )
        }

        composable(
            route = "discover?q={q}",
            arguments = listOf(
                navArgument("q") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry ->
            val query = entry.arguments?.getString("q").orEmpty()
            DiscoverScreen(
                data = data,
                initialQuery = query,
                onSelectTab = { selectTab(it) },
                onSearch = { selectTab("discover") },
                onOpenProject = { openProject(it) },
                onToggleFavorite = { toggleFavoriteWithToast(it) },
                reviewStates = ops.projectReviews,
                unreadNotifications = unreadNotifications,
                onOpenNotifications = { openNotifications() },
            )
        }

        composable(
            route = "watch?clip={clip}&t={t}",
            arguments = listOf(
                navArgument("clip") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("t") {
                    type = NavType.LongType
                    defaultValue = 0L
                },
            ),
        ) { entry ->
            WatchScreen(
                data = data,
                onSelectTab = { selectTab(it) },
                onSearch = { openDiscover() },
                onOpenProject = { openProject(it) },
                onToggleFavorite = { projectId -> toggleFavoriteForUi(projectId) },
                onAddComment = { projectId, content ->
                    if (viewModel.isRemoteMode) {
                        viewModel.addCommentRemote(projectId, content)
                    } else {
                        viewModel.addComment(projectId, content)
                    }
                },
                onRecordWatch = { clipId, positionMs -> viewModel.recordWatch(clipId, positionMs) },
                onToggleFollowSeries = { slug -> toggleFollowSeriesForUi(slug) },
                followedSlugs = extras.followedSlugs,
                initialClipSlug = entry.arguments?.getString("clip").orEmpty(),
                initialResumeMs = entry.arguments?.getLong("t") ?: 0L,
            )
        }

        composable("project/{slug}") { entry ->
            ProjectDetailScreen(
                data = data,
                slug = entry.arguments?.getString("slug").orEmpty(),
                onBack = { navController.popBackStack() },
                onOpenMeOrders = {
                    navController.navigate("me?tab=orders") {
                        popUpTo("home")
                        launchSingleTop = true
                    }
                },
                onToggleFavorite = { projectId -> toggleFavoriteForUi(projectId) },
                onPledge = { projectId, tierId, amount, message, anonymous ->
                    if (viewModel.isRemoteMode) {
                        viewModel.supportRemote(projectId, tierId, amount, message, anonymous)
                    } else {
                        viewModel.support(projectId, tierId, amount, message, anonymous)
                    }
                },
                onAddComment = { projectId, content ->
                    if (viewModel.isRemoteMode) {
                        viewModel.addCommentRemote(projectId, content)
                    } else {
                        viewModel.addComment(projectId, content)
                    }
                },
                onWatchClip = { slug -> navController.navigate("watch?clip=$slug&t=0") },
                reviewStates = ops.projectReviews,
                onOpenCreator = { openCreator(it) },
                likedCommentIds = extras.likedCommentIds,
                commentLikeCounts = ops.commentLikeCounts,
                commentReplies = ops.commentReplies,
                onToggleCommentLike = { projectId, commentId ->
                    if (viewModel.isRemoteMode) {
                        viewModel.toggleCommentLikeRemote(projectId, commentId)
                    } else {
                        viewModel.toggleCommentLike(projectId, commentId)
                    }
                },
                onAddReply = { projectId, commentId, content ->
                    if (viewModel.isRemoteMode) {
                        viewModel.addReplyRemote(projectId, commentId, content)
                    } else {
                        viewModel.addReply(projectId, commentId, content)
                    }
                },
                onSubmitReport = { projectId, reason, detail ->
                    if (viewModel.isRemoteMode) {
                        viewModel.submitReportRemote(projectId, reason, detail)
                    } else {
                        viewModel.submitReport(projectId, reason, detail)
                    }
                },
            )
        }

        composable("creator/{creatorId}") { entry ->
            CreatorProfileScreen(
                data = data,
                creatorId = entry.arguments?.getString("creatorId").orEmpty(),
                followedCreatorIds = extras.followedCreatorIds,
                reviewStates = ops.projectReviews,
                onBack = { navController.popBackStack() },
                onToggleFollow = { creatorId -> toggleFollowCreatorForUi(creatorId) },
                onOpenProject = { openProject(it) },
            )
        }

        composable("notifications") {
            NotificationsScreen(
                notifications = extras.notifications,
                onBack = { navController.popBackStack() },
                onMarkRead = { notificationId ->
                    val result = if (viewModel.isRemoteMode) {
                        viewModel.markNotificationReadRemote(notificationId)
                    } else {
                        viewModel.markNotificationRead(notificationId)
                    }
                    if (result is OperationResult.Failure) context.toast(result.message)
                },
                onMarkAllRead = {
                    val result = if (viewModel.isRemoteMode) {
                        viewModel.markAllNotificationsReadRemote()
                    } else {
                        viewModel.markAllNotificationsRead()
                    }
                    if (result is OperationResult.Failure) context.toast(result.message)
                },
                onOpenProject = { openProject(it) },
                onOpenClip = { clipId -> navController.navigate("watch?clip=$clipId&t=0") },
            )
        }

        composable("studio") {
            StudioScreen(
                data = data,
                onSelectTab = { selectTab(it) },
                onSearch = { openDiscover() },
                onOpenProject = { openProject(it) },
                onOpenManage = { slug -> navController.navigate("studio/manage/$slug") },
                onOpenCreate = { openCreate() },
                reviewStates = ops.projectReviews,
                onOpenAnalytics = { slug -> navController.navigate("studio/analytics/$slug") },
                unreadNotifications = unreadNotifications,
                onOpenNotifications = { openNotifications() },
            )
        }

        composable("studio/new") {
            CreateProjectScreen(
                data = data,
                onBack = { navController.popBackStack() },
                onCreate = { input ->
                    if (viewModel.isRemoteMode) {
                        viewModel.createProjectRemote(input)
                    } else {
                        viewModel.createProject(input)
                    }
                },
                onCreated = { slug ->
                    context.toast(
                        if (viewModel.isRemoteMode) "已提交审核，可在消息通知中查看结果"
                        else "已提交本地审核，可在消息通知中查看结果",
                    )
                    navController.navigate("studio/manage/$slug") {
                        popUpTo(navController.graph.findStartDestination().id) {
                            inclusive = false
                        }
                    }
                },
            )
        }

        composable("studio/manage/{slug}") { entry ->
            ManageProjectScreen(
                data = data,
                slug = entry.arguments?.getString("slug").orEmpty(),
                onBack = { navController.popBackStack() },
                onOpenProject = { openProject(it) },
                onAddUpdate = { projectId, title, content ->
                    if (viewModel.isRemoteMode) {
                        viewModel.addUpdateRemote(projectId, title, content)
                    } else {
                        viewModel.addUpdate(projectId, title, content)
                    }
                },
                onToggleMilestone = { projectId, milestoneId, done ->
                    if (viewModel.isRemoteMode) {
                        viewModel.setMilestoneDoneRemote(projectId, milestoneId, done)
                    } else {
                        viewModel.setMilestoneDone(projectId, milestoneId, done)
                    }
                },
                onOpenAnalytics = { slug -> navController.navigate("studio/analytics/$slug") },
                onSendFulfillmentNotice = { projectId ->
                    if (viewModel.isRemoteMode) {
                        viewModel.sendFulfillmentNoticeRemote(projectId)
                    } else {
                        viewModel.sendFulfillmentNotice(projectId)
                    }
                },
                reviewStates = ops.projectReviews,
                onResubmit = if (viewModel.isRemoteMode) {
                    { projectId -> viewModel.submitProjectRemote(projectId) }
                } else {
                    null
                },
            )
        }

        composable("studio/analytics/{slug}") { entry ->
            CreatorAnalyticsScreen(
                data = data,
                slug = entry.arguments?.getString("slug").orEmpty(),
                onBack = { navController.popBackStack() },
                onOpenManage = { slug -> navController.navigate("studio/manage/$slug") },
                onOpenProject = { openProject(it) },
            )
        }

        composable("admin") {
            AdminScreen(
                data = data,
                ops = ops,
                onBack = { navController.popBackStack() },
                onReviewProject = { projectId, approve ->
                    if (viewModel.isRemoteMode) {
                        viewModel.reviewProjectRemote(projectId, approve)
                    } else {
                        viewModel.reviewProject(projectId, approve)
                    }
                },
                onHandleReport = { reportId, dismissed ->
                    if (viewModel.isRemoteMode) {
                        viewModel.handleReportRemote(reportId, dismissed)
                    } else {
                        viewModel.handleReport(reportId, dismissed)
                    }
                },
                onUpdateAnnouncement = {
                    if (viewModel.isRemoteMode) {
                        viewModel.updateAnnouncementRemote(it)
                    } else {
                        viewModel.updateAnnouncement(it)
                    }
                },
                onSetFeaturedProject = {
                    if (viewModel.isRemoteMode) {
                        viewModel.setFeaturedProjectRemote(it)
                    } else {
                        viewModel.setFeaturedProject(it)
                    }
                },
                isRemoteMode = viewModel.isRemoteMode,
                onUnpublishProject = if (viewModel.isRemoteMode) {
                    { projectId -> viewModel.unpublishProjectRemote(projectId) }
                } else {
                    null
                },
                onRestoreProject = if (viewModel.isRemoteMode) {
                    { projectId -> viewModel.restoreProjectRemote(projectId) }
                } else {
                    null
                },
                onLoadModeration = if (viewModel.isRemoteMode) {
                    { status -> viewModel.loadAdminModerationRemote(status) }
                } else {
                    null
                },
                onResolveModeration = if (viewModel.isRemoteMode) {
                    { id, approve -> viewModel.resolveAdminModerationRemote(id, approve) }
                } else {
                    null
                },
                onLoadUsers = if (viewModel.isRemoteMode) {
                    { query -> viewModel.loadAdminUsersRemote(query) }
                } else {
                    null
                },
                onSetUserStatus = if (viewModel.isRemoteMode) {
                    { userId, status -> viewModel.setAdminUserStatusRemote(userId, status) }
                } else {
                    null
                },
            )
        }

        composable(
            route = "me?tab={tab}",
            arguments = listOf(
                navArgument("tab") {
                    type = NavType.StringType
                    defaultValue = "orders"
                },
            ),
        ) { entry ->
            val tab = entry.arguments?.getString("tab").orEmpty()
            MeScreen(
                data = data,
                initialTab = tab,
                onSelectTab = { selectTab(it) },
                onSearch = { openDiscover() },
                onOpenProject = { openProject(it) },
                onOpenManage = { slug -> navController.navigate("studio/manage/$slug") },
                onOpenCreate = { openCreate() },
                onToggleFavorite = { toggleFavoriteWithToast(it) },
                onUpdateProfile = { name, handle, bio ->
                    if (viewModel.isRemoteMode) {
                        viewModel.updateProfileRemote(name, handle, bio)
                    } else {
                        viewModel.updateProfile(name, handle, bio)
                    }
                },
                onResetData = { viewModel.resetDemoData() },
                onLogout = { viewModel.logout() },
                extras = extras,
                ops = ops,
                reviewStates = ops.projectReviews,
                onOpenWatch = { clipId, resumeMs ->
                    navController.navigate("watch?clip=$clipId&t=$resumeMs")
                },
                onOpenAdmin = { navController.navigate("admin") },
                unreadNotifications = unreadNotifications,
                onOpenNotifications = { openNotifications() },
                isDemoAccount = !viewModel.isRemoteMode,
                onUpdateProfileWithAvatar = if (viewModel.isRemoteMode) {
                    { name, handle, bio, color ->
                        viewModel.updateProfileRemote(name, handle, bio, color)
                    }
                } else {
                    null
                },
                onExportAccountData = if (viewModel.isRemoteMode) {
                    { viewModel.exportRemoteData() }
                } else {
                    null
                },
                onLoadSessions = if (viewModel.isRemoteMode) {
                    { viewModel.loadRemoteSessions() }
                } else {
                    null
                },
                onRevokeSession = if (viewModel.isRemoteMode) {
                    { sessionId -> viewModel.revokeRemoteSession(sessionId) }
                } else {
                    null
                },
                onRequestDeletion = if (viewModel.isRemoteMode) {
                    { viewModel.requestAccountDeletionRemote() }
                } else {
                    null
                },
                onConfirmDeletion = if (viewModel.isRemoteMode) {
                    { code -> viewModel.confirmAccountDeletionRemote(code) }
                } else {
                    null
                },
                onRefreshRemote = if (viewModel.isRemoteMode) {
                    { viewModel.refreshRemote() }
                } else {
                    null
                },
            )
        }
    }
}

private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
