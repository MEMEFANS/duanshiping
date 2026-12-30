package com.gongmu.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.gongmu.app.data.seedCommentLikes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gongmu.app.data.AppData
import com.gongmu.app.data.CommentReply
import com.gongmu.app.data.Creator
import com.gongmu.app.data.OperationResult
import com.gongmu.app.data.PledgeOutcome
import com.gongmu.app.data.Project
import com.gongmu.app.data.ProjectComment
import com.gongmu.app.data.ProjectHighlight
import com.gongmu.app.data.ProjectStatus
import com.gongmu.app.data.ReportRecord
import com.gongmu.app.data.REVIEW_APPROVED
import com.gongmu.app.data.REVIEW_PENDING
import com.gongmu.app.data.ReviewRecord
import com.gongmu.app.data.ProjectUpdate
import com.gongmu.app.data.RewardTier
import com.gongmu.app.data.UserProfile
import com.gongmu.app.data.WatchCatalog
import com.gongmu.app.ui.components.AppTextField
import com.gongmu.app.ui.components.Avatar
import com.gongmu.app.ui.components.BackTopBar
import com.gongmu.app.ui.components.ChipButton
import com.gongmu.app.ui.components.EmptyState
import com.gongmu.app.ui.components.InlineNotice
import com.gongmu.app.ui.components.OutlineButton
import com.gongmu.app.ui.components.LinearProgress
import com.gongmu.app.ui.components.PillTag
import com.gongmu.app.ui.components.PosterImage
import com.gongmu.app.ui.components.PrimaryButton
import com.gongmu.app.ui.components.ProjectCard
import com.gongmu.app.ui.components.SectionTitle
import com.gongmu.app.ui.components.StatusBadge
import com.gongmu.app.ui.components.toast
import com.gongmu.app.ui.theme.DisplayFont
import com.gongmu.app.ui.theme.GM
import com.gongmu.app.ui.theme.NumericFont
import com.gongmu.app.ui.theme.accentForCover
import com.gongmu.app.ui.theme.parseHexColor
import com.gongmu.app.util.formatCompactMoney
import com.gongmu.app.util.formatCount
import com.gongmu.app.util.formatDateCn
import com.gongmu.app.util.formatMoney
import com.gongmu.app.util.daysLeft
import com.gongmu.app.util.percentLabel
import com.gongmu.app.util.percentValue
import com.gongmu.app.util.relativeDay
import kotlinx.coroutines.launch

@Composable
fun ProjectDetailScreen(
    data: AppData,
    slug: String,
    onBack: () -> Unit,
    onOpenMeOrders: () -> Unit,
    onToggleFavorite: suspend (String) -> Boolean,
    onPledge: suspend (String, String?, Int?, String?, Boolean) -> OperationResult<PledgeOutcome>,
    onAddComment: suspend (String, String) -> OperationResult<ProjectComment>,
    initialTab: Int = 0,
    initialFirstVisibleItemIndex: Int = 0,
    onWatchClip: ((String) -> Unit)? = null,
    reviewStates: Map<String, ReviewRecord> = emptyMap(),
    onOpenCreator: (String) -> Unit = {},
    likedCommentIds: Set<String> = emptySet(),
    commentLikeCounts: Map<String, Int> = emptyMap(),
    commentReplies: List<CommentReply> = emptyList(),
    onToggleCommentLike: suspend (String, String) -> OperationResult<Boolean> = { _, _ ->
        OperationResult.Failure("preview")
    },
    onAddReply: suspend (String, String, String) -> OperationResult<CommentReply> = { _, _, _ ->
        OperationResult.Failure("preview")
    },
    onSubmitReport: suspend (String, String, String) -> OperationResult<ReportRecord> = { _, _, _ ->
        OperationResult.Failure("preview")
    },
) {
    val project = data.projects.firstOrNull { it.slug == slug }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (project == null) {
        Scaffold(
            containerColor = GM.Paper,
            topBar = {
                BackTopBar(
                    title = "项目详情",
                    onBack = onBack,
                )
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = Icons.Rounded.SearchOff,
                    title = "没有找到这个项目",
                    text = "它可能已经下架，或者链接不太对。回到发现页，再看看别的故事吧。",
                    actionLabel = "返回上一页",
                    onAction = onBack,
                )
            }
        }
        return
    }

    val creator = data.creators.firstOrNull { it.id == project.creatorId }
        ?: Creator(
            id = project.creatorId,
            name = "共幕作者",
            handle = "@gongmu",
            studio = "共幕创作者",
            bio = "",
            avatarColor = "#746F64",
            verified = false,
            followers = 0,
            completedCount = 0,
            specialty = "",
        )
    val review = reviewStates[project.id]
    val ownerViewing = project.creatorId == data.user.id
    if (review != null && review.status != REVIEW_APPROVED && !ownerViewing) {
        Scaffold(
            containerColor = GM.Paper,
            topBar = { BackTopBar(title = project.title, subtitle = "项目详情", onBack = onBack) },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = Icons.Rounded.SearchOff,
                    title = if (review.status == REVIEW_PENDING) "项目还在审核中" else "项目暂未通过审核",
                    text = if (review.status == REVIEW_PENDING) {
                        "等本地管理员审核通过后，这个项目就会出现在首页和发现页。"
                    } else {
                        "创作者可以进入项目工作台查看状态；本地演示版暂不支持重新提交。"
                    },
                    actionLabel = "返回",
                    onAction = onBack,
                )
            }
        }
        return
    }
    val isLive = project.status == ProjectStatus.CROWDFUNDING && daysLeft(project.endAt) > 0
    var selectedTab by rememberSaveable(project.id, initialTab) { mutableIntStateOf(initialTab) }
    var showSupport by rememberSaveable { mutableStateOf(false) }
    var supportChoice by rememberSaveable { mutableStateOf<String?>(null) }
    var showConcept by rememberSaveable { mutableStateOf(false) }
    var showReport by rememberSaveable { mutableStateOf(false) }
    var commentText by rememberSaveable(project.id) { mutableStateOf("") }
    var commentError by remember { mutableStateOf<String?>(null) }
    val watchClip = remember(project.slug) { WatchCatalog.clipForSlug(project.slug) }
    val canOpenWatch = watchClip != null && onWatchClip != null
    val heroPlayLabel = if (canOpenWatch) {
        if (watchClip?.episodeLabel == "第 1 集") "看第 1 集" else "看先导片"
    } else {
        "概念片花"
    }

    fun openSupport(choice: String?) {
        supportChoice = choice
        showSupport = true
    }

    fun shareProject() {
        val text = "我在共幕发现了《${project.title}》：${project.tagline}\n" +
            "和 ${formatCount(project.supporters)} 位同行者一起，支持这个正在生长的 AI 漫剧。"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "共幕 · ${project.title}")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "分享《${project.title}》"))
    }

    Scaffold(
        containerColor = GM.Paper,
        topBar = {
            BackTopBar(
                title = project.title,
                subtitle = "项目详情",
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = {
                            scope.launch {
                                val added = onToggleFavorite(project.id)
                                context.toast(if (added) "已收藏《${project.title}》" else "已取消收藏")
                            }
                        },
                    ) {
                        Icon(
                            imageVector = if (project.id in data.favorites) {
                                Icons.Rounded.Favorite
                            } else {
                                Icons.Rounded.FavoriteBorder
                            },
                            contentDescription = if (project.id in data.favorites) "取消收藏" else "收藏项目",
                            tint = if (project.id in data.favorites) GM.Coral else GM.Paper,
                        )
                    }
                    IconButton(onClick = { shareProject() }) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "分享项目",
                            tint = GM.Paper,
                        )
                    }
                    IconButton(onClick = { showReport = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Flag,
                            contentDescription = "举报项目",
                            tint = GM.Paper,
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (isLive) {
                SupportBottomBar(
                    project = project,
                    onSupport = {
                        openSupport(
                            project.tiers.firstOrNull { it.popular }?.id
                                ?: project.tiers.firstOrNull()?.id,
                        )
                    },
                )
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            state = rememberLazyListState(initialFirstVisibleItemIndex = initialFirstVisibleItemIndex),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            item {
                DetailHero(
                    project = project,
                    creator = creator,
                    watchLabel = heroPlayLabel,
                    onOpenCreator = { onOpenCreator(creator.id) },
                    onPlayConcept = {
                        if (canOpenWatch) {
                            onWatchClip?.invoke(project.slug)
                        } else {
                            showConcept = true
                        }
                    },
                )
            }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(top = 20.dp),
                ) {
                    FundingCard(project)
                    Spacer(Modifier.height(16.dp))
                    DetailTabs(
                        selected = selectedTab,
                        onSelect = { selectedTab = it },
                    )
                    Spacer(Modifier.height(20.dp))
                    when (selectedTab) {
                        0 -> StoryTab(
                            project = project,
                            creator = creator,
                            onOpenCreator = { onOpenCreator(creator.id) },
                        )
                        1 -> RewardsTab(
                            project = project,
                            creator = creator,
                            isLive = isLive,
                            onSelectTier = { openSupport(it) },
                            onCustomSupport = { openSupport(CUSTOM_SUPPORT_CHOICE) },
                            onOpenCreator = { onOpenCreator(creator.id) },
                        )
                        2 -> ProgressTab(
                            project = project,
                            creator = creator,
                            onOpenCreator = { onOpenCreator(creator.id) },
                        )
                        3 -> UpdatesTab(
                            project = project,
                            creator = creator,
                            onOpenCreator = { onOpenCreator(creator.id) },
                        )
                        else -> CommentsTab(
                            project = project,
                            user = data.user,
                            commentText = commentText,
                            onCommentTextChange = {
                                commentText = it.take(280)
                                commentError = null
                            },
                            commentError = commentError,
                            likedCommentIds = likedCommentIds,
                            commentLikeCounts = commentLikeCounts,
                            commentReplies = commentReplies,
                            onToggleCommentLike = { commentId ->
                                onToggleCommentLike(project.id, commentId)
                            },
                            onAddReply = { commentId, content ->
                                onAddReply(project.id, commentId, content)
                            },
                            onSubmitComment = {
                                when (val result = onAddComment(project.id, commentText)) {
                                    is OperationResult.Success -> {
                                        commentText = ""
                                        commentError = null
                                        context.toast("留言已发布")
                                    }
                                    is OperationResult.Failure -> commentError = result.message
                                }
                            },
                        )
                    }
                    Spacer(Modifier.height(30.dp))
                    DetailFooter(project)
                }
            }
        }
    }

    if (showSupport) {
        SupportSheet(
            project = project,
            initialChoice = supportChoice,
            onDismiss = {
                showSupport = false
                supportChoice = null
            },
            onSubmit = { tierId, amount, message, anonymous ->
                onPledge(project.id, tierId, amount, message, anonymous)
            },
            onViewOrders = {
                showSupport = false
                supportChoice = null
                onOpenMeOrders()
            },
        )
    }

    if (showConcept) {
        ConceptPlayerDialog(
            project = project,
            onDismiss = { showConcept = false },
        )
    }

    if (showReport) {
        ReportDialog(
            projectTitle = project.title,
            onDismiss = { showReport = false },
            onSubmit = { reason, detail ->
                val result = onSubmitReport(project.id, reason, detail)
                if (result is OperationResult.Success) {
                    showReport = false
                    context.toast("举报已提交，本地管理员会在管理后台处理")
                }
                result
            },
        )
    }
}

@Composable
private fun SupportBottomBar(
    project: Project,
    onSupport: () -> Unit,
) {
    Surface(color = GM.Ink) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val minPrice = project.tiers.minOfOrNull { it.price } ?: 0
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "¥$minPrice",
                        color = GM.Lime,
                        fontFamily = NumericFont,
                        fontSize = 28.sp,
                        lineHeight = 28.sp,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "起支持",
                        color = GM.Paper,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
                Text(
                    text = "剩余 ${daysLeft(project.endAt)} 天 · ${formatCount(project.supporters)} 人已同行",
                    color = GM.MutedOnDark,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                )
            }
            PrimaryButton(
                text = "支持这个项目",
                onClick = onSupport,
                modifier = Modifier.width(150.dp),
                icon = Icons.Rounded.Favorite,
            )
        }
    }
}

@Composable
private fun DetailHero(
    project: Project,
    creator: Creator,
    watchLabel: String,
    onOpenCreator: () -> Unit,
    onPlayConcept: () -> Unit,
) {
    val accent = accentForCover(project.cover)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(GM.Ink),
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                color = accent.copy(alpha = 0.22f),
                radius = 245.dp.toPx(),
                center = Offset(size.width * 0.5f, 190.dp.toPx()),
            )
            drawCircle(
                color = GM.Coral.copy(alpha = 0.15f),
                radius = 150.dp.toPx(),
                center = Offset(size.width * 0.95f, 60.dp.toPx()),
            )
            drawCircle(color = accent.copy(alpha = 0.55f), radius = 3.dp.toPx(), center = Offset(34.dp.toPx(), 134.dp.toPx()))
            drawCircle(color = GM.Lime.copy(alpha = 0.65f), radius = 2.5.dp.toPx(), center = Offset(size.width - 34.dp.toPx(), 310.dp.toPx()))
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 22.dp, bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .width(246.dp)
                    .height(328.dp),
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .padding(start = 4.dp, top = 12.dp, end = 0.dp, bottom = 0.dp)
                        .graphicsLayer { rotationZ = 6.5f }
                        .clip(RoundedCornerShape(26.dp))
                        .background(accent.copy(alpha = 0.28f))
                        .border(1.dp, accent.copy(alpha = 0.38f), RoundedCornerShape(26.dp)),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .padding(start = 4.dp, top = 2.dp, end = 10.dp, bottom = 10.dp)
                        .graphicsLayer { rotationZ = -2.5f }
                        .shadow(18.dp, RoundedCornerShape(25.dp))
                        .clip(RoundedCornerShape(25.dp))
                        .background(GM.Ink2)
                        .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(25.dp))
                        .clickable(onClick = onPlayConcept),
                ) {
                    PosterImage(
                        cover = project.cover,
                        modifier = Modifier.fillMaxSize(),
                        contentDescription = "《${project.title}》封面，点击${watchLabel}",
                    )
                    Box(
                        modifier = Modifier
                            .padding(11.dp)
                            .align(Alignment.TopStart),
                    ) {
                        StatusBadge(project.status)
                    }
                    Surface(
                        onClick = onPlayConcept,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp),
                        shape = RoundedCornerShape(100),
                        color = Color.Black.copy(alpha = 0.62f),
                        contentColor = GM.Paper,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = GM.Lime,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = watchLabel,
                                color = GM.Paper,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                PillTag(
                    text = project.genre,
                    background = Color.White.copy(alpha = 0.1f),
                    contentColor = GM.Paper,
                )
                project.genres.filter { it != project.genre }.take(2).forEach { tag ->
                    PillTag(
                        text = "# $tag",
                        background = Color.White.copy(alpha = 0.06f),
                        contentColor = GM.MutedOnDark,
                    )
                }
                if (project.rating != null) {
                    PillTag(
                        text = "★ ${project.rating} 分",
                        background = GM.Gold,
                        contentColor = GM.Ink,
                    )
                }
            }
            Spacer(Modifier.height(13.dp))
            Text(
                text = project.title,
                color = GM.Paper,
                fontFamily = DisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 38.sp,
                lineHeight = 46.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(7.dp))
            Text(
                text = project.tagline,
                color = GM.Paper.copy(alpha = 0.76f),
                fontSize = 14.sp,
                lineHeight = 23.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(15.dp))
            Row(
                modifier = Modifier
                    .testTag("detail_creator")
                    .clip(RoundedCornerShape(100))
                    .clickable(onClick = onOpenCreator)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Avatar(
                    name = creator.name,
                    colorHex = creator.avatarColor,
                    size = 28.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = creator.name,
                    color = GM.Paper,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (creator.verified) {
                    Spacer(Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.Rounded.Verified,
                        contentDescription = "认证创作者",
                        tint = GM.Lime,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Spacer(Modifier.width(7.dp))
                Text(
                    text = "· ${creator.studio}",
                    color = GM.MutedOnDark,
                    fontSize = 11.5.sp,
                )
            }
        }
    }
}

@Composable
private fun FundingCard(project: Project) {
    val isLive = project.status == ProjectStatus.CROWDFUNDING
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = GM.Ink,
        contentColor = GM.Paper,
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isLive) "已筹创作金" else "众筹总额",
                        color = GM.MutedOnDark,
                        fontSize = 11.sp,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = formatMoney(project.raised),
                        color = GM.Paper,
                        fontFamily = NumericFont,
                        fontSize = 36.sp,
                        lineHeight = 38.sp,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = percentLabel(project.raised, project.goal, decimals = true),
                        color = GM.Lime,
                        fontFamily = NumericFont,
                        fontSize = 36.sp,
                        lineHeight = 38.sp,
                    )
                    Text(
                        text = if (isLive) "当前达成率" else "目标达成率",
                        color = GM.MutedOnDark,
                        fontSize = 10.5.sp,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            LinearProgress(
                progress = percentValue(project.raised, project.goal),
                modifier = Modifier.fillMaxWidth(),
                height = 9.dp,
                trackColor = Color.White.copy(alpha = 0.1f),
                barColor = if (isLive) GM.Lime else GM.Coral,
            )
            Spacer(Modifier.height(15.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                FundingStat(
                    label = "支持人数",
                    value = "${formatCount(project.supporters)} 人",
                    modifier = Modifier.weight(1f),
                )
                FundingStat(
                    label = "众筹目标",
                    value = formatCompactMoney(project.goal),
                    modifier = Modifier.weight(1f),
                )
                FundingStat(
                    label = if (isLive) "剩余时间" else "上线进度",
                    value = if (isLive) {
                        "剩 ${daysLeft(project.endAt)} 天"
                    } else {
                        "${project.deliveredEpisodes} / ${project.episodeCount} 集"
                    },
                    highlight = isLive,
                    modifier = Modifier.weight(1f),
                )
            }
            if (isLive) {
                Spacer(Modifier.height(11.dp))
                Text(
                    text = "于 ${formatDateCn(project.endAt)} 截止 · 达成目标后启动制作",
                    color = GM.MutedOnDark,
                    fontSize = 10.5.sp,
                    lineHeight = 16.sp,
                )
            }
        }
    }
}

@Composable
private fun FundingStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            color = GM.MutedOnDark,
            fontSize = 10.sp,
            lineHeight = 15.sp,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            color = if (highlight) GM.Lime else GM.Paper,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DetailTabs(
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val labels = listOf("故事", "档位", "进度", "更新", "留言")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        labels.forEachIndexed { index, label ->
            ChipButton(
                text = label,
                selected = selected == index,
                onClick = { onSelect(index) },
                modifier = Modifier.weight(1f),
                fillWidth = true,
            )
        }
    }
}

@Composable
private fun StoryTab(
    project: Project,
    creator: Creator,
    onOpenCreator: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(
            eyebrow = "THE STORY",
            title = "故事梗概",
        )
        Spacer(Modifier.height(12.dp))
        project.synopsis.split("\n\n").filter { it.isNotBlank() }.forEachIndexed { index, paragraph ->
            Text(
                text = paragraph.trim(),
                color = GM.Ink.copy(alpha = 0.88f),
                fontSize = 15.sp,
                lineHeight = 27.sp,
            )
            if (index != project.synopsis.split("\n\n").filter { it.isNotBlank() }.lastIndex) {
                Spacer(Modifier.height(11.dp))
            }
        }
        if (project.highlights.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Text(
                text = "值得期待的三件事",
                color = GM.Ink,
                fontFamily = DisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                lineHeight = 28.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                project.highlights.forEach { highlight ->
                    HighlightCard(highlight = highlight)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = GM.Ink,
            contentColor = GM.Paper,
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenCreator)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FormatQuote,
                        contentDescription = null,
                        tint = GM.Lime,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "创作者的话",
                        color = GM.Lime,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "“${project.creatorNote}”",
                    color = GM.Paper,
                    fontSize = 14.5.sp,
                    lineHeight = 26.sp,
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(
                        name = creator.name,
                        colorHex = creator.avatarColor,
                        size = 30.dp,
                    )
                    Spacer(Modifier.width(9.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = creator.name,
                            color = GM.Paper,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${creator.studio} · ${creator.specialty}",
                            color = GM.MutedOnDark,
                            fontSize = 10.5.sp,
                        )
                    }
                    if (creator.verified) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = "认证创作者",
                            tint = GM.Lime,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        ProjectFactsCard(project)
    }
}

@Composable
private fun HighlightCard(highlight: ProjectHighlight) {
    Surface(
        modifier = Modifier.width(258.dp),
        shape = RoundedCornerShape(20.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(GM.Coral),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = highlight.label,
                    color = GM.CoralDark,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = highlight.text,
                color = GM.Ink.copy(alpha = 0.86f),
                fontSize = 13.5.sp,
                lineHeight = 23.sp,
            )
        }
    }
}

@Composable
private fun ProjectFactsCard(project: Project) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = GM.PaperDeep,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            FactRow("作品规格", "${project.episodeCount} 集 · ${project.duration}")
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = GM.Line.copy(alpha = 0.7f),
            )
            FactRow("上线计划", if (project.status == ProjectStatus.RELEASED) "已全部上线" else "众筹达成后按里程碑推进")
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = GM.Line.copy(alpha = 0.7f),
            )
            Column {
                Text(
                    text = "创作工具",
                    color = GM.Muted,
                    fontSize = 11.sp,
                    modifier = Modifier.width(66.dp),
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    project.tools.forEach { tool ->
                        PillTag(
                            text = tool,
                            background = GM.Card,
                            contentColor = GM.Ink,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FactRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(
            text = label,
            color = GM.Muted,
            fontSize = 11.sp,
            lineHeight = 19.sp,
            modifier = Modifier.width(66.dp),
        )
        Text(
            text = value,
            color = GM.Ink,
            fontSize = 12.5.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun RewardsTab(
    project: Project,
    creator: Creator,
    isLive: Boolean,
    onOpenCreator: () -> Unit,
    onSelectTier: (String) -> Unit,
    onCustomSupport: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(
            eyebrow = "REWARDS",
            title = if (isLive) "选择一份支持" else "本轮支持档位",
            subtitle = if (isLive) {
                "每一份支持都会计入众筹进度。达到目标后，作者将按计划启动制作。"
            } else {
                "本轮众筹已经结束。以下为当时的支持档位与回报内容。"
            },
        )
        if (!isLive) {
            Spacer(Modifier.height(14.dp))
            InlineNotice(
                text = if (project.status == ProjectStatus.PRODUCTION) {
                    "众筹已达成，项目正在制作中。你可以在「进度」查看最新的制作里程碑。"
                } else {
                    "这部作品已经完结，全 ${project.episodeCount} 集均已上线。"
                },
                background = GM.LimeSoft,
                icon = Icons.Rounded.Info,
            )
        }
        Spacer(Modifier.height(16.dp))
        project.tiers.forEach { tier ->
            val available = tier.limit == null || tier.claimed < tier.limit
            val selectable = isLive && available
            TierDetailCard(
                tier = tier,
                selectable = selectable,
                isLive = isLive,
                onClick = { onSelectTier(tier.id) },
            )
            Spacer(Modifier.height(12.dp))
        }
        Surface(
            onClick = onCustomSupport,
            enabled = isLive,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = GM.Card,
            contentColor = GM.Ink,
            border = BorderStroke(1.dp, GM.Line),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(GM.LimeSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = GM.Coral,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "不想选档位？随心支持",
                        color = if (isLive) GM.Ink else GM.Muted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "不需要回报，只想为这个故事加一点油。最低 ¥10。",
                        color = GM.Muted,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp,
                    )
                }
                if (isLive) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = GM.Muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        CreatorMiniCard(creator = creator, onOpenCreator = onOpenCreator)
    }
}

@Composable
private fun TierDetailCard(
    tier: RewardTier,
    selectable: Boolean,
    isLive: Boolean,
    onClick: () -> Unit,
) {
    val available = tier.limit == null || tier.claimed < tier.limit
    Surface(
        onClick = onClick,
        enabled = selectable,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = GM.Card,
        contentColor = if (available || !isLive) GM.Ink else GM.Muted,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = tier.title,
                            color = if (available || !isLive) GM.Ink else GM.Muted,
                            fontFamily = DisplayFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 21.sp,
                            lineHeight = 27.sp,
                        )
                        if (tier.popular) {
                            Spacer(Modifier.width(7.dp))
                            PillTag(
                                text = "最多人选择",
                                background = GM.Coral,
                                contentColor = Color.White,
                            )
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = tier.description,
                        color = GM.Muted,
                        fontSize = 12.5.sp,
                        lineHeight = 20.sp,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = formatMoney(tier.price),
                    color = if (available || !isLive) GM.CoralDark else GM.Muted,
                    fontFamily = NumericFont,
                    fontSize = 30.sp,
                    lineHeight = 32.sp,
                )
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = GM.Line.copy(alpha = 0.65f))
            Spacer(Modifier.height(10.dp))
            tier.perks.forEach { perk ->
                Row(
                    modifier = Modifier.padding(bottom = 6.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = if (available || !isLive) GM.CoralDark else GM.Muted,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(14.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = perk,
                        color = GM.Ink.copy(alpha = 0.86f),
                        fontSize = 12.5.sp,
                        lineHeight = 20.sp,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "预计交付：${tier.estimatedDelivery}",
                        color = GM.Muted,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                    )
                    if (tier.limit != null) {
                        val remaining = (tier.limit - tier.claimed).coerceAtLeast(0)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (remaining > 0) "已支持 ${tier.claimed} / ${tier.limit} 份 · 仅剩 $remaining 份" else "已支持 ${tier.claimed} / ${tier.limit} 份 · 本档已满",
                            color = if (remaining > 0) GM.CoralDark else GM.Muted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    } else {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "已支持 ${tier.claimed} 份 · 名额不限",
                            color = GM.Muted,
                            fontSize = 10.5.sp,
                        )
                    }
                }
                if (isLive) {
                    PillTag(
                        text = when {
                            !available -> "本档已满"
                            else -> "选择此档 →"
                        },
                        background = if (available) GM.Ink else GM.PaperDeep,
                        contentColor = if (available) GM.Paper else GM.Muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun CreatorMiniCard(creator: Creator, onOpenCreator: () -> Unit) {
    Surface(
        onClick = onOpenCreator,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detail_creator_card"),
        shape = RoundedCornerShape(22.dp),
        color = GM.PaperDeep,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(
                name = creator.name,
                colorHex = creator.avatarColor,
                size = 48.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = creator.name,
                        color = GM.Ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (creator.verified) {
                        Spacer(Modifier.width(3.dp))
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = "认证创作者",
                            tint = GM.Blue,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = creator.handle,
                        color = GM.Muted,
                        fontSize = 11.sp,
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${creator.studio} · ${creator.specialty}",
                    color = GM.Muted,
                    fontSize = 11.5.sp,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${formatCount(creator.followers)} 人关注 · 已完成 ${creator.completedCount} 部",
                    color = GM.Muted,
                    fontSize = 10.5.sp,
                )
            }
        }
    }
}

@Composable
private fun ProgressTab(
    project: Project,
    creator: Creator,
    onOpenCreator: () -> Unit,
) {
    val currentIndex = project.milestones.indexOfFirst { !it.done }
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(
            eyebrow = "PRODUCTION",
            title = "制作进度",
            subtitle = when (project.status) {
                ProjectStatus.CROWDFUNDING -> "达成众筹目标后，制作会按以下里程碑推进，作者会持续更新进展。"
                ProjectStatus.PRODUCTION -> "众筹已达成，制作正在按计划推进。目前已上线 ${project.deliveredEpisodes} / ${project.episodeCount} 集。"
                ProjectStatus.RELEASED -> "全 ${project.episodeCount} 集已经上线，制作与回报发放均已完成。"
            },
        )
        if (project.status != ProjectStatus.CROWDFUNDING) {
            Spacer(Modifier.height(16.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = GM.Card,
                border = BorderStroke(1.dp, GM.Line),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "已上线集数",
                            color = GM.Ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${project.deliveredEpisodes} / ${project.episodeCount} 集",
                            color = GM.CoralDark,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgress(
                        progress = project.deliveredEpisodes.toFloat() / project.episodeCount.coerceAtLeast(1).toFloat(),
                        modifier = Modifier.fillMaxWidth(),
                        height = 9.dp,
                        trackColor = GM.PaperDeep,
                        barColor = GM.Ink,
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        project.milestones.forEachIndexed { index, milestone ->
            val isCurrent = project.status != ProjectStatus.RELEASED && index == currentIndex
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                shape = RoundedCornerShape(20.dp),
                color = if (isCurrent) GM.Ink else GM.Card,
                contentColor = if (isCurrent) GM.Paper else GM.Ink,
                border = if (isCurrent) null else BorderStroke(1.dp, GM.Line),
            ) {
                Row(
                    modifier = Modifier.padding(15.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    milestone.done -> GM.Lime
                                    isCurrent -> GM.Coral
                                    else -> GM.PaperDeep
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (milestone.done) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "已完成",
                                tint = GM.Ink,
                                modifier = Modifier.size(17.dp),
                            )
                        } else {
                            Text(
                                text = "${index + 1}",
                                color = if (isCurrent) GM.Paper else GM.Muted,
                                fontFamily = NumericFont,
                                fontSize = 17.sp,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = milestone.title,
                                color = if (isCurrent) GM.Paper else GM.Ink,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            PillTag(
                                text = when {
                                    milestone.done -> "已完成"
                                    isCurrent -> "进行中"
                                    else -> "待开始"
                                },
                                background = when {
                                    milestone.done -> GM.LimeSoft
                                    isCurrent -> GM.Lime
                                    else -> GM.PaperDeep
                                },
                                contentColor = GM.Ink,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = milestone.description,
                            color = if (isCurrent) GM.MutedOnDark else GM.Muted,
                            fontSize = 12.sp,
                            lineHeight = 19.sp,
                        )
                        Spacer(Modifier.height(7.dp))
                        Text(
                            text = (if (milestone.done) "已完成 · " else "计划 ") + formatDateCn(milestone.targetDate),
                            color = if (isCurrent) GM.Lime else GM.Muted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        CreatorMiniCard(creator = creator, onOpenCreator = onOpenCreator)
    }
}

@Composable
private fun UpdatesTab(
    project: Project,
    creator: Creator,
    onOpenCreator: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(
            eyebrow = "UPDATES",
            title = "制作现场",
            subtitle = "共 ${project.updates.size} 篇进展，来自创作者的一线记录。",
        )
        Spacer(Modifier.height(16.dp))
        if (project.updates.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.AutoStories,
                title = "还没有进展",
                text = "作者发布第一条更新后，会出现在这里。",
            )
        } else {
            project.updates.forEachIndexed { index, update ->
                UpdateCard(update = update)
                if (index != project.updates.lastIndex) Spacer(Modifier.height(12.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        CreatorMiniCard(creator = creator, onOpenCreator = onOpenCreator)
    }
}

@Composable
private fun UpdateCard(update: ProjectUpdate) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = GM.Card,
        contentColor = GM.Ink,
        border = BorderStroke(1.dp, GM.Line),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (update.pinned) {
                    PillTag(
                        text = "置顶",
                        background = GM.LimeSoft,
                        contentColor = GM.Ink,
                    )
                    Spacer(Modifier.width(7.dp))
                }
                Text(
                    text = relativeDay(update.createdAt),
                    color = GM.Muted,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Rounded.ThumbUp,
                    contentDescription = null,
                    tint = GM.Muted,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = formatCount(update.likes),
                    color = GM.Muted,
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(9.dp))
            Text(
                text = update.title,
                color = GM.Ink,
                fontFamily = DisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                lineHeight = 28.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = update.content,
                color = GM.Ink.copy(alpha = 0.84f),
                fontSize = 13.5.sp,
                lineHeight = 24.sp,
            )
        }
    }
}

@Composable
private fun CommentsTab(
    project: Project,
    user: UserProfile,
    commentText: String,
    onCommentTextChange: (String) -> Unit,
    commentError: String?,
    onSubmitComment: suspend () -> Unit,
    likedCommentIds: Set<String>,
    commentLikeCounts: Map<String, Int>,
    commentReplies: List<CommentReply>,
    onToggleCommentLike: suspend (String) -> OperationResult<Boolean>,
    onAddReply: suspend (String, String) -> OperationResult<CommentReply>,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val canSend = commentText.trim().length in 2..280
    var replyingTo by remember { mutableStateOf<String?>(null) }
    var replyText by remember { mutableStateOf("") }
    var replyError by remember { mutableStateOf<String?>(null) }
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(
            eyebrow = "COMMENTS",
            title = "支持者留言",
            subtitle = "共 ${project.comments.size} 条留言。友善交流，让好故事被看见。",
        )
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Avatar(
                name = user.name,
                colorHex = user.avatarColor,
                size = 36.dp,
            )
            Spacer(Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                AppTextField(
                    value = commentText,
                    onValueChange = onCommentTextChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "说点什么，让作者知道你在看…",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    supportingText = "${commentText.length}/280 · 至少 2 个字符",
                    isError = commentError != null,
                    trailingIcon = {
                        IconButton(
                            onClick = { scope.launch { onSubmitComment() } },
                            enabled = canSend,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Send,
                                contentDescription = "发布留言",
                                tint = if (canSend) GM.Coral else GM.Line,
                            )
                        }
                    },
                )
                if (commentError != null) {
                    Text(
                        text = commentError,
                        color = GM.Danger,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (project.comments.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.ChatBubbleOutline,
                title = "来做第一个留言的人",
                text = "写下一句支持和期待，作者会看到的。",
            )
        } else {
            project.comments.forEachIndexed { index, comment ->
                val repliesForComment = commentReplies
                    .filter { it.parentCommentId == comment.id }
                    .sortedBy { it.createdAt }
                CommentRow(
                    comment = comment,
                    likeCount = commentLikeCounts[comment.id] ?: seedCommentLikes(comment.id),
                    liked = comment.id in likedCommentIds,
                    replies = repliesForComment,
                    isReplying = replyingTo == comment.id,
                    replyText = if (replyingTo == comment.id) replyText else "",
                    replyError = if (replyingTo == comment.id) replyError else null,
                    onToggleLike = { scope.launch { onToggleCommentLike(comment.id) } },
                    onStartReply = {
                        if (replyingTo == comment.id) {
                            replyingTo = null
                            replyText = ""
                            replyError = null
                        } else {
                            replyingTo = comment.id
                            replyText = ""
                            replyError = null
                        }
                    },
                    onReplyTextChange = {
                        replyText = it.take(280)
                        replyError = null
                    },
                    onSubmitReply = {
                        scope.launch {
                            when (val result = onAddReply(comment.id, replyText)) {
                                is OperationResult.Success -> {
                                    replyText = ""
                                    replyingTo = null
                                    replyError = null
                                    context.toast("回复已发布")
                                }
                                is OperationResult.Failure -> replyError = result.message
                            }
                        }
                    },
                    onCancelReply = {
                        replyingTo = null
                        replyText = ""
                        replyError = null
                    },
                )
                if (index != project.comments.lastIndex) {
                    HorizontalDivider(
                        color = GM.Line.copy(alpha = 0.7f),
                        modifier = Modifier.padding(vertical = 13.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentRow(
    comment: ProjectComment,
    likeCount: Int,
    liked: Boolean,
    replies: List<CommentReply>,
    isReplying: Boolean,
    replyText: String,
    replyError: String?,
    onToggleLike: () -> Unit,
    onStartReply: () -> Unit,
    onReplyTextChange: (String) -> Unit,
    onSubmitReply: () -> Unit,
    onCancelReply: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().testTag("comment_${comment.id}")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Avatar(
                name = comment.userName,
                colorHex = comment.avatarColor,
                size = 34.dp,
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = comment.userName,
                        color = GM.Ink,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (comment.isSupporter) {
                        Spacer(Modifier.width(6.dp))
                        PillTag(
                            text = "已支持",
                            background = GM.CoralSoft,
                            contentColor = GM.CoralDark,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = relativeDay(comment.createdAt),
                        color = GM.Muted,
                        fontSize = 10.5.sp,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = comment.content,
                    color = GM.Ink.copy(alpha = 0.86f),
                    fontSize = 13.sp,
                    lineHeight = 22.sp,
                )
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        onClick = onToggleLike,
                        modifier = Modifier.testTag("comment_like_${comment.id}"),
                        shape = RoundedCornerShape(100),
                        color = if (liked) GM.CoralSoft else Color.Transparent,
                        contentColor = if (liked) GM.CoralDark else GM.Muted,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ThumbUp,
                                contentDescription = if (liked) "取消点赞" else "点赞",
                                tint = if (liked) GM.CoralDark else GM.Muted,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "$likeCount",
                                color = if (liked) GM.CoralDark else GM.Muted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    Surface(
                        onClick = onStartReply,
                        modifier = Modifier.testTag("comment_reply_${comment.id}"),
                        shape = RoundedCornerShape(100),
                        color = Color.Transparent,
                        contentColor = GM.Muted,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChatBubbleOutline,
                                contentDescription = "回复",
                                tint = GM.Muted,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(text = "回复", color = GM.Muted, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (replies.isNotEmpty()) {
                        Text(
                            text = "${replies.size} 条回复",
                            color = GM.Muted,
                            fontSize = 10.5.sp,
                        )
                    }
                }
            }
        }
        if (replies.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 44.dp, top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                replies.forEach { reply ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reply_${reply.id}"),
                        shape = RoundedCornerShape(14.dp),
                        color = GM.PaperDeep,
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
                            Avatar(
                                name = reply.userName,
                                colorHex = reply.avatarColor,
                                size = 24.dp,
                            )
                            Spacer(Modifier.width(7.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = reply.userName,
                                        color = GM.Ink,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = relativeDay(reply.createdAt),
                                        color = GM.Muted,
                                        fontSize = 10.sp,
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = reply.content,
                                    color = GM.Ink.copy(alpha = 0.88f),
                                    fontSize = 12.5.sp,
                                    lineHeight = 20.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (isReplying) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 44.dp, top = 6.dp),
            ) {
                AppTextField(
                    value = replyText,
                    onValueChange = onReplyTextChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reply_input"),
                    placeholder = "回复 ${comment.userName}…",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    supportingText = replyError ?: "${replyText.length}/280 · 至少 2 个字符",
                    isError = replyError != null,
                    trailingIcon = {
                        IconButton(
                            onClick = onSubmitReply,
                            modifier = Modifier.testTag("reply_send"),
                            enabled = replyText.trim().length in 2..280,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Send,
                                contentDescription = "发布回复",
                                tint = if (replyText.trim().length in 2..280) GM.Coral else GM.Line,
                            )
                        }
                    },
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "收起回复",
                        color = GM.Muted,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .testTag("reply_cancel")
                            .clip(RoundedCornerShape(100))
                            .clickable(onClick = onCancelReply)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailFooter(project: Project) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = GM.Line.copy(alpha = 0.8f))
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = GM.Muted,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "本应用为本地原生演示版本，项目、金额、支持人数、留言与支付均为模拟数据，不涉及真实交易。请把它当作一次完整的产品体验。",
                color = GM.Muted,
                fontSize = 11.sp,
                lineHeight = 18.sp,
            )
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
                text = "GONG MU · 让好故事，从一格走向一幕。",
                color = GM.Muted,
                fontSize = 10.5.sp,
            )
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ReportDialog(
    projectTitle: String,
    onDismiss: () -> Unit,
    onSubmit: suspend (String, String) -> OperationResult<ReportRecord>,
) {
    var reason by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val reasons = listOf("侵权 / 抄袭", "虚假信息", "不当内容", "其他问题")
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            shape = RoundedCornerShape(28.dp),
            color = GM.Paper,
            contentColor = GM.Ink,
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text(
                    text = "举报《$projectTitle》",
                    color = GM.Ink,
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    lineHeight = 31.sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "请选择举报原因。提交后会进入本地管理后台，由管理员处理。",
                    color = GM.Muted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(14.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    reasons.forEach { item ->
                        Surface(
                            onClick = {
                                reason = item
                                error = null
                            },
                            modifier = Modifier.testTag("report_reason_$item"),
                            shape = RoundedCornerShape(100),
                            color = if (reason == item) GM.Ink else GM.Card,
                            contentColor = if (reason == item) GM.Paper else GM.Ink,
                            border = BorderStroke(1.dp, if (reason == item) GM.Ink else GM.Line),
                        ) {
                            Text(
                                text = item,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                AppTextField(
                    value = detail,
                    onValueChange = {
                        detail = it.take(200)
                        error = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_detail"),
                    placeholder = "补充说明（选填）",
                    singleLine = false,
                    minLines = 3,
                    maxLines = 5,
                    supportingText = error ?: "${detail.length}/200",
                    isError = error != null,
                )
                if (error != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(text = error.orEmpty(), color = GM.Danger, fontSize = 11.sp)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlineButton(
                        text = "取消",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryButton(
                        text = "提交举报",
                        onClick = {
                            scope.launch {
                                when (val result = onSubmit(reason, detail)) {
                                    is OperationResult.Success -> Unit
                                    is OperationResult.Failure -> error = result.message
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
